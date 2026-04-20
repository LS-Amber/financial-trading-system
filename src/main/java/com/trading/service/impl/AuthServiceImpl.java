package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.trading.common.enums.UserRole;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.common.util.JwtUtil;
import com.trading.dto.request.LoginRequest;
import com.trading.dto.request.RegisterRequest;
import com.trading.dto.response.LoginResponse;
import com.trading.dto.response.UserResponse;
import com.trading.entity.Account;
import com.trading.entity.User;
import com.trading.mapper.AccountMapper;
import com.trading.mapper.UserMapper;
import com.trading.service.AuthService;
import com.trading.support.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 认证服务实现
 *
 * 设计要点：
 * 1. 密码使用 BCryptPasswordEncoder 哈希存储，严禁明文
 * 2. 注册时同步创建资金账户（事务保证一致性）
 * 3. 登录返回 JWT Token，有效期2小时
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final AccountMapper accountMapper;
    private final JwtUtil jwtUtil;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthServiceImpl(UserMapper userMapper, AccountMapper accountMapper, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.accountMapper = accountMapper;
        this.jwtUtil = jwtUtil;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterRequest request) {
        // 1. 检查用户名是否已存在
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()));
        if (count > 0) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS);
        }

        // 2. 创建用户
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname() != null ? request.getNickname() : request.getUsername());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setRole(UserRole.USER.getCode());
        user.setStatus(1);
        userMapper.insert(user);

        // 3. 同步创建资金账户（余额初始为0）
        Account account = new Account();
        account.setUserId(user.getId());
        account.setBalance(BigDecimal.ZERO);
        account.setFrozenAmount(BigDecimal.ZERO);
        account.setVersion(0);
        accountMapper.insert(account);

        log.info("用户注册成功 | userId={} | username={}", user.getId(), user.getUsername());
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        log.info("收到登录请求 | username={}, password={}", request.getUsername(), request.getPassword());

        // 【临时调试】打印当前环境生成的正确哈希
        log.info("Debug: 当前环境 Test@123456 的正确哈希应为 -> {}", passwordEncoder.encode("Test@123456"));

        // 1. 查找用户
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()));
        if (user == null) {
            log.warn("登录失败：用户不存在 | username={}", request.getUsername());
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        log.info("查询到用户信息 | userId={}, 密码哈希={}", user.getId(), user.getPassword());

        // 2. 校验密码
        boolean matches = passwordEncoder.matches(request.getPassword(), user.getPassword());
        log.info("密码比对结果 | matches={}", matches);

        if (!matches) {
            throw new BusinessException(ResultCode.USER_PASSWORD_ERROR);
        }

        // 3. 检查用户状态
        if (user.getStatus() == 0) {
            throw new BusinessException(ResultCode.USER_DISABLED);
        }

        // 4. 生成 JWT Token
        String roleName = UserRole.fromCode(user.getRole()).name();
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), roleName);

        log.info("用户登录成功 | userId={} | username={}", user.getId(), user.getUsername());

        return LoginResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .role(roleName)
                .accessToken(token)
                .expiresIn(7200L)
                .build();
    }

    @Override
    public UserResponse getCurrentUser() {
        Long userId = UserContext.getUserId();
        log.info("获取当前用户信息 | userId={}", userId);

        User user = userMapper.selectById(userId);
        log.info("查询用户结果 | userId={} | user={}", userId, user);

        if (user == null) {
            log.warn("用户不存在 | userId={}", userId);
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole())
                .roleDesc(UserRole.fromCode(user.getRole()).getDesc())
                .status(user.getStatus())
                .createTime(user.getCreateTime())
                .build();
    }


}
