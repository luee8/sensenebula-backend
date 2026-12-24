package org.example.sensenebula.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.dto.SyncResult;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.CaptureRecord;
import org.example.sensenebula.model.Channel;
import org.example.sensenebula.model.FaceCaptureDetail;
import org.example.sensenebula.model.FaceLibrary;
import org.example.sensenebula.model.Person;
import org.example.sensenebula.repository.CaptureRecordRepository;
import org.example.sensenebula.repository.FaceCaptureDetailRepository;
import org.example.sensenebula.repository.FaceLibraryRepository;
import org.example.sensenebula.repository.PersonRepository;
import org.example.sensenebula.util.DateUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 边缘数据同步服务。
 *
 * <p>核心职责：
 * 1. 定时/手动调用 3.13 抓拍查询、3.16 告警查询和 3.27 当天统计；
 * 2. 将边缘记录规范化后写入 capture_record、face_capture_detail；
 * 3. 自动镜像人像库/人员；根据识别结果写入 alarm，重复记录按唯一键跳过；
 * 4. 记录同步结果和错误，保证边缘短时间故障不会影响已入库数据。</p>
 *
 * <p>定时任务使用 ReentrantLock 防止上一轮未结束时并发重入；每条抓拍在一个数据库事务中写入，
 * 避免主表已写但明细失败导致脏数据。</p>
 */
@Service
public class EdgeSyncService {

    private static final Logger log = LoggerFactory.getLogger(EdgeSyncService.class);
    private static final String SOURCE_EDGE_API = "EDGE_API";
    private static final String SOURCE_EDGE_PUSH = "EDGE_PUSH";

    private final EdgeApiClient edgeApiClient;
    private final DeviceService deviceService;
    private final FaceLibraryRepository libraryRepository;
    private final PersonRepository personRepository;
    private final CaptureRecordRepository captureRepository;
    private final FaceCaptureDetailRepository detailRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final SysLogService sysLogService;
    private final AppProperties properties;
    private final ReentrantLock syncLock = new ReentrantLock();

    private volatile LocalDateTime lastCaptureSyncAt;
    private volatile LocalDateTime lastAlarmSyncAt;
    private volatile LocalDateTime lastStatsSyncAt;
    private volatile SyncResult lastResult;

    public EdgeSyncService(EdgeApiClient edgeApiClient,
                           DeviceService deviceService,
                           FaceLibraryRepository libraryRepository,
                           PersonRepository personRepository,
                           CaptureRecordRepository captureRepository,
                           FaceCaptureDetailRepository detailRepository,
                           JdbcTemplate jdbcTemplate,
                           PlatformTransactionManager transactionManager,
                           SysLogService sysLogService,
                           AppProperties properties) {
        this.edgeApiClient = edgeApiClient;
        this.deviceService = deviceService;
        this.libraryRepository = libraryRepository;
        this.personRepository = personRepository;
        this.captureRepository = captureRepository;
        this.detailRepository = detailRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.sysLogService = sysLogService;
        this.properties = properties;
    }

