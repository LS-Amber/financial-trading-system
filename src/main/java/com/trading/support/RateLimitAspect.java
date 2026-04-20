package com.trading.support;

import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 限流切面
 *
 * 实现原理：
 * 使用 Redis INCR + EXPIRE 实现简化版固定窗口计数器限流
 * - 每个用户+接口 维度一个计数器
 * - 计数器在窗口期内递增
 * - 超过阈值则拒绝请求
 *
 * 面试要点：
 * - 固定窗口 vs 滑动窗口 vs 令牌桶 vs 漏桶的区别
 * - 本项目使用固定窗口，简单有效，适合简历项目
 * - 生产环境推荐 Sentinel 或 Guava RateLimiter
 */
@Slf4j
@Aspect
@Component
public class RateLimitAspect {

    private final StringRedisTemplate redisTemplate;

    public RateLimitAspect(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        Long userId = UserContext.getUserId();
        String methodName = joinPoint.getSignature().getName();
        String key = "trading:ratelimit:" + rateLimit.prefix() + ":" + userId + ":" + methodName;

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            // 首次请求，设置过期时间
            redisTemplate.expire(key, rateLimit.windowSeconds(), TimeUnit.SECONDS);
        }

        if (count != null && count > rateLimit.maxRequests()) {
            log.warn("限流拦截 | userId={} | method={} | count={} | limit={}",
                    userId, methodName, count, rateLimit.maxRequests());
            throw new BusinessException(ResultCode.RATE_LIMITED, rateLimit.message());
        }

        return joinPoint.proceed();
    }
}
