package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.dto.PersonRequest;
import org.example.sensenebula.dto.PersonView;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.PersonService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import java.util.Collections;
import java.util.Map;

/**
 * 人员档案接口（UC-02）。
 */
@RestController
@RequestMapping("/api/persons")
public class PersonController {

    private final PersonService personService;

    public PersonController(PersonService personService) {
        this.personService = personService;
    }

    @GetMapping
    public ApiResponse<PageResult<PersonView>> list(
            @RequestParam(required = false) Long libraryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(personService.list(libraryId, keyword, status, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<PersonView> detail(@PathVariable Long id) {
        return ApiResponse.ok(personService.getView(id));
    }

    @PostMapping
    @RequireRole({"ADMIN"})
    public ApiResponse<PersonView> create(@Valid @RequestBody PersonRequest request) {
        return ApiResponse.ok(personService.create(request));
    }

    @PutMapping("/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<PersonView> update(@PathVariable Long id, @Valid @RequestBody PersonRequest request) {
        return ApiResponse.ok(personService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<PersonView> disable(@PathVariable Long id) {
        return ApiResponse.ok("已停用", personService.disable(id));
    }

    @PostMapping("/{id}/photo")
    @RequireRole({"ADMIN"})
    public ApiResponse<PersonView> uploadPhoto(@PathVariable Long id,
                                               @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(personService.uploadPhoto(id, file));
    }

    /**
     * 人员底图代理接口。前端 <img> 可使用 /api/persons/{id}/photo?token=xxx。
     */
    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        byte[] bytes = personService.photoBytes(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        headers.setCacheControl("no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    /** 从边缘节点 3.10 镜像库内人脸到本地人员表。 */
    @PostMapping("/sync-from-edge")
    @RequireRole({"ADMIN"})
    public ApiResponse<Map<String, Object>> syncFromEdge() {
        int count = personService.syncFromEdge();
        return ApiResponse.ok(Collections.singletonMap("mirrored", count));
    }
}
