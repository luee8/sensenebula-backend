package org.example.sensenebula.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.dto.PersonRequest;
import org.example.sensenebula.dto.PersonView;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.model.FaceLibrary;
import org.example.sensenebula.model.Person;
import org.example.sensenebula.repository.FaceLibraryRepository;
import org.example.sensenebula.repository.PersonRepository;
import org.example.sensenebula.security.CurrentUser;
import org.example.sensenebula.util.MaskUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 人员档案服务（人脸库成员）。
 *
 * <p>人员照片保存到后端 uploads 目录；同步到边缘节点时调用 3.7 单张人脸入库接口。
 * 人员更新如果已有外部图片 ID，会先删除旧图再上传新图，避免 img_id 重复。
 * 同步失败只标记 sync_status=2，不影响本地档案保存，管理员可稍后重试。</p>
 */
@Service
public class PersonService {

    private static final Logger log = LoggerFactory.getLogger(PersonService.class);

    private final PersonRepository personRepository;
    private final FaceLibraryRepository libraryRepository;
    private final EdgeApiClient edgeApiClient;
    private final CurrentUser currentUser;
    private final SysLogService sysLogService;
    private final AppProperties properties;

    public PersonService(PersonRepository personRepository,
                         FaceLibraryRepository libraryRepository,
                         EdgeApiClient edgeApiClient,
                         CurrentUser currentUser,
                         SysLogService sysLogService,
                         AppProperties properties) {
        this.personRepository = personRepository;
        this.libraryRepository = libraryRepository;
        this.edgeApiClient = edgeApiClient;
        this.currentUser = currentUser;
        this.sysLogService = sysLogService;
        this.properties = properties;
    }

    public PageResult<PersonView> list(Long libraryId, String keyword, Integer status, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String kw = keyword == null ? null : keyword.trim().toLowerCase();
        Map<Long, String> libraryNames = new HashMap<>();
        for (FaceLibrary library : libraryRepository.findAll()) {
            libraryNames.put(library.getLibraryId(), library.getLibraryName());
        }
        List<Person> filtered = personRepository.findAll().stream()
                .filter(p -> libraryId == null || libraryId.equals(p.getLibraryId()))
                .filter(p -> !StringUtils.hasText(kw)
                        || (p.getName() != null && p.getName().toLowerCase().contains(kw))
                        || (p.getPersonNo() != null && p.getPersonNo().toLowerCase().contains(kw)))
                .filter(p -> status == null || status.equals(p.getStatus()))
                .sorted(Comparator.comparing(Person::getPersonId).reversed())
                .collect(Collectors.toList());
        int total = filtered.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<PersonView> views = new ArrayList<>();
        for (Person person : filtered.subList(from, to)) {
            views.add(toView(person, libraryNames.get(person.getLibraryId())));
        }
        return new PageResult<>(views, total, safePage, safeSize);
    }

    public PersonView getView(Long id) {
        Person person = getEntity(id);
        FaceLibrary library = libraryRepository.findById(person.getLibraryId()).orElse(null);
        return toView(person, library == null ? null : library.getLibraryName());
    }

    public Person getEntity(Long id) {
        return personRepository.findById(id).orElseThrow(() -> new BusinessException(404, "人员不存在"));
    }

    @Transactional
    public PersonView create(PersonRequest request) {
        FaceLibrary library = libraryRepository.findById(request.getLibraryId())
                .orElseThrow(() -> new BusinessException(404, "所属人脸库不存在"));
        String personNo = request.getPersonNo().trim();
        if (personRepository.findByLibraryIdAndPersonNo(library.getLibraryId(), personNo).isPresent()) {
            throw new BusinessException(409, "同一人脸库内人员编号已存在：" + personNo);
        }
        Person person = new Person();
        person.setLibraryId(library.getLibraryId());
        person.setPersonNo(personNo);
        applyFields(person, request);
        person.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        person.setSyncStatus(0);
        person = personRepository.save(person);
        sysLogService.record("人员", "新增人员", "personId=" + person.getPersonId() + ", name=" + person.getName(), true);
        if (!Boolean.FALSE.equals(request.getSyncEdge())) {
            syncToEdge(person);
        }
        return toView(person, library.getLibraryName());
    }

