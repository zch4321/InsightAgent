package org.zch.agent.data.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.zch.agent.common.api.ApiResponse;
import org.zch.agent.data.dto.ActiveUsersResponse;
import org.zch.agent.data.dto.MetricPointResponse;
import org.zch.agent.data.dto.MetricValueResponse;
import org.zch.agent.data.service.RealtimeMetricService;

import java.util.List;

@RestController
@RequestMapping("/api/data")
public class RealtimeDataController {

    private final RealtimeMetricService realtimeMetricService;

    public RealtimeDataController(RealtimeMetricService realtimeMetricService) {
        this.realtimeMetricService = realtimeMetricService;
    }

    @GetMapping("/realtime/pv")
    public ApiResponse<MetricValueResponse> pv() {
        return ApiResponse.ok(realtimeMetricService.currentPv());
    }

    @GetMapping("/realtime/uv")
    public ApiResponse<MetricValueResponse> uv() {
        return ApiResponse.ok(realtimeMetricService.currentUv());
    }

    @GetMapping("/realtime/tokens")
    public ApiResponse<MetricValueResponse> tokens() {
        return ApiResponse.ok(realtimeMetricService.currentTokens());
    }

    @GetMapping("/realtime/active-users")
    public ApiResponse<ActiveUsersResponse> activeUsers() {
        return ApiResponse.ok(realtimeMetricService.activeUsers());
    }

    @GetMapping("/trends")
    public ApiResponse<List<MetricPointResponse>> trends(
            @RequestParam(defaultValue = "conversation") String type,
            @RequestParam(defaultValue = "30m") String range
    ) {
        return ApiResponse.ok(realtimeMetricService.trends(type, range));
    }
}