package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.service.InsarService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final InsarService insarService;

    public ProductController(InsarService insarService) {
        this.insarService = insarService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(@RequestParam(required = false) Long projectId) {
        return ApiResponse.ok(insarService.listProducts(projectId));
    }

    @GetMapping("/latest")
    public ApiResponse<Map<String, Object>> latest(@RequestParam Long projectId, @RequestParam String type) {
        return ApiResponse.ok(insarService.latestProduct(projectId, type));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(insarService.getProduct(id));
    }

    @PostMapping("/upload-geotiff")
    public ApiResponse<Map<String, Object>> upload(
        @RequestParam("file") MultipartFile file,
        @RequestParam Map<String, String> params
    ) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.putAll(params);
        return ApiResponse.ok(insarService.uploadProduct(file, fields));
    }

    @PostMapping("/{id}/tiles")
    public ApiResponse<Map<String, Object>> tiles(@PathVariable long id) {
        return ApiResponse.ok(insarService.markProductTiles(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        insarService.deleteProduct(id);
        return ApiResponse.ok();
    }
}
