package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.service.FaceService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 人脸抓拍查询接口，供前端“人脸抓拍”页面使用。
 */
@RestController
@RequestMapping("/api/face")
public class FaceController {

    private final FaceService faceService;

    public FaceController(FaceService faceService) {
        this.faceService = faceService;
    }

    @GetMapping("/captures")
    public ApiResponse<PageResult<Map<String, Object>>> captures(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long channelId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BigDecimal minSimilarity,
            @RequestParam(required = false) BigDecimal maxSimilarity,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(faceService.list(start, end, channelId, result, keyword,
                minSimilarity, maxSimilarity, page, size));
    }

    @GetMapping("/captures/{id}")
    public ApiResponse<Map<String, Object>> captureDetail(@PathVariable Long id) {
        return ApiResponse.ok(faceService.detail(id));
    }

    /**
     * 抓拍图代理接口。前端可直接使用 /api/face/captures/{id}/image?token=xxx 作为 img src，
     * 后端用内存中的 edge sessionid 去 /ws 拉取图片，避免暴露边缘节点地址给浏览器。
     */
    @GetMapping("/captures/{id}/image")
    public ResponseEntity<byte[]> captureImage(@PathVariable Long id) {
        byte[] bytes = faceService.captureImage(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_JPEG);
        headers.setCacheControl("no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
