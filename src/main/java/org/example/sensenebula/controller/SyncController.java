package org.example.sensenebula.controller;

import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.SyncResult;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.EdgeApiClient;
import org.example.sensenebula.service.EdgeSyncService;
import org.example.sensenebula.service.FaceLibraryService;
import org.example.sensenebula.service.PersonService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 边缘同步管理与状态接口。
 */
@RestController
@RequestMapping("/api/sync")
public class SyncController {

    private final EdgeSyncService edgeSyncService;
    private final FaceLibraryService libraryService;
    private final PersonService personService;
    private final EdgeApiClient edgeApiClient;
    private final AppProperties properties;

    public SyncController(EdgeSyncService edgeSyncService,
                          FaceLibraryService libraryService,
                          PersonService personService,
                          EdgeApiClient edgeApiClient,
                          AppProperties properties) {
        this.edgeSyncService = edgeSyncService;
        this.libraryService = libraryService;
        this.personService = personService;
        this.edgeApiClient = edgeApiClient;
        this.properties = properties;
    }

    /**
     * 手动触发抓拍/告警/当天统计同步。可选传入 start/end（yyyy-MM-dd HH:mm:ss）。
     */
    @PostMapping("/trigger")
    @RequireRole({"ADMIN"})
    public ApiResponse<SyncResult> trigger(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        LocalDateTime startTime = start == null ? null : org.example.sensenebula.util.DateUtils.parseDateTime(start);
        LocalDateTime endTime = end == null ? null : org.example.sensenebula.util.DateUtils.parseDateTime(end);
        return ApiResponse.ok(edgeSyncService.syncAll(startTime, endTime));
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("syncEnabled", properties.getSync().isEnabled());
        result.put("captureSyncEnabled", properties.getSync().isCaptureEnabled());
        result.put("alarmSyncEnabled", properties.getSync().isAlarmEnabled());
        result.put("lastCaptureSyncAt", edgeSyncService.getLastCaptureSyncAt());
        result.put("lastAlarmSyncAt", edgeSyncService.getLastAlarmSyncAt());
        result.put("lastStatsSyncAt", edgeSyncService.getLastStatsSyncAt());
        result.put("lastResult", edgeSyncService.getLastResult());
        result.put("edgeSessionActive", edgeApiClient.hasSession());
        result.put("edgeSessionLastUsedAt", edgeApiClient.getSessionLastUsedAt());
        return ApiResponse.ok(result);
    }

    @PostMapping("/libraries-from-edge")
    @RequireRole({"ADMIN"})
    public ApiResponse<Map<String, Object>> librariesFromEdge() {
        int count = libraryService.syncLibrariesFromEdge();
        return ApiResponse.ok(java.util.Collections.singletonMap("mirrored", count));
    }

    @PostMapping("/persons-from-edge")
    @RequireRole({"ADMIN"})
    public ApiResponse<Map<String, Object>> personsFromEdge() {
        int count = personService.syncFromEdge();
        return ApiResponse.ok(java.util.Collections.singletonMap("mirrored", count));
    }
}
