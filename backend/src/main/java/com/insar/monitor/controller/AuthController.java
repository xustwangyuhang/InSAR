package com.insar.monitor.controller;

import com.insar.monitor.common.ApiResponse;
import com.insar.monitor.security.CurrentUser;
import com.insar.monitor.service.AuthService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(authService.login(String.valueOf(body.get("username")), String.valueOf(body.get("password"))));
    }

    @GetMapping("/info")
    public ApiResponse<Map<String, Object>> info(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(authService.info(user));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok();
    }
}