    @Transactional
    public PersonView update(Long id, PersonRequest request) {
        Person person = getEntity(id);
        FaceLibrary library = libraryRepository.findById(request.getLibraryId())
                .orElseThrow(() -> new BusinessException(404, "所属人脸库不存在"));
        String personNo = request.getPersonNo().trim();
        Person same = personRepository.findByLibraryIdAndPersonNo(library.getLibraryId(), personNo).orElse(null);
        if (same != null && !same.getPersonId().equals(id)) {
            throw new BusinessException(409, "同一人脸库内人员编号已存在：" + personNo);
        }
        person.setLibraryId(library.getLibraryId());
        person.setPersonNo(personNo);
        applyFields(person, request);
        if (request.getStatus() != null) {
            person.setStatus(request.getStatus());
        }
        person = personRepository.save(person);
        sysLogService.record("人员", "修改人员", "personId=" + id + ", name=" + person.getName(), true);
        if (!Boolean.FALSE.equals(request.getSyncEdge())) {
            syncToEdge(person);
        }
        return toView(person, library.getLibraryName());
    }

    private void applyFields(Person person, PersonRequest request) {
        person.setName(request.getName().trim());
        person.setGender(normalizeGender(request.getGender()));
        person.setAgeGroup(request.getAgeGroup());
        // 列表/详情返回的手机号是脱敏值；更新时请求未携带 phone 则保留原值，
        // 避免前端编辑其他字段时把数据库里的手机号覆盖成“138****1234”。
        if (request.getPhone() != null) {
            String phone = request.getPhone().trim();
            person.setPhone(phone.isEmpty() ? null : phone);
        }
        // 照片通过专用上传接口维护；未携带 photoUrl 时保留原有本地/边缘图片路径。
        if (request.getPhotoUrl() != null) {
            person.setPhotoUrl(request.getPhotoUrl());
        }
        person.setValidFrom(request.getValidFrom());
        person.setValidTo(request.getValidTo());
    }

