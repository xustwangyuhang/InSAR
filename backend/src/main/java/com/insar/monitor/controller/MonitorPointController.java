package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.service.InsarService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/points")
public class MonitorPointController {
    private final InsarService insarService;

    public MonitorPointController(InsarService insarService) {
        this.insarService = insarService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false) String riskLevel,
        @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(insarService.listPoints(projectId, riskLevel, keyword));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(insarService.getPoint(id));
    }

    @GetMapping("/{id}/timeseries")
    public ApiResponse<Map<String, Object>> timeseries(@PathVariable long id) {
        return ApiResponse.ok(insarService.getPointTimeseries(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(insarService.updatePoint(id, body));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        insarService.deletePoint(id);
        return ApiResponse.ok();
    }
}
