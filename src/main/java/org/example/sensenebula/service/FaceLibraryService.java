package org.example.sensenebula.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.sensenebula.dto.LibraryRequest;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.FaceLibrary;
import org.example.sensenebula.repository.ChannelRepository;
import org.example.sensenebula.repository.FaceLibraryRepository;
import org.example.sensenebula.repository.PersonRepository;
import org.example.sensenebula.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 人脸库管理服务。
 *
 * <p>本地库是系统主数据；创建/修改本地库后，按配置调用边缘节点 3.2/3.4 接口同步，
 * 成功时记录 external_id 和 sync_status=1，失败时保留本地数据并标记 sync_status=2，
 * 以便管理员重试，不把“未同步”误显示为“已同步”。</p>
 */
@Service
public class FaceLibraryService {

    private static final Logger log = LoggerFactory.getLogger(FaceLibraryService.class);

    private final FaceLibraryRepository libraryRepository;
    private final ChannelRepository channelRepository;
    private final PersonRepository personRepository;
    private final EdgeApiClient edgeApiClient;
    private final CurrentUser currentUser;
    private final SysLogService sysLogService;

    public FaceLibraryService(FaceLibraryRepository libraryRepository,
                              ChannelRepository channelRepository,
                              PersonRepository personRepository,
                              EdgeApiClient edgeApiClient,
                              CurrentUser currentUser,
                              SysLogService sysLogService) {
        this.libraryRepository = libraryRepository;
        this.channelRepository = channelRepository;
        this.personRepository = personRepository;
        this.edgeApiClient = edgeApiClient;
        this.currentUser = currentUser;
        this.sysLogService = sysLogService;
    }

    public PageResult<FaceLibrary> list(String keyword, String libraryType, Integer status, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String kw = keyword == null ? null : keyword.trim().toLowerCase();
        List<FaceLibrary> filtered = libraryRepository.findAll().stream()
                .filter(l -> !StringUtils.hasText(kw)
                        || (l.getLibraryName() != null && l.getLibraryName().toLowerCase().contains(kw)))
                .filter(l -> !StringUtils.hasText(libraryType) || libraryType.equalsIgnoreCase(l.getLibraryType()))
                .filter(l -> status == null || status.equals(l.getStatus()))
                .sorted(Comparator.comparing(FaceLibrary::getLibraryId).reversed())
                .collect(Collectors.toList());
        int total = filtered.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        return new PageResult<>(new ArrayList<>(filtered.subList(from, to)), total, safePage, safeSize);
    }

