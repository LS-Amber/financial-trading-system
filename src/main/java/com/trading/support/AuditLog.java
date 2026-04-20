package com.trading.support;

import java.lang.annotation.*;

/**
 * 操作审计日志注解
 * 标注在 Controller 方法上，自动记录操作日志
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /**
     * 操作模块
     */
    String module();

    /**
     * 操作类型
     */
    String action();

    /**
     * 操作描述
     */
    String description() default "";
}