    /**
     * 执行一轮完整同步。手动同步可传入时间范围；定时任务传 null 使用回溯窗口。
     */
    public SyncResult syncAll(LocalDateTime customStart, LocalDateTime customStop) {
        if (!syncLock.tryLock()) {
            SyncResult busy = new SyncResult();
            busy.setSuccess(false);
            busy.setMessage("上一轮同步尚未完成，请稍后重试");
            busy.setStartedAt(LocalDateTime.now());
            busy.setFinishedAt(LocalDateTime.now());
            return busy;
        }
        try {
            SyncResult result = new SyncResult();
            LocalDateTime started = LocalDateTime.now();
            result.setStartedAt(started);
            LocalDateTime stop = customStop == null ? LocalDateTime.now() : customStop;
            LocalDateTime start = customStart;
            if (start == null) {
                boolean captureEnabled = properties.getSync().isCaptureEnabled();
                boolean alarmEnabled = properties.getSync().isAlarmEnabled();
                LocalDateTime last = null;
                boolean missingLast = false;
                if (captureEnabled) {
                    if (lastCaptureSyncAt == null) {
                        missingLast = true;
                    } else {
                        last = lastCaptureSyncAt;
                    }
                }
                if (alarmEnabled) {
                    if (lastAlarmSyncAt == null) {
                        missingLast = true;
                    } else if (last == null || lastAlarmSyncAt.isBefore(last)) {
                        last = lastAlarmSyncAt;
                    }
                }
                if (!captureEnabled && !alarmEnabled) {
                    start = stop.minusMinutes(Math.max(properties.getSync().getInitialLookbackMinutes(), 1));
                } else if (last == null || missingLast) {
                    // 任一启用频道还没完成过首次同步，按首次回溯窗口拉取，避免只拉最后几分钟。
                    start = stop.minusMinutes(Math.max(properties.getSync().getInitialLookbackMinutes(), 1));
                } else {
                    // 从较早的那个频道的上次同步时间续拉，并保留重叠窗口。
                    // 这样即使抓拍同步成功、告警同步失败，或者应用停机一段时间，下次也能补齐中断区间。
                    int overlap = Math.max(properties.getSync().getOverlapMinutes(),
                            properties.getSync().getCaptureLookbackMinutes());
                    start = last.minusMinutes(Math.max(overlap, 0));
                }
            }
            if (start.isAfter(stop)) {
                throw new BusinessException(400, "同步开始时间不能晚于结束时间");
            }

            try {
                long libraryBefore = libraryRepository.count();
                long personBefore = personRepository.count();
                if (properties.getSync().isCaptureEnabled()) {
                    SyncCounter capture = syncCaptures(start, stop);
                    result.setCaptureCount(result.getCaptureCount() + capture.captureStored);
                    result.setAlarmCount(result.getAlarmCount() + capture.alarmStored);
                    result.setSkippedCount(result.getSkippedCount() + capture.skipped);
                    result.setFailedCount(result.getFailedCount() + capture.failed);
                    lastCaptureSyncAt = LocalDateTime.now();
                }
                if (properties.getSync().isAlarmEnabled()) {
                    SyncCounter alarm = syncAlarms(start, stop);
                    // 告警查询也可能首次发现新的抓拍，因此独立统计。
                    result.setCaptureCount(result.getCaptureCount() + alarm.captureStored);
                    result.setAlarmCount(result.getAlarmCount() + alarm.alarmStored);
                    result.setSkippedCount(result.getSkippedCount() + alarm.skipped);
                    result.setFailedCount(result.getFailedCount() + alarm.failed);
                    lastAlarmSyncAt = LocalDateTime.now();
                }
                if (properties.getSync().isTodayStatsEnabled()) {
                    syncTodayStats(result);
                }
                result.setLibraryCount((int) Math.max(0, libraryRepository.count() - libraryBefore));
                result.setPersonCount((int) Math.max(0, personRepository.count() - personBefore));
                if (result.getFailedCount() > 0) {
                    result.setSuccess(false);
                    result.setMessage("同步完成但部分记录入库失败，请查看日志");
                } else {
                    result.setSuccess(true);
                    result.setMessage("同步完成");
                }
                deviceService.markEdgeOnline(true);
            } catch (Exception e) {
                result.setSuccess(false);
                result.setMessage("同步失败：" + e.getMessage());
                deviceService.markEdgeOnline(false);
                log.warn("边缘数据同步失败: {}", e.getMessage());
            } finally {
                result.setFinishedAt(LocalDateTime.now());
                lastResult = result;
                sysLogService.record("边缘同步", "定时/手动同步",
                        "capture=" + result.getCaptureCount() + ", alarm=" + result.getAlarmCount()
                                + ", skipped=" + result.getSkippedCount() + ", failed=" + result.getFailedCount()
                                + ", todayStats=" + result.getEdgeTodayStats()
                                + ", success=" + result.isSuccess(), result.isSuccess());
            }
            return result;
        } finally {
            syncLock.unlock();
        }
    }

    private SyncCounter syncCaptures(LocalDateTime start, LocalDateTime stop) {
        return syncRecords(start, stop, false);
    }

    private SyncCounter syncAlarms(LocalDateTime start, LocalDateTime stop) {
        return syncRecords(start, stop, true);
    }

