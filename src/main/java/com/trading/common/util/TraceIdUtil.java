package com.trading.common.util;

import java.util.UUID;

/**
 * 链路追踪ID工具类
 * 每个请求生成唯一 traceId，贯穿整个请求链路，便于日志排查
 */
public final class TraceIdUtil {

    private static final ThreadLocal<String> TRACE_ID = new ThreadLocal<>();

    private TraceIdUtil() {
    }

    /**
     * 生成并设置 traceId
     */
    public static String generate() {
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        TRACE_ID.set(traceId);
        return traceId;
    }

    /**
     * 获取当前线程的 traceId
     */
    public static String get() {
        return TRACE_ID.get();
    }

    /**
     * 设置 traceId（用于异步线程传递）
     */
    public static void set(String traceId) {
        TRACE_ID.set(traceId);
    }

    /**
     * 清除 traceId，防止内存泄漏
     */
    public static void clear() {
        TRACE_ID.remove();
    }
}
