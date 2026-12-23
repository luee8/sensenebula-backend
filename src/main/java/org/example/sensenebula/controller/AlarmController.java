package org.example.sensenebula.controller;

import org.example.sensenebula.dto.AlarmStatusRequest;
import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.dto.PageResult;
import org.example.sensenebula.security.RequireRole;
import org.example.sensenebula.service.AlarmService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Map;

/**
 * 人脸告警中心接口。
 */
@RestController
@RequestMapping("/api")
public class AlarmController {

    private final AlarmService alarmService;

    public AlarmController(AlarmService alarmService) {
        this.alarmService = alarmService;
    }

    @GetMapping({"/face/alarms", "/alarms"})
    public ApiResponse<PageResult<Map<String, Object>>> list(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long channelId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(alarmService.list(start, end, channelId, status, type, keyword, page, size));
    }

    @GetMapping({"/alarms/{id}", "/face/alarms/{id}"})
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResponse.ok(alarmService.detail(id));
    }

    /**
     * 告警处置：值班员、管理员可操作。
     */
    @PutMapping("/alarms/{id}/status")
    @RequireRole({"ADMIN", "GUARD"})
    public ApiResponse<Map<String, Object>> updateStatus(@PathVariable Long id,
                                                         @Valid @RequestBody AlarmStatusRequest request) {
        return ApiResponse.ok(alarmService.updateStatus(id, request));
    }
}