    private SyncCounter syncRecords(LocalDateTime start, LocalDateTime stop, boolean alarmQuery) {
        SyncCounter counter = new SyncCounter();
        int pageSize = Math.min(Math.max(properties.getSync().getPageSize(), 1), 50);
        for (int page = 1; page <= properties.getSync().getMaxPages(); page++) {
            EdgeApiClient.EdgeResult result = alarmQuery
                    ? edgeApiClient.queryAlarmRecords(start, stop, (page - 1) * pageSize + 1, pageSize)
                    : edgeApiClient.queryCaptureRecords(start, stop, (page - 1) * pageSize + 1, pageSize);
            if (!result.isOk()) {
                throw new BusinessException(502, "查询边缘" + (alarmQuery ? "告警" : "抓拍")
                        + "失败：" + result.getMessage());
            }
            JsonNode data = result.getData();
            JsonNode records = data == null ? null : data.get("record");
            if (records == null || !records.isArray() || records.size() == 0) {
                break;
            }
            for (JsonNode node : records) {
                try {
                    StoreOutcome outcome = storeRecord(node, alarmQuery, SOURCE_EDGE_API);
                    if (outcome.captureInserted) {
                        counter.captureStored++;
                    } else {
                        counter.skipped++;
                    }
                    if (outcome.alarmInserted) {
                        counter.alarmStored++;
                    }
                } catch (Exception e) {
                    counter.failed++;
                    log.warn("单条边缘记录入库失败：{}", e.getMessage());
                }
            }
            int total = data.path("total_num").asInt(0);
            if (page * pageSize >= total) {
                break;
            }
        }
        return counter;
    }

    private StoreOutcome storeRecord(JsonNode node, boolean alarmQuery, String sourceType) {
        BigDecimal similarity = decimal(node, "similarity");
        double threshold = doubleValue(node, "threshold", 80.0);
        String libType = text(node, "lib_type");
        String alarmType = text(node, "alarm_type");
        String channelNo = text(node, "channel");
        String cameraName = text(node, "camera_name");
        String id = sourceRecordId(node, channelNo);
        String captureTimeText = alarmQuery ? text(node, "trigger") : text(node, "trigger");
        if (!StringUtils.hasText(captureTimeText)) {
            captureTimeText = text(node, "create_time");
        }
        LocalDateTime captureTime = DateUtils.parseDateTimeOrNow(captureTimeText);

        return transactionTemplate.execute(status -> {
            Channel channel = deviceService.resolveChannel(channelNo, cameraName);
            // 主表存在就复用，3.13 与 3.16 可能返回同一条抓拍。
            CaptureRecord capture = captureRepository.findBySourceTypeAndSourceRecordId(sourceType, id).orElse(null);
            boolean inserted = false;
            if (capture == null) {
                capture = new CaptureRecord();
                capture.setChannelId(channel.getChannelId());
                capture.setSourceType(sourceType);
                capture.setSourceRecordId(id);
                capture.setCaptureTime(captureTime);
                capture.setTriggerType(alarmQuery ? "ALARM" : "CAPTURE");
                capture.setImageUrl(firstText(node, "snap_path", "img_path"));
                capture.setQualityScore(decimal(node, "quality_score"));
                capture.setStatus(1);
                capture = captureRepository.save(capture);
                inserted = true;
            }

            FaceLibrary library = resolveLibrary(node, libType, alarmType);
            Person person = resolvePerson(node, library);

            FaceCaptureDetail detail = detailRepository.findById(capture.getCaptureId()).orElse(null);
            if (detail == null) {
                detail = new FaceCaptureDetail();
                detail.setCaptureId(capture.getCaptureId());
            }
            // 以本次边缘记录为准：如果当前记录已不再命中人员/人脸库，必须清空旧关联，
            // 否则旧人员（例如已从边缘删除的 wei）会一直挂在历史抓拍和告警上。
            detail.setFaceLibraryId(library == null ? null : library.getLibraryId());
            detail.setPersonId(person == null ? null : person.getPersonId());
            detail.setSimilarity(similarity);
            detail.setMatchResult(resolveMatchResult(node, libType, alarmType, similarity, threshold, alarmQuery));
            applyFaceAttr(node, detail);
            // 先 flush，确保 AFTER INSERT 触发器立即生成 3.13 的黑名单/陌生人告警。
            detailRepository.saveAndFlush(detail);

            int alarmInserted = 0;
            if (alarmQuery) {
                // 3.16 本身就是告警记录；即使 match_result=WHITE，也按边缘告警类型补入一条告警。
                // 3.13 的黑名单/陌生人告警由数据库触发器 trg_face_detail_ai 自动生成。
                int level = "2".equals(alarmType) || "3".equals(alarmType) ? 2 : 1;
                String dbAlarmType = ("2".equals(alarmType) || "3".equals(alarmType))
                        ? "FACE_STRANGER" : "FACE_BLACKLIST";
                // 3.16 的 create_time 是库图/人员图片的创建时间，不是告警发生时间；
                // 真正的抓拍/告警时间在 trigger 字段（已解析为 captureTime）。若误用 create_time，
                // 同一个人所有历史告警会显示成同一张库图的创建时间。
                LocalDateTime alarmTime = captureTime;
                int affected = jdbcTemplate.update(
                        "INSERT IGNORE INTO alarm (capture_id, alarm_type, alarm_level, alarm_time, alarm_status) "
                                + "VALUES (?, ?, ?, ?, 'PENDING')",
                        capture.getCaptureId(), dbAlarmType, level, alarmTime);
                if (affected > 0) {
                    alarmInserted = 1;
                } else {
                    // 已存在的 3.16 告警，补正历史 alarm_time（之前版本误用了 create_time）。
                    jdbcTemplate.update(
                            "UPDATE alarm SET alarm_time = ? WHERE capture_id = ? AND alarm_type = ?",
                            alarmTime, capture.getCaptureId(), dbAlarmType);
                }
            } else {
                // 触发器以 NOW() 生成 alarm_time；这里按需求改为边缘抓拍时间。
                jdbcTemplate.update(
                        "UPDATE alarm SET alarm_time = ? WHERE capture_id = ? AND alarm_status = 'PENDING'",
                        captureTime, capture.getCaptureId());
                Integer alarmCount = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM alarm WHERE capture_id = ?", Integer.class, capture.getCaptureId());
                if (alarmCount != null && alarmCount > 0) {
                    alarmInserted = 1;
                }
            }
            return new StoreOutcome(inserted, alarmInserted > 0);
        });
    }

