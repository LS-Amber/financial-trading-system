package com.trading.cache;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Redis 降级助手
 *
 * 稳定性设计：当 Redis 不可用时自动降级，不影响主流程
 *
 * 降级策略：
 * 1. 连续失败 N 次后，标记 Redis 为不可用状态
 * 2. 不可用期间直接跳过缓存操作（降级为直查数据库）
 * 3. 定期探测恢复（每隔一定时间尝试一次 Redis 操作）
 *
 * 面试要点：
 * Q: 如果 Redis 宕机了，你的系统会怎么样？
 * A: 我们设计了 Redis 降级机制：
 *    - 行情查询降级到本地缓存 + 数据库直查
 *    - 幂等校验降级到数据库唯一索引兜底
 *    - 限流降级到本地 Semaphore 控制并发
 *    - 连续失败后自动熔断 Redis 调用，避免超时堆积
 */
@Slf4j
@Component
public class RedisDegradationHelper {

    private final StringRedisTemplate redisTemplate;

    /** 连续失败计数（volatile + AtomicInteger 保证可见性和原子性） */
    private final AtomicInteger failureCount = new AtomicInteger(0);

    /** 降级阈值：连续失败 3 次触发降级 */
    private static final int DEGRADATION_THRESHOLD = 3;

    /** 降级恢复探测间隔（毫秒） */
    private static final long PROBE_INTERVAL_MS = 30_000;

    /** 上次探测时间 */
    private volatile long lastProbeTime = 0;

    /** 是否处于降级状态 */
    private volatile boolean degraded = false;

    public RedisDegradationHelper(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 安全执行 Redis 操作，失败时返回降级值
     *
     * @param operation Redis 操作
     * @param fallback  降级默认值
     * @param <T>       返回类型
     */
    public <T> T safeExecute(Supplier<T> operation, T fallback) {
        if (isDegraded()) {
            return fallback;
        }

        try {
            T result = operation.get();
            onSuccess();
            return result;
        } catch (Exception e) {
            onFailure(e);
            return fallback;
        }
    }

    /**
     * 安全执行无返回值的 Redis 操作
     */
    public void safeExecute(Runnable operation) {
        if (isDegraded()) {
            return;
        }

        try {
            operation.run();
            onSuccess();
        } catch (Exception e) {
            onFailure(e);
        }
    }

    /**
     * 判断是否处于降级状态
     */
    private boolean isDegraded() {
        if (!degraded) {
            return false;
        }

        // 定期探测恢复
        long now = System.currentTimeMillis();
        if (now - lastProbeTime > PROBE_INTERVAL_MS) {
            lastProbeTime = now;
            try {
                redisTemplate.opsForValue().get("trading:health:check");
                // 探测成功，恢复
                degraded = false;
                failureCount.set(0);
                log.info("Redis 连接恢复，退出降级模式");
                return false;
            } catch (Exception e) {
                log.warn("Redis 探测仍然失败，继续降级");
                return true;
            }
        }

        return true;
    }

    private void onSuccess() {
        if (failureCount.get() > 0) {
            failureCount.set(0);
        }
    }

    private void onFailure(Exception e) {
        int count = failureCount.incrementAndGet();
        log.warn("Redis 操作失败 ({}/{}) | error={}", count, DEGRADATION_THRESHOLD, e.getMessage());

        if (count >= DEGRADATION_THRESHOLD && !degraded) {
            degraded = true;
            lastProbeTime = System.currentTimeMillis();
            log.error("Redis 连续失败 {} 次，进入降级模式！", count);
        }
    }

    /**
     * 是否处于降级状态（供监控使用）
     */
    public boolean isInDegradedMode() {
        return degraded;
    }
}
