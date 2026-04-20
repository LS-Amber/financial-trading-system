package com.trading.controller;

import com.trading.common.result.Result;
import com.trading.dto.request.LoginRequest;
import com.trading.dto.request.RegisterRequest;
import com.trading.dto.response.LoginResponse;
import com.trading.dto.response.UserResponse;
import com.trading.service.AuthService;
import com.trading.support.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * 认证接口
 */
@Tag(name = "认证模块", description = "注册、登录、用户信息")
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "用户注册")
    @PostMapping("/register")
    @AuditLog(module = "AUTH", action = "REGISTER", description = "用户注册")
    public Result<Void> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return Result.success();
    }

    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.success(authService.login(request));
    }

    @Operation(summary = "获取当前用户信息")
    @GetMapping("/me")
    public Result<UserResponse> currentUser() {
        return Result.success(authService.getCurrentUser());
    }
}