    private FaceLibrary resolveLibrary(JsonNode node, String libType, String alarmType) {
        String externalId = text(node, "lib_id");
        String name = text(node, "lib_name");
        if (!StringUtils.hasText(externalId) && !StringUtils.hasText(name)) {
            if ("2".equals(alarmType) || "3".equals(alarmType)) {
                externalId = "STRANGER";
                name = "陌生人库";
            } else {
                return null;
            }
        }
        FaceLibrary library = null;
        if (StringUtils.hasText(externalId)) {
            library = libraryRepository.findFirstByExternalId(externalId).orElse(null);
        }
        if (library == null && StringUtils.hasText(name)) {
            library = libraryRepository.findByLibraryName(name).orElse(null);
        }
        if (library == null) {
            library = new FaceLibrary();
            library.setLibraryName(StringUtils.hasText(name) ? name : "边缘库" + externalId);
            library.setStatus(1);
            library.setSyncStatus(1);
        }
        if (StringUtils.hasText(externalId)) {
            library.setExternalId(externalId);
        }
        if (StringUtils.hasText(name) && !StringUtils.hasText(library.getLibraryName())) {
            library.setLibraryName(name);
        }
        String localType;

        if ("2".equals(alarmType) || "3".equals(alarmType)) {
            localType = "STRANGER";
        } else if ("1".equals(libType)) {
            localType = "BLACK";
        } else if ("2".equals(libType)) {
            localType = "WHITE";
        } else {
            localType = "STRANGER";
        }
        library.setLibraryType(localType);
        library.setLastSyncAt(LocalDateTime.now());
        library.setSyncMessage("从边缘抓拍/告警自动镜像");
        return libraryRepository.save(library);
    }

