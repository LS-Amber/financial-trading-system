package com.trading.support;

import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.common.util.JwtUtil;
import com.trading.common.util.TraceIdUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT 鉴权拦截器
 * 校验请求头中的 Bearer Token，并将用户信息存入 ThreadLocal
 */
@Slf4j
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;

    public AuthInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String traceId = TraceIdUtil.generate();
        MDC.put("traceId", traceId);

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String authHeader = request.getHeader(AUTH_HEADER);
        log.debug("鉴权拦截 | URI={} | authHeader={}", request.getRequestURI(), authHeader);

        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith(BEARER_PREFIX)) {
            log.warn("缺少 Authorization 头 | URI={}", request.getRequestURI());
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        String token = authHeader.substring(BEARER_PREFIX.length());
        log.debug("解析 Token | token={}", token);

        if (!jwtUtil.validateToken(token)) {
            log.warn("Token 校验失败 | URI={}", request.getRequestURI());
            throw new BusinessException(ResultCode.USER_TOKEN_INVALID);
        }

        Long userId = jwtUtil.getUserId(token);
        String role = jwtUtil.getRole(token);
        log.info("鉴权通过 | userId={} | role={} | URI={}", userId, role, request.getRequestURI());

        UserContext.set(userId, role);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 清理 ThreadLocal，防止内存泄漏
        UserContext.clear();
        TraceIdUtil.clear();
        MDC.clear();
    }
}