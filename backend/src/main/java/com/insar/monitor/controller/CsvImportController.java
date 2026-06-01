package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.service.InsarService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CsvImportController {
    private final InsarService insarService;

    public CsvImportController(InsarService insarService) {
        this.insarService = insarService;
    }

    @PostMapping("/csv/upload-points")
    public ApiResponse<Map<String, Object>> uploadPoints(
        @RequestParam Long projectId,
        @RequestParam("file") MultipartFile file
    ) {
        return ApiResponse.ok(insarService.importPointsCsv(projectId, file));
    }

    @GetMapping("/import-records")
    public ApiResponse<List<Map<String, Object>>> importRecords(@RequestParam(required = false) Long projectId) {
        return ApiResponse.ok(insarService.listImportRecords(projectId));
    }
}