    private Person resolvePerson(JsonNode node, FaceLibrary library) {
        String imgId = text(node, "img_id");
        String personName = text(node, "person_name");
        if (!StringUtils.hasText(imgId)) {
            return null;
        }
        // 先在当前人脸库内按边缘图片ID查找，避免同一个 img_id 被其他库的历史人员误复用。
        Person person = library == null ? null
                : personRepository.findFirstByLibraryIdAndExternalId(library.getLibraryId(), imgId).orElse(null);
        if (person == null && library == null) {
            person = personRepository.findFirstByExternalId(imgId).orElse(null);
        }
        if (person == null) {
            // 抓拍查询通常只带 img_id，不一定带姓名；没有姓名/人员信息时不强行造一条人员档案。
            if (library == null || !StringUtils.hasText(personName)) {
                return null;
            }
            String personNo = imgId.length() > 50 ? imgId.substring(0, 50) : imgId;
            person = personRepository.findByLibraryIdAndPersonNo(library.getLibraryId(), personNo).orElse(null);
            if (person == null) {
                person = new Person();
                person.setLibraryId(library.getLibraryId());
                person.setPersonNo(personNo);
                person.setName(personName);
            }
        }
        if (!StringUtils.hasText(person.getPersonNo())) {
            person.setPersonNo(imgId.length() > 50 ? imgId.substring(0, 50) : imgId);
        }
        if (library != null) {
            person.setLibraryId(library.getLibraryId());
        }
        person.setExternalId(imgId);
        if (StringUtils.hasText(personName)) {
            person.setName(personName);
        }
        person.setGender(mapGender(text(node, "person_gender")));
        person.setAgeGroup(text(node, "person_age"));
        person.setPhotoUrl(text(node, "img_path"));
        person.setStatus(1);
        person.setSyncStatus(1);
        person.setLastSyncAt(LocalDateTime.now());
        person.setSyncMessage("从边缘抓拍/告警自动镜像");
        return personRepository.save(person);
    }

    private String resolveMatchResult(JsonNode node, String libType, String alarmType,
                                      BigDecimal similarity, double threshold, boolean alarmQuery) {
        if ("2".equals(alarmType) || "3".equals(alarmType)) {
            return "STRANGER";
        }
        String type = null;
        if ("1".equals(libType)) {
            type = "BLACK";
        } else if ("2".equals(libType)) {
            type = "WHITE";
        }
        if (type == null) {
            String imgId = text(node, "img_id");
            return StringUtils.hasText(imgId) ? "UNKNOWN" : "NO_MATCH";
        }
        if (alarmQuery) {
            // 3.16 是边缘产生的告警，保留其名单库分类，避免丢失告警记录。
            return type;
        }
        if (similarity != null && similarity.doubleValue() >= threshold) {
            return type;
        }
        return "NO_MATCH";
    }

    private void applyFaceAttr(JsonNode node, FaceCaptureDetail detail) {
        JsonNode attr = node.get("face_attr");
        if (attr == null || attr.isNull()) {
            return;
        }
        detail.setGender(mapGender(attr.path("gender_code").asText(null)));
        detail.setAgeGroup(attr.hasNonNull("st_age_value") ? attr.get("st_age_value").asText() : null);
        detail.setHasMask(stylePresent(attr, "st_respirator"));
        detail.setHasHat(stylePresent(attr, "cap_style"));
        detail.setHasGlasses(stylePresent(attr, "glass_style"));
        detail.setHasMustache(stylePresent(attr, "mustache_style"));
        detail.setExpression(attr.hasNonNull("st_expression") ? attr.get("st_expression").asText() : null);
    }

    private Integer stylePresent(JsonNode attr, String field) {
        if (!attr.hasNonNull(field)) {
            return null;
        }
        String v = attr.get(field).asText();
        if (!StringUtils.hasText(v)) {
            return null;
        }
        return v.toLowerCase().contains("none") ? 0 : 1;
    }

    private String sourceRecordId(JsonNode node, String channelNo) {
        String snapId = text(node, "snap_id");
        if (StringUtils.hasText(snapId)) {
            return limit(snapId, 80);
        }
        String imgId = text(node, "img_id");
        if (StringUtils.hasText(imgId)) {
            return limit(imgId, 80);
        }
        String snapPath = text(node, "snap_path");
        if (StringUtils.hasText(snapPath)) {
            return limit(snapPath, 80);
        }
        String seed = channelNo + "|" + text(node, "trigger") + "|" + text(node, "create_time");
        return "HASH_" + DigestUtils.md5DigestAsHex(seed.getBytes(StandardCharsets.UTF_8));
    }

