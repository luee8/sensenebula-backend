package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.LibraryRequest;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.model.FaceLibrary;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.FaceLibraryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

/**
 * 人像库管理接口（UC-02）。
 */
@RestController
@RequestMapping("/api/face-libraries")
public class LibraryController {

    private final FaceLibraryService libraryService;

    public LibraryController(FaceLibraryService libraryService) {
        this.libraryService = libraryService;
    }

    @GetMapping
    public ApiResponse<PageResult<FaceLibrary>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(libraryService.list(keyword, type, status, page, size));
    }

    @GetMapping("/options")
    public ApiResponse<List<FaceLibrary>> options() {
        return ApiResponse.ok(libraryService.all());
    }

    @GetMapping("/{id}")
    public ApiResponse<FaceLibrary> detail(@PathVariable Long id) {
        return ApiResponse.ok(libraryService.getById(id));
    }

    @PostMapping
    @RequireRole({"ADMIN"})
    public ApiResponse<FaceLibrary> create(@Valid @RequestBody LibraryRequest request) {
        return ApiResponse.ok(libraryService.create(request));
    }

    @PutMapping("/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<FaceLibrary> update(@PathVariable Long id, @Valid @RequestBody LibraryRequest request) {
        return ApiResponse.ok(libraryService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"ADMIN"})
    public ApiResponse<FaceLibrary> disable(@PathVariable Long id) {
        return ApiResponse.ok("已停用", libraryService.disable(id));
    }

    /** 手动重试把本地人脸库推送到边缘节点。 */
    @PostMapping("/{id}/sync")
    @RequireRole({"ADMIN"})
    public ApiResponse<FaceLibrary> sync(@PathVariable Long id) {
        FaceLibrary library = libraryService.getById(id);
        return ApiResponse.ok(libraryService.syncToEdge(library));
    }

    /** 从边缘节点查询所有人像库并镜像到本地。 */
    @PostMapping("/sync-from-edge")
    @RequireRole({"ADMIN"})
    public ApiResponse<Map<String, Object>> syncFromEdge() {
        int count = libraryService.syncLibrariesFromEdge();
        return ApiResponse.ok(java.util.Collections.singletonMap("mirrored", count));
    }
}