    public FaceLibrary getById(Long id) {
        return libraryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "人脸库不存在"));
    }

    @Transactional
    public FaceLibrary create(LibraryRequest request) {
        String name = request.getLibraryName().trim();
        if (libraryRepository.findByLibraryName(name).isPresent()) {
            throw new BusinessException(409, "人脸库名称已存在：" + name);
        }
        FaceLibrary library = new FaceLibrary();
        library.setLibraryName(name);
        library.setLibraryType(normalizeType(request.getLibraryType()));
        library.setDescription(request.getDescription());
        library.setCreatedBy(currentUser.userId());
        library.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        library.setSyncStatus(0);
        library = libraryRepository.save(library);
        sysLogService.record("人像库", "新增人脸库", "libraryId=" + library.getLibraryId() + ", name=" + name, true);
        if (!Boolean.FALSE.equals(request.getSyncEdge())) {
            syncToEdge(library);
        }
        return library;
    }

    @Transactional
    public FaceLibrary update(Long id, LibraryRequest request) {
        FaceLibrary library = getById(id);
        String name = request.getLibraryName().trim();
        FaceLibrary sameName = libraryRepository.findByLibraryName(name).orElse(null);
        if (sameName != null && !sameName.getLibraryId().equals(id)) {
            throw new BusinessException(409, "人脸库名称已存在：" + name);
        }
        library.setLibraryName(name);
        library.setLibraryType(normalizeType(request.getLibraryType()));
        library.setDescription(request.getDescription());
        if (request.getStatus() != null) {
            library.setStatus(request.getStatus());
        }
        library = libraryRepository.save(library);
        sysLogService.record("人像库", "修改人脸库", "libraryId=" + id + ", name=" + name, true);
        if (!Boolean.FALSE.equals(request.getSyncEdge())) {
            syncToEdge(library);
        }
        return library;
    }

    /** 停用/删除人脸库：被通道绑定时不允许停用。 */
    @Transactional
    public FaceLibrary disable(Long id) {
        FaceLibrary library = getById(id);
        if (!channelRepository.findByFaceLibraryId(id).isEmpty()) {
            throw new BusinessException(409, "人脸库仍被通道绑定，请先解绑再停用");
        }
        library.setStatus(0);
        library = libraryRepository.save(library);
        sysLogService.record("人像库", "停用人脸库", "libraryId=" + id, true);
        return library;
    }

    /**
     * 手动把本地人脸库推送到边缘节点（创建或修改）。
     */
    @Transactional
    public FaceLibrary syncToEdge(FaceLibrary library) {
        if ("STRANGER".equals(library.getLibraryType())) {
            // 边缘标准库接口只支持黑/白名单；陌生人库由边缘端独立开启。
            library.setSyncStatus(0);
            library.setSyncMessage("陌生人库不由标准人像库接口创建，请在边缘端开启陌生人功能");
            return libraryRepository.save(library);
        }
        try {
            com.fasterxml.jackson.databind.JsonNode data;
            int edgeType = toEdgeLibType(library.getLibraryType());
            if (StringUtils.hasText(library.getExternalId())) {
                EdgeApiClient.EdgeResult result = edgeApiClient.updateLibrary(
                        library.getExternalId(), library.getLibraryName(), edgeType);
                if (!result.isOk()) {
                    throw new BusinessException(502, result.getMessage());
                }
                data = result.getData();
            } else {
                EdgeApiClient.EdgeResult result = edgeApiClient.createLibrary(library.getLibraryName(), edgeType);
                if (!result.isOk()) {
                    throw new BusinessException(502, result.getMessage());
                }
                data = result.getData();
                if (data != null && data.has("lib_id")) {
                    library.setExternalId(data.get("lib_id").asText());
                }
            }
            if (!StringUtils.hasText(library.getExternalId()) && data != null && data.has("lib_id")) {
                library.setExternalId(data.get("lib_id").asText());
            }
            library.setSyncStatus(1);
            library.setLastSyncAt(LocalDateTime.now());
            library.setSyncMessage("同步成功");
            sysLogService.record("人像库", "同步人脸库到边缘", "libraryId=" + library.getLibraryId(), true);
        } catch (Exception e) {
            library.setSyncStatus(2);
            library.setSyncMessage(limit(e.getMessage(), 200));
            sysLogService.record("人像库", "同步人脸库到边缘", "libraryId=" + library.getLibraryId() + ", error=" + e.getMessage(), false);
            log.warn("人脸库同步失败 libraryId={}: {}", library.getLibraryId(), e.getMessage());
        }
        return libraryRepository.save(library);
    }

    /**
     * 从边缘节点 3.1 查询所有人像库并镜像到本地。
     * 这是“边缘 Web 维护 + 本系统镜像”的兼容方式；不会删除本地已有库。
     */
    @Transactional
    public int syncLibrariesFromEdge() {
        EdgeApiClient.EdgeResult result = edgeApiClient.getAllLibraries();
        if (!result.isOk()) {
            throw new BusinessException(502, "查询边缘人像库失败：" + result.getMessage());
        }
        JsonNode data = result.getData();
        if (data == null || !data.isArray()) {
            return 0;
        }
        int count = 0;
        for (JsonNode node : data) {
            String libId = text(node, "lib_id");
            String libName = text(node, "lib_name");
            if (!StringUtils.hasText(libId) || !StringUtils.hasText(libName)) {
                continue;
            }
            FaceLibrary library = libraryRepository.findFirstByExternalId(libId)
                    .orElseGet(() -> libraryRepository.findByLibraryName(libName).orElse(null));
            if (library == null) {
                library = new FaceLibrary();
                library.setLibraryName(libName);
                library.setCreatedBy(currentUser.userId());
            }
            library.setExternalId(libId);
            library.setLibraryType(fromEdgeLibType(node.path("lib_type").asInt(0)));
            library.setSyncStatus(1);
            library.setLastSyncAt(LocalDateTime.now());
            library.setSyncMessage("从边缘节点镜像");
            libraryRepository.save(library);
            count++;
        }
        sysLogService.record("人像库", "从边缘镜像人像库", "count=" + count, true);
        return count;
    }

    public List<FaceLibrary> all() {
        return libraryRepository.findByStatus(1);
    }

    private String normalizeType(String type) {
        if (!StringUtils.hasText(type)) {
            throw new BusinessException(400, "人脸库类型不能为空");
        }
        String v = type.trim().toUpperCase();
        if (!"WHITE".equals(v) && !"BLACK".equals(v) && !"STRANGER".equals(v)) {
            throw new BusinessException(400, "人脸库类型只能是 WHITE/BLACK/STRANGER");
        }
        return v;
    }

    private int toEdgeLibType(String libraryType) {
        if ("BLACK".equals(libraryType)) {
            return 1;
        }
        if ("WHITE".equals(libraryType)) {
            return 2;
        }
        throw new BusinessException(400, "仅黑白名单库支持标准边缘库同步");
    }

    private String fromEdgeLibType(int libType) {
        return libType == 1 ? "BLACK" : libType == 2 ? "WHITE" : "STRANGER";
    }

    private String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