    private void syncTodayStats(SyncResult result) {
        EdgeApiClient.EdgeResult edgeResult = edgeApiClient.getTodayStats();
        if (edgeResult.isOk() && edgeResult.getData() != null && edgeResult.getData().isObject()) {
            JsonNode data = edgeResult.getData();
            Map<String, Object> stats = new LinkedHashMap<>();
            data.fields().forEachRemaining(e -> stats.put(e.getKey(), e.getValue().asText()));
            result.setEdgeTodayStats(stats);
        }
        lastStatsSyncAt = LocalDateTime.now();
    }

    /**
     * 可选：接收边缘节点“数据推送”的 JSON。推送接口没有分页，直接解析 record。
     */
    public SyncResult handlePush(JsonNode payload) {
        SyncResult result = new SyncResult();
        result.setStartedAt(LocalDateTime.now());
        if (payload == null) {
            result.setMessage("推送内容为空");
            result.setFinishedAt(LocalDateTime.now());
            return result;
        }
        JsonNode data = payload.has("data") ? payload.get("data") : payload;
        JsonNode records = data.has("record") ? data.get("record") : data;
        if (!records.isArray()) {
            result.setMessage("推送内容中没有 record 数组");
            result.setFinishedAt(LocalDateTime.now());
            return result;
        }
        for (JsonNode node : records) {
            try {
                boolean alarm = node.hasNonNull("alarm_type") && node.path("alarm_type").asInt(0) > 0;
                StoreOutcome outcome = storeRecord(node, alarm, SOURCE_EDGE_PUSH);
                if (outcome.captureInserted) {
                    result.setCaptureCount(result.getCaptureCount() + 1);
                } else {
                    result.setSkippedCount(result.getSkippedCount() + 1);
                }
                if (alarm) {
                    result.setAlarmCount(result.getAlarmCount() + 1);
                }
            } catch (Exception e) {
                result.setFailedCount(result.getFailedCount() + 1);
                log.warn("推送记录入库失败: {}", e.getMessage());
            }
        }
        result.setSuccess(result.getFailedCount() == 0);
        result.setMessage(result.isSuccess() ? "推送处理完成" : "部分推送记录入库失败");
        result.setFinishedAt(LocalDateTime.now());
        sysLogService.record("边缘同步", "接收边缘推送",
                "capture=" + result.getCaptureCount() + ", failed=" + result.getFailedCount(), result.isSuccess());
        return result;
    }

    public LocalDateTime getLastCaptureSyncAt() {
        return lastCaptureSyncAt;
    }

    public LocalDateTime getLastAlarmSyncAt() {
        return lastAlarmSyncAt;
    }

    public LocalDateTime getLastStatsSyncAt() {
        return lastStatsSyncAt;
    }

    public SyncResult getLastResult() {
        return lastResult;
    }

    private String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private BigDecimal decimal(JsonNode node, String field) {
        if (!node.hasNonNull(field)) {
            return null;
        }
        try {
            return new BigDecimal(node.get(field).asText());
        } catch (Exception e) {
            return null;
        }
    }

    private double doubleValue(JsonNode node, String field, double fallback) {
        try {
            return node.hasNonNull(field) ? node.get(field).asDouble() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private String mapGender(String value) {
        if (!StringUtils.hasText(value)) {
            return "UNKNOWN";
        }
        String v = value.trim().toLowerCase();
        if ("1".equals(v) || "male".equals(v) || "男".equals(value)) {
            return "MALE";
        }
        if ("0".equals(v) || "female".equals(v) || "女".equals(value)) {
            return "FEMALE";
        }
        return "UNKNOWN";
    }

    private String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static class SyncCounter {
        int captureStored;
        int alarmStored;
        int skipped;
        int failed;
    }

    private static class StoreOutcome {
        final boolean captureInserted;
        final boolean alarmInserted;

        StoreOutcome(boolean captureInserted, boolean alarmInserted) {
            this.captureInserted = captureInserted;
            this.alarmInserted = alarmInserted;
        }
    }
}
