package com.trading.service;

import com.trading.dto.request.LoginRequest;
import com.trading.dto.request.RegisterRequest;
import com.trading.dto.response.LoginResponse;
import com.trading.dto.response.UserResponse;

/**
 * 认证服务接口
 */
public interface AuthService {

    /**
     * 用户注册
     */
    void register(RegisterRequest request);

    /**
     * 用户登录
     */
    LoginResponse login(LoginRequest request);

    /**
     * 获取当前用户信息
     */
    UserResponse getCurrentUser();
}
