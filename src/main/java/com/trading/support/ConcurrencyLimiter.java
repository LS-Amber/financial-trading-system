package com.trading.support;

import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 并发控制器（基于 Semaphore）
 *
 * JUC 落地点：Semaphore（信号量）
 *
 * 使用场景：
 * - 控制同时进入撮合流程的最大请求数，防止瞬时流量打垮系统
 * - 与限流的区别：限流控制"速率"，Semaphore 控制"并发数"
 *
 * 面试要点：
 * Q: Semaphore 和 ReentrantLock 有什么区别？
 * A: ReentrantLock 是互斥锁，同一时刻只允许 1 个线程持有
 *    Semaphore 是计数信号量，允许 N 个线程同时访问
 *    适合"资源池"场景，如数据库连接池、并发任务数控制
 *
 * Q: 为什么 tryAcquire 而不是 acquire？
 * A: acquire 会阻塞等待，在高并发下可能导致线程堆积
 *    tryAcquire 超时即返回 false，快速失败更安全
 */
@Slf4j
@Component
public class ConcurrencyLimiter {

    /** 撮合并发控制：最多允许 100 个订单同时进入处理流程 */
    private final Semaphore orderSemaphore = new Semaphore(100, true); // fair=true 保证公平性

    /** 行情查询并发控制：最多允许 200 个并发查询 */
    private final Semaphore querySemaphore = new Semaphore(200, true);

    /**
     * 获取下单许可（带超时）
     *
     * @return 是否成功获取许可
     */
    public boolean tryAcquireOrderPermit(long timeoutMs) {
        try {
            boolean acquired = orderSemaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS);
            if (!acquired) {
                log.warn("下单并发控制 | 超过并发上限 | available={}", orderSemaphore.availablePermits());
            }
            return acquired;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 释放下单许可
     */
    public void releaseOrderPermit() {
        orderSemaphore.release();
    }

    /**
     * 获取查询许可
     */
    public boolean tryAcquireQueryPermit() {
        return querySemaphore.tryAcquire();
    }

    /**
     * 释放查询许可
     */
    public void releaseQueryPermit() {
        querySemaphore.release();
    }

    /**
     * 带许可控制执行任务
     *
     * @param task 任务
     * @param timeoutMs 超时毫秒
     * @param <T> 返回类型
     */
    public <T> T executeWithOrderPermit(java.util.function.Supplier<T> task, long timeoutMs) {
        if (!tryAcquireOrderPermit(timeoutMs)) {
            throw new BusinessException(ResultCode.MATCH_ENGINE_BUSY, "系统繁忙，请稍后重试");
        }
        try {
            return task.get();
        } finally {
            releaseOrderPermit();
        }
    }

    /**
     * 获取当前可用许可数
     */
    public int getAvailableOrderPermits() {
        return orderSemaphore.availablePermits();
    }

    public int getAvailableQueryPermits() {
        return querySemaphore.availablePermits();
    }
}
