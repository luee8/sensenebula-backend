package org.example.sensenebula.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * SenseNebula-AIE 边缘节点 API 客户端。
 *
 * <p>职责：
 * 1. 用户登录（msg_id=257）并将 sessionid 保存在后端内存；
 * 2. 后续请求自动在请求头 sessionid 中携带会话；
 * 3. 空闲超过 25 分钟主动续登；接口返回 code=-141 时重新登录并重试一次；
 * 4. 封装抓拍、告警、人像库、人脸图片等业务 API 的请求体；
 * 5. 支持表单文件上传（3.7/3.19）和 /ws 资源（图片/导出文件）下载。</p>
 *
 * <p>sessionid 只存在于后端，不返回给前端；边缘节点账号和口令来自配置，不写死在前端。</p>
 */
@Component
public class EdgeApiClient {

    private static final Logger log = LoggerFactory.getLogger(EdgeApiClient.class);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final Object sessionLock = new Object();

    private volatile String sessionId;  //保存sessionId
    private volatile long lastUsedAt = 0L;  // 记录获取时间，可以触发超时重登

    public EdgeApiClient(RestTemplate restTemplate, ObjectMapper objectMapper, AppProperties properties) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    // ---------------------------------------------------------------------
    // 登录/会话
    // ---------------------------------------------------------------------

    /**
     * 执行边缘节点用户登录，成功后缓存 sessionid。
     * 注意：这是“系统后端 -> 边缘节点”的登录，不是系统用户 JWT 登录。
     */
    public void login() {
        synchronized (sessionLock) {
            loginInternal();
        }
    }

