package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.service.ProfileAnalysisService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/profile-analysis")
public class ProfileAnalysisController {
    private final ProfileAnalysisService profileAnalysisService;

    public ProfileAnalysisController(ProfileAnalysisService profileAnalysisService) {
        this.profileAnalysisService = profileAnalysisService;
    }

    @PostMapping("/sample")
    public ApiResponse<Map<String, Object>> sample(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(profileAnalysisService.sampleProfile(body));
    }

    @PostMapping("/point-timeseries")
    public ApiResponse<Map<String, Object>> pointTimeSeries(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(profileAnalysisService.samplePointTimeSeries(body));
    }

    @PostMapping(value = "/point-timeseries-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> pointTimeSeriesCsv(
        @RequestParam("file") MultipartFile file,
        @RequestParam("productIds") String productIds,
        @RequestParam(defaultValue = "3") int windowSize
    ) {
        byte[] content = profileAnalysisService.exportPointTimeSeriesCsv(file, productIds, windowSize);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("point-timeseries.csv", StandardCharsets.UTF_8)
                .build()
                .toString())
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(content);
    }
}
