package org.example.sensenebula.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.SyncResult;
import org.example.sensenebula.exception.BusinessException;
import org.example.sensenebula.service.EdgeSyncService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 可选：接收边缘节点 HTTP 数据推送。
 *
 * <p>该接口不经过系统 JWT；使用边缘“数据推送”配置的 http_key 校验来源。
 * 推送内容应包含 data.record 数组（或 record 数组），字段与 3.13/3.16 一致。</p>
 */
@RestController
@RequestMapping("/api/edge")
public class EdgePushController {

    private final EdgeSyncService edgeSyncService;
    private final AppProperties properties;

    public EdgePushController(EdgeSyncService edgeSyncService, AppProperties properties) {
        this.edgeSyncService = edgeSyncService;
        this.properties = properties;
    }

    @PostMapping("/push")
    public ApiResponse<SyncResult> push(
            @RequestHeader(value = "http_key", required = false) String headerKey,
            @RequestParam(value = "http_key", required = false) String queryKey,
            @RequestBody JsonNode payload) {
        String configured = properties.getSync().getPushKey();
        String provided = StringUtils.hasText(headerKey) ? headerKey : queryKey;
        if (!StringUtils.hasText(configured) || !configured.equals(provided)) {
            throw new BusinessException(403, "推送校验失败：http_key 不正确");
        }
        return ApiResponse.ok(edgeSyncService.handlePush(payload));
    }
}