    private void loginInternal() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "257");
        body.put("user_name", properties.getEdge().getUsername());
        body.put("user_pwd", properties.getEdge().getPassword());

        EdgeResult result = doPostJson("/api/json", body, null);
        if (!result.isOk()) {
            throw new BusinessException(502, "边缘节点登录失败：" + result.getMessage());
        }
        String sid = extractSessionId(result.getData());
        if (!StringUtils.hasText(sid)) {
            throw new BusinessException(502, "边缘节点登录响应中没有 session_id/sessionid");
        }
        this.sessionId = sid;
        this.lastUsedAt = System.currentTimeMillis();
        log.info("边缘节点登录成功，sessionid 已更新");
    }

    /**
     * 确保 sessionid 可用。空闲超过配置时间时主动重新登录。
     */
    private void ensureSession() {
        long idleLimitMs = properties.getEdge().getSessionIdleMinutes() * 60_000L;
        if (!StringUtils.hasText(sessionId) || System.currentTimeMillis() - lastUsedAt > idleLimitMs) {
            synchronized (sessionLock) {
                if (!StringUtils.hasText(sessionId) || System.currentTimeMillis() - lastUsedAt > idleLimitMs) {
                    loginInternal();
                }
            }
        }
    }

    /** 供同步状态接口展示，不返回真实 sessionid。 */
    public boolean hasSession() {
        return StringUtils.hasText(sessionId);
    }

    public LocalDateTime getSessionLastUsedAt() {
        return lastUsedAt <= 0 ? null : LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(lastUsedAt), java.time.ZoneId.systemDefault());
    }

    /** 主动登出，释放设备会话（可选调用）。 */
    public void logout() {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("msg_id", "258");
            try {
                doPostJson("/api/json", body, sessionId);
            } catch (Exception e) {
                log.warn("边缘节点登出调用失败: {}", e.getMessage());
            }
        } finally {
            synchronized (sessionLock) {
                sessionId = null;
                lastUsedAt = 0L;
            }
        }
    }

    // ---------------------------------------------------------------------
    // 通用 JSON 请求与过期重试
    // ---------------------------------------------------------------------

    /**
     * 业务 JSON 请求。自动补 sessionid；若返回 -141 则重登并重试一次。
     */
    public EdgeResult postJson(Map<String, Object> body) {
        ensureSession();
        EdgeResult result = doPostJson("/api/json", body, sessionId);
        if (isSessionExpired(result)) {
            log.warn("边缘节点 sessionid 过期，重新登录后重试一次");
            synchronized (sessionLock) {
                loginInternal();
            }
            result = doPostJson("/api/json", body, sessionId);
        }
        lastUsedAt = System.currentTimeMillis();
        return result;
    }

    /** 表单（multipart/form-data）业务请求，用于 3.7/3.19 上传人脸图片。 */
    public EdgeResult postForm(MultiValueMap<String, Object> form) {
        ensureSession();
        EdgeResult result = doPostForm("/api/form", form, sessionId);
        if (isSessionExpired(result)) {
            log.warn("边缘节点 sessionid 过期，重新登录后重试表单请求一次");
            synchronized (sessionLock) {
                loginInternal();
            }
            result = doPostForm("/api/form", form, sessionId);
        }
        lastUsedAt = System.currentTimeMillis();
        return result;
    }

    private EdgeResult doPostJson(String path, Map<String, Object> body, String session) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(java.util.Collections.singletonList(MediaType.APPLICATION_JSON));
        if (StringUtils.hasText(session)) {
            headers.set("sessionid", session);
        }
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        String url = baseUrl() + path;
        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            return parseResult(response.getBody());
        } catch (Exception e) {
            throw new BusinessException(502, "调用边缘节点接口失败：" + e.getMessage());
        }
    }

    private EdgeResult doPostForm(String path, MultiValueMap<String, Object> form, String session) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setAccept(java.util.Collections.singletonList(MediaType.APPLICATION_JSON));
        if (StringUtils.hasText(session)) {
            headers.set("sessionid", session);
        }
        HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(form, headers);
        String url = baseUrl() + path;
        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            return parseResult(response.getBody());
        } catch (Exception e) {
            throw new BusinessException(502, "调用边缘节点表单接口失败：" + e.getMessage());
        }
    }

    private EdgeResult parseResult(String body) {
        if (!StringUtils.hasText(body)) {
            return new EdgeResult(-1, "边缘节点返回空响应", null);
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            int code = root.path("code").asInt(-1);
            String msg = root.path("msg").asText("");
            JsonNode data = root.get("data");
            return new EdgeResult(code, msg, data);
        } catch (Exception e) {
            throw new BusinessException(502, "解析边缘节点响应失败：" + e.getMessage());
        }
    }

    private boolean isSessionExpired(EdgeResult result) {
        // 接口参考约定：-141 表示 sessionid 过期/未认证。
        return result != null && result.getCode() == -141;
    }

    private String extractSessionId(JsonNode data) {
        if (data == null || data.isNull()) {
            return null;
        }
        if (data.isTextual()) {
            return data.asText();
        }
        if (data.has("session_id")) {
            return data.get("session_id").asText();
        }
        if (data.has("sessionId")) {
            return data.get("sessionId").asText();
        }
        return null;
    }

    private String baseUrl() {
        String base = properties.getEdge().getBaseUrl();
        if (!StringUtils.hasText(base)) {
            throw new BusinessException(500, "未配置 app.edge.base-url");
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    // ---------------------------------------------------------------------
    // 抓拍/告警/统计（3.13/3.16/3.27）
    // ---------------------------------------------------------------------

    /** 3.13 抓拍图片条件查询（msg_id=1037）。 */
    public EdgeResult queryCaptureRecords(LocalDateTime startTime, LocalDateTime stopTime, int startNo, int qryLen) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1037");
        if (startTime != null) {
            body.put("start_time", startTime.format(TIME_FORMAT));
        }
        if (stopTime != null) {
            body.put("stop_time", stopTime.format(TIME_FORMAT));
        }
        body.put("start_no", startNo);
        body.put("qry_len", qryLen);
        body.put("alive_type", "0,1,2");
        return postJson(body);
    }

    /** 3.16 告警图片条件查询（msg_id=1036）。 */
    public EdgeResult queryAlarmRecords(LocalDateTime startTime, LocalDateTime stopTime, int startNo, int qryLen) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1036");
        if (startTime != null) {
            body.put("start_time", startTime.format(TIME_FORMAT));
        }
        if (stopTime != null) {
            body.put("stop_time", stopTime.format(TIME_FORMAT));
        }
        body.put("start_no", startNo);
        body.put("qry_len", qryLen);
        body.put("alive_type", "0,2");
        return postJson(body);
    }

    /** 3.27 查询当天统计结果（msg_id=1050）。 */
    public EdgeResult getTodayStats() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1050");
        return postJson(body);
    }

    // ---------------------------------------------------------------------
    // 人像库/人员（3.1/3.2/3.3/3.4/3.5/3.6/3.7/3.8/3.10）
    // ---------------------------------------------------------------------

    /** 3.1 查询所有人像库（msg_id=1028）。 */
    public EdgeResult getAllLibraries() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1028");
        return postJson(body);
    }

    /** 3.2 新建人像库（msg_id=1025）。type 1黑名单，2白名单。 */
    public EdgeResult createLibrary(String libraryName, int edgeLibType) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1025");
        body.put("lib_name", libraryName);
        body.put("lib_type", edgeLibType);
        return postJson(body);
    }

    /** 3.3 删除人像库（msg_id=1026）。 */
    public EdgeResult deleteLibrary(String externalLibId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1026");
        body.put("lib_id", toNumber(externalLibId));
        return postJson(body);
    }

    /** 3.4 修改人像库（msg_id=1027）。 */
    public EdgeResult updateLibrary(String externalLibId, String libraryName, int edgeLibType) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1027");
        body.put("lib_id", toNumber(externalLibId));
        body.put("lib_name", libraryName);
        body.put("lib_type", edgeLibType);
        return postJson(body);
    }

    /** 3.5 人像库条件查询（msg_id=1034）。 */
    public EdgeResult queryLibraries(String libName, Integer edgeLibType, int startNo, int qryLen) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1034");
        body.put("start_no", startNo);
        body.put("qry_len", qryLen);
        if (StringUtils.hasText(libName)) {
            body.put("lib_name", libName);
        }
        if (edgeLibType != null) {
            body.put("lib_type", edgeLibType);
        }
        return postJson(body);
    }

    /** 3.10 人脸图片条件查询（msg_id=1035），返回库内人员照片列表。 */
    public EdgeResult queryFaces(String externalLibId, int startNo, int qryLen, String personName) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1035");
        body.put("lib_id", toNumber(externalLibId));
        body.put("start_no", startNo);
        body.put("qry_len", qryLen);
        if (StringUtils.hasText(personName)) {
            body.put("person_name", personName);
        }
        return postJson(body);
    }

    /** 3.6 单张人脸图片查询（msg_id=1032）。 */
    public EdgeResult getFaceImage(String externalLibId, String imgId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1032");
        body.put("lib_id", toNumber(externalLibId));
        body.put("img_id", imgId);
        return postJson(body);
    }

    /**
     * 3.7 单张人脸图片入库（msg_id=1029，FORM）。
     * 图片文件以 multipart/form-data 的 img 字段上传。
     */
    public EdgeResult addFace(String externalLibId, String personNo, String name,
                              String gender, String age, String addr, String idCard,
                              String imgId, byte[] imageBytes, String filename) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("msg_id", "1029");
        form.add("lib_id", String.valueOf(toNumber(externalLibId)));
        if (StringUtils.hasText(imgId)) {
            form.add("img_id", imgId);
        }
        String identity = StringUtils.hasText(idCard) ? idCard : personNo;
        if (StringUtils.hasText(identity)) {
            form.add("person_idcard", identity);
        }
        if (StringUtils.hasText(name)) {
            form.add("person_name", name);
        }
        if (StringUtils.hasText(gender)) {
            form.add("person_gender", "MALE".equalsIgnoreCase(gender) ? "1" : "FEMALE".equalsIgnoreCase(gender) ? "0" : "1");
        }
        if (StringUtils.hasText(age)) {
            form.add("person_age", age);
        }
        if (StringUtils.hasText(addr)) {
            form.add("person_addr", addr);
        }
        if (imageBytes != null) {
            ByteArrayResource resource = new ByteArrayResource(imageBytes) {
                @Override
                public String getFilename() {
                    return StringUtils.hasText(filename) ? filename : "face.jpg";
                }
            };
            form.add("img", resource);
        }
        return postForm(form);
    }

    /** 3.8 单张人脸图片删除（msg_id=1031）。 */
    public EdgeResult deleteFace(String externalLibId, String imgId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msg_id", "1031");
        body.put("lib_id", toNumber(externalLibId));
        body.put("img_id", imgId);
        return postJson(body);
    }

    // ---------------------------------------------------------------------
    // 资源下载（图片/导出文件）
    // ---------------------------------------------------------------------

    /**
     * 通过边缘节点 /ws/ 资源路径下载图片或导出文件。
     * 例如 downloadResource("facebase/libid8/2026/12/21/v214_xxx.jpg")。
     */
    public byte[] downloadResource(String resourcePath) {
        if (!StringUtils.hasText(resourcePath)) {
            throw new BusinessException(400, "资源路径为空");
        }
        String path = resourcePath.replace('\\', '/').trim();
        String lowerPath = path.toLowerCase(java.util.Locale.ROOT);
        if (path.startsWith("http://") || path.startsWith("https://")
                || path.startsWith("//") || path.contains("..")
                || lowerPath.contains("%2e") || lowerPath.contains("%2f") || lowerPath.contains("%5c")
                || path.indexOf('?') >= 0 || path.indexOf('#') >= 0
                || path.indexOf('\r') >= 0 || path.indexOf('\n') >= 0) {
            throw new BusinessException(400, "非法的边缘资源路径");
        }
        ensureSession();
        String url = baseUrl() + "/ws/" + path.replaceFirst("^/+", "");
        HttpHeaders headers = new HttpHeaders();
        if (StringUtils.hasText(sessionId)) {
            headers.set("sessionid", sessionId);
        }
        try {
            ResponseEntity<byte[]> response = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
            return response.getBody();
        } catch (Exception e) {
            throw new BusinessException(502, "下载边缘节点资源失败：" + e.getMessage());
        }
    }

    /** 3.6 响应中的 img 是 data URI；提取 base64 数据部分供前端使用。 */
    public String extractBase64FromDataUri(String dataUri) {
        if (!StringUtils.hasText(dataUri)) {
            return null;
        }
        int comma = dataUri.indexOf(',');
        return comma >= 0 ? dataUri.substring(comma + 1) : dataUri;
    }

    private Integer toNumber(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(400, "外部库ID为空");
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(400, "外部库ID不是数字：" + value);
        }
    }

    /**
     * 边缘接口统一响应。
     */
    public static class EdgeResult {
        private final int code;
        private final String message;
        private final JsonNode data;

        public EdgeResult(int code, String message, JsonNode data) {
            this.code = code;
            this.message = message;
            this.data = data;
        }

        public int getCode() {
            return code;
        }

        public String getMessage() {
            return message;
        }

        public JsonNode getData() {
            return data;
        }

        public boolean isOk() {
            return code == 0;
        }
    }
}
