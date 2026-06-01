package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.service.InsarService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final InsarService insarService;

    public DashboardController(InsarService insarService) {
        this.insarService = insarService;
    }

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(@RequestParam(required = false) Long projectId) {
        return ApiResponse.ok(insarService.dashboardOverview(projectId));
    }

    @GetMapping("/risk-count")
    public ApiResponse<List<Map<String, Object>>> riskCount(@RequestParam(required = false) Long projectId) {
        return ApiResponse.ok(insarService.dashboardRiskCount(projectId));
    }

    @GetMapping("/top-deformation")
    public ApiResponse<List<Map<String, Object>>> topDeformation(
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false) Integer limit
    ) {
        return ApiResponse.ok(insarService.dashboardTopDeformation(projectId, limit));
    }

    @GetMapping("/warnings")
    public ApiResponse<List<Map<String, Object>>> warnings(
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false, defaultValue = "20") Integer limit
    ) {
        return ApiResponse.ok(insarService.listWarnings(projectId, null, limit));
    }

    @GetMapping("/trend")
    public ApiResponse<List<Map<String, Object>>> trend(@RequestParam(required = false) Long projectId) {
        return ApiResponse.ok(insarService.dashboardTrend(projectId));
    }
}
