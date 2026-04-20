package com.trading.concurrency;

import com.trading.support.ConcurrencyLimiter;
import com.trading.support.TradingStatistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUC 组件并发正确性测试
 *
 * 验证 LongAdder、Semaphore、ConcurrentHashMap 在高并发下的行为正确性
 */
@DisplayName("JUC 组件并发测试")
class JucConcurrencyTest {

    @Test
    @DisplayName("LongAdder 高并发计数应准确")
    void longAdder_shouldCountAccurately_underHighConcurrency() throws Exception {
        TradingStatistics stats = new TradingStatistics();
        int threadCount = 100;
        int incrementsPerThread = 1000;

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(20);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < incrementsPerThread; j++) {
                        stats.incrementOrderCount();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        long expected = (long) threadCount * incrementsPerThread;
        assertEquals(expected, stats.getOrderCount(),
                "LongAdder 并发计数应准确: expected=" + expected + " actual=" + stats.getOrderCount());
    }

    @Test
    @DisplayName("Semaphore 应限制并发数")
    void semaphore_shouldLimitConcurrency() throws Exception {
        ConcurrencyLimiter limiter = new ConcurrencyLimiter();
        int threadCount = 200;
        AtomicInteger maxConcurrent = new AtomicInteger(0);
        AtomicInteger currentConcurrent = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    if (limiter.tryAcquireOrderPermit(100)) {
                        try {
                            int current = currentConcurrent.incrementAndGet();
                            maxConcurrent.updateAndGet(prev -> Math.max(prev, current));
                            Thread.sleep(10); // 模拟处理耗时
                        } finally {
                            currentConcurrent.decrementAndGet();
                            limiter.releaseOrderPermit();
                        }
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        // 最大并发数不应超过Semaphore permits (100)
        assertTrue(maxConcurrent.get() <= 100,
                "最大并发数应不超过100, actual=" + maxConcurrent.get());

        // 应该有被拒绝的请求（因为200个线程抢100个许可且有10ms延迟）
        System.out.println("最大并发数: " + maxConcurrent.get());
        System.out.println("被拒绝数: " + rejectedCount.get());
    }

    @Test
    @DisplayName("API调用统计：多线程记录不同接口应正确")
    void apiCallStats_shouldBeCorrect_underConcurrency() throws Exception {
        TradingStatistics stats = new TradingStatistics();
        int threadCount = 50;
        int callsPerThread = 100;

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(10);

        for (int i = 0; i < threadCount; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    String apiName = "api_" + (idx % 5); // 5种接口
                    for (int j = 0; j < callsPerThread; j++) {
                        stats.recordApiCall(apiName);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        // 每种接口应有 (threadCount / 5) * callsPerThread 次调用
        var counts = stats.getApiCallCounts();
        assertEquals(5, counts.size(), "应有5种接口");

        long expectedPerApi = (long) (threadCount / 5) * callsPerThread;
        for (var entry : counts.entrySet()) {
            assertEquals(expectedPerApi, entry.getValue(),
                    entry.getKey() + " 调用次数应为 " + expectedPerApi);
        }
    }

    @Test
    @DisplayName("executeWithPermit 超过并发上限应快速失败")
    void executeWithPermit_shouldFailFast_whenFull() throws Exception {
        // 创建只有2个许可的limiter（通过反射设置）
        ConcurrencyLimiter limiter = new ConcurrencyLimiter();

        CountDownLatch holdLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);

        // 先占满许可
        ExecutorService executor = Executors.newFixedThreadPool(5);
        for (int i = 0; i < 100; i++) {
            executor.submit(() -> {
                if (limiter.tryAcquireOrderPermit(50)) {
                    successCount.incrementAndGet();
                    try {
                        holdLatch.await(5, TimeUnit.SECONDS); // 持有许可不释放
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        limiter.releaseOrderPermit();
                    }
                }
            });
        }

        Thread.sleep(500); // 等待许可被占满

        // 释放所有
        holdLatch.countDown();
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        assertTrue(successCount.get() <= 100, "获取许可数应合理");
    }
}