    /**
     * 上传/替换人员照片。照片保存到 uploads/person 目录，并尽量同步到边缘。
     */
    @Transactional
    public PersonView uploadPhoto(Long id, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "上传照片不能为空");
        }
        String original = file.getOriginalFilename() == null ? "face.jpg" : file.getOriginalFilename();
        String lower = original.toLowerCase();
        if (!(lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".bmp") || lower.endsWith(".tif") || lower.endsWith(".tiff"))) {
            throw new BusinessException(400, "照片格式仅支持 jpg/jpeg/png/bmp/tif");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new BusinessException(400, "照片大小不能超过 5MB");
        }
        try {
            Path dir = Paths.get(properties.getUpload().getDir(), "person");
            Files.createDirectories(dir);
            String ext = lower.substring(lower.lastIndexOf('.'));
            String filename = UUID.randomUUID().toString().replace("-", "") + ext;
            Path target = dir.resolve(filename);
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

            Person person = getEntity(id);
            person.setPhotoUrl("person/" + filename);
            person = personRepository.save(person);
            sysLogService.record("人员", "上传人员照片", "personId=" + id + ", file=" + filename, true);
            syncToEdge(person);
            return toView(person, libraryRepository.findById(person.getLibraryId()).map(FaceLibrary::getLibraryName).orElse(null));
        } catch (IOException e) {
            throw new BusinessException(500, "保存人员照片失败：" + e.getMessage());
        }
    }

    /** 读取本地照片；本地不存在时按 edge 图片路径代理下载。 */
    public byte[] photoBytes(Long id) {
        Person person = getEntity(id);
        byte[] local = readLocalPhoto(person.getPhotoUrl());
        if (local != null && local.length > 0) {
            return local;
        }
        if (StringUtils.hasText(person.getPhotoUrl())) {
            return edgeApiClient.downloadResource(person.getPhotoUrl());
        }
        throw new BusinessException(404, "该人员没有照片");
    }

    /** 停用人员；不物理删除，避免破坏历史抓拍/告警关联。 */
    @Transactional
    public PersonView disable(Long id) {
        Person person = getEntity(id);
        person.setStatus(0);
        person = personRepository.save(person);
        sysLogService.record("人员", "停用人员", "personId=" + id, true);
        if (StringUtils.hasText(person.getExternalId())) {
            try {
                FaceLibrary library = libraryRepository.findById(person.getLibraryId()).orElse(null);
                if (library != null && StringUtils.hasText(library.getExternalId())) {
                    edgeApiClient.deleteFace(library.getExternalId(), person.getExternalId());
                }
            } catch (Exception e) {
                log.warn("停用人员时删除边缘人脸失败 personId={}: {}", id, e.getMessage());
            }
        }
        return toView(person, libraryRepository.findById(person.getLibraryId()).map(FaceLibrary::getLibraryName).orElse(null));
    }

    /**
     * 把本地人员照片同步到边缘节点（3.7 单张人脸图片入库）。
     */
    @Transactional
    public Person syncToEdge(Person person) {
        FaceLibrary library = libraryRepository.findById(person.getLibraryId()).orElse(null);
        if (library == null || !StringUtils.hasText(library.getExternalId())) {
            person.setSyncStatus(2);
            person.setSyncMessage("所属人脸库尚未同步到边缘，无法上传人员");
            return personRepository.save(person);
        }
        if ("STRANGER".equals(library.getLibraryType())) {
            person.setSyncStatus(0);
            person.setSyncMessage("陌生人库由边缘端维护，不调用标准人脸入库接口");
            return personRepository.save(person);
        }
        byte[] imageBytes = readLocalPhoto(person.getPhotoUrl());
        if (imageBytes == null || imageBytes.length == 0) {
            person.setSyncStatus(2);
            person.setSyncMessage("本地没有可上传的照片文件，请先上传照片");
            return personRepository.save(person);
        }
        try {
            // 更新已有人员时先删除旧图，避免 edge img_id 重复。
            if (StringUtils.hasText(person.getExternalId())) {
                try {
                    edgeApiClient.deleteFace(library.getExternalId(), person.getExternalId());
                } catch (Exception e) {
                    log.warn("删除旧边缘人脸失败，将继续尝试上传新图: {}", e.getMessage());
                }
            }
            EdgeApiClient.EdgeResult result = edgeApiClient.addFace(
                    library.getExternalId(), person.getPersonNo(), person.getName(), person.getGender(),
                    person.getAgeGroup(), null, null,
                    StringUtils.hasText(person.getExternalId()) ? person.getExternalId() : null,
                    imageBytes, fileName(person.getPhotoUrl()));
            if (!result.isOk()) {
                throw new BusinessException(502, result.getMessage());
            }
            JsonNode data = result.getData();
            if (data != null && data.hasNonNull("img_id")) {
                person.setExternalId(data.get("img_id").asText());
            }
            person.setSyncStatus(1);
            person.setLastSyncAt(LocalDateTime.now());
            person.setSyncMessage("同步成功");
            sysLogService.record("人员", "同步人员到边缘", "personId=" + person.getPersonId(), true);
        } catch (Exception e) {
            person.setSyncStatus(2);
            person.setSyncMessage(limit(e.getMessage(), 200));
            sysLogService.record("人员", "同步人员到边缘", "personId=" + person.getPersonId() + ", error=" + e.getMessage(), false);
            log.warn("人员同步失败 personId={}: {}", person.getPersonId(), e.getMessage());
        }
        return personRepository.save(person);
    }

    /**
     * 从边缘节点 3.10 查询人脸图片并镜像为本地人员。
     * 仅用于课程环境“边缘 Web 维护 + 后端镜像”的兼容方式，不删除本地已有人员。
     */
    @Transactional
    public int syncFromEdge() {
        int count = 0;
        for (FaceLibrary library : libraryRepository.findAll()) {
            if (!StringUtils.hasText(library.getExternalId())
                    || "STRANGER".equals(library.getLibraryType())) {
                continue;
            }
            for (int page = 1; page <= 10; page++) {
                EdgeApiClient.EdgeResult result = edgeApiClient.queryFaces(
                        library.getExternalId(), page, 50, null);
                if (!result.isOk() || result.getData() == null) {
                    break;
                }
                JsonNode record = result.getData().get("record");
                if (record == null || !record.isArray() || record.size() == 0) {
                    break;
                }
                for (JsonNode node : record) {
                    count += upsertFromEdge(library, node);
                }
                int total = result.getData().path("total_num").asInt(0);
                if (page * 50 >= total) {
                    break;
                }
            }
        }
        sysLogService.record("人员", "从边缘镜像人员", "count=" + count, true);
        return count;
    }

    private int upsertFromEdge(FaceLibrary library, JsonNode node) {
        String imgId = text(node, "img_id");
        if (!StringUtils.hasText(imgId)) {
            return 0;
        }
        Person person = personRepository.findFirstByLibraryIdAndExternalId(library.getLibraryId(), imgId).orElse(null);
        String personNo = imgId.length() > 50 ? imgId.substring(0, 50) : imgId;
        if (person == null) {
            person = personRepository.findByLibraryIdAndPersonNo(library.getLibraryId(), personNo).orElse(null);
        }
        if (person == null) {
            person = new Person();
            person.setLibraryId(library.getLibraryId());
            person.setPersonNo(personNo);
        }
        person.setExternalId(imgId);
        person.setName(textOr(node, "person_name", "边缘人员"));
        person.setGender(normalizeGender(text(node, "person_gender")));
        person.setAgeGroup(text(node, "person_age"));
        person.setPhotoUrl(text(node, "img_path"));
        person.setStatus(1);
        person.setSyncStatus(1);
        person.setLastSyncAt(LocalDateTime.now());
        person.setSyncMessage("从边缘节点镜像");
        personRepository.save(person);
        return 1;
    }

    private byte[] readLocalPhoto(String photoUrl) {
        if (!StringUtils.hasText(photoUrl)) {
            return null;
        }
        String p = photoUrl.replace('\\', '/');
        if (p.startsWith("/")) {
            p = p.substring(1);
        }
        if (p.startsWith("uploads/")) {
            p = p.substring("uploads/".length());
        }
        if (p.startsWith("facebase/") || p.startsWith("record/")) {
            return null;
        }
        Path base = Paths.get(properties.getUpload().getDir()).toAbsolutePath().normalize();
        Path file = base.resolve(p).normalize();
        if (!file.startsWith(base) || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }

    private PersonView toView(Person person, String libraryName) {
        PersonView view = new PersonView();
        view.setPersonId(person.getPersonId());
        view.setLibraryId(person.getLibraryId());
        view.setLibraryName(libraryName);
        view.setPersonNo(person.getPersonNo());
        view.setExternalId(person.getExternalId());
        view.setName(person.getName());
        view.setGender(person.getGender());
        view.setAgeGroup(person.getAgeGroup());
        view.setPhone(MaskUtils.maskPhone(person.getPhone()));
        view.setPhotoUrl(person.getPhotoUrl());
        view.setValidFrom(person.getValidFrom());
        view.setValidTo(person.getValidTo());
        view.setStatus(person.getStatus());
        view.setSyncStatus(person.getSyncStatus());
        view.setLastSyncAt(person.getLastSyncAt());
        view.setSyncMessage(person.getSyncMessage());
        view.setCreatedAt(person.getCreatedAt());
        return view;
    }

    private String normalizeGender(String gender) {
        if (!StringUtils.hasText(gender)) {
            return "UNKNOWN";
        }
        String v = gender.trim().toUpperCase();
        if ("1".equals(v) || "MALE".equals(v) || "男".equals(gender)) {
            return "MALE";
        }
        if ("0".equals(v) || "FEMALE".equals(v) || "女".equals(gender)) {
            return "FEMALE";
        }
        return "UNKNOWN";
    }

    private String fileName(String photoUrl) {
        if (!StringUtils.hasText(photoUrl)) {
            return "face.jpg";
        }
        int i = photoUrl.lastIndexOf('/');
        return i >= 0 ? photoUrl.substring(i + 1) : photoUrl;
    }

    private String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private String textOr(JsonNode node, String field, String fallback) {
        String value = text(node, field);
        return StringUtils.hasText(value) ? value : fallback;
    }

    private String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
