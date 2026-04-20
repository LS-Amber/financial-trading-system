package com.trading.support;

import java.lang.annotation.*;

/**
 * 限流注解
 * 基于 Redis 滑动窗口实现简化版限流
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /**
     * 限流Key前缀
     */
    String prefix() default "api";

    /**
     * 时间窗口内最大请求数
     */
    int maxRequests() default 10;

    /**
     * 时间窗口（秒）
     */
    int windowSeconds() default 1;

    /**
     * 限流提示信息
     */
    String message() default "请求过于频繁，请稍后再试";
}
