package com.trading.support;

import java.lang.annotation.*;

/**
 * 幂等注解
 * 标注在 Controller 方法上，防止重复提交
 *
 * 实现原理：基于 Redis SETNX，在指定时间窗口内相同幂等Key只允许一次请求通过
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /**
     * 幂等Key的前缀
     */
    String prefix() default "default";

    /**
     * 幂等Key的SpEL表达式（从参数中提取）
     * 例如: "#request.orderNo" 或 "#userId"
     */
    String key() default "";

    /**
     * 幂等窗口时长（秒）
     */
    long expireSeconds() default 30;

    /**
     * 重复请求时的提示信息
     */
    String message() default "请勿重复提交";
}
