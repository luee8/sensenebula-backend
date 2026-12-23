package org.example.sensenebula.controller;

import org.example.sensenebula.dto.ApiResponse;
import org.example.sensenebula.service.StatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 首页/统计分析接口。统计只基于数据库中已同步的数据。
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long channelId) {
        return ApiResponse.ok(statsService.overview(start, end, channelId));
    }

    @GetMapping("/trend")
    public ApiResponse<List<Map<String, Object>>> trend(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long channelId) {
        return ApiResponse.ok(statsService.trend(start, end, channelId));
    }

    @GetMapping("/distribution")
    public ApiResponse<Map<String, Object>> distribution(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Long channelId) {
        return ApiResponse.ok(statsService.distribution(start, end, channelId));
    }

    @GetMapping("/rank")
    public ApiResponse<List<Map<String, Object>>> rank(
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        return ApiResponse.ok(statsService.rank(start, end));
    }
}
