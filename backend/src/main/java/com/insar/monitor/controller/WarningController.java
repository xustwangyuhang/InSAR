package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.security.CurrentUser;
import com.insar.monitor.service.InsarService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/warnings")
public class WarningController {
    private final InsarService insarService;

    public WarningController(InsarService insarService) {
        this.insarService = insarService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false) String level,
        @RequestParam(required = false, defaultValue = "100") Integer limit
    ) {
        return ApiResponse.ok(insarService.listWarnings(projectId, level, limit));
    }

    @PostMapping("/{id}/handle")
    public ApiResponse<Map<String, Object>> handle(
        @PathVariable long id,
        @RequestBody Map<String, Object> body,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ApiResponse.ok(insarService.handleWarning(id, body, user));
    }
}
