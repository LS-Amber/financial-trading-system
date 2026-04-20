package com.trading.performance;

import com.trading.match.MatchEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

/**
 * 性能测试
 *
 * 测试目标：
 * 1. 撮合引擎吞吐量（纯内存，不含IO）
 * 2. 并发下单吞吐量
 *
 * 压测工具说明：
 * - 本文件为 JUnit 编写的简化版性能基准测试
 * - 生产级压测推荐使用 JMeter 或 Gatling：
 *   - JMeter: 可导入 Postman 集合创建压测计划
 *   - Gatling: 使用 Scala DSL 编写，报告更专业
 *
 * 压测场景建议：
 * 1. 下单接口: POST /api/orders
 *    - 并发线程: 50
 *    - 持续时间: 60s
 *    - 预期 TPS > 200
 *
 * 2. 行情查询: GET /api/market/quotes/{symbolId}
 *    - 并发线程: 100
 *    - 持续时间: 60s
 *    - 预期 TPS > 1000（有缓存）
 *
 * 瓶颈分析：
 * - 撮合引擎：单线程顺序处理，瓶颈在于撮合循环复杂度 O(n)
 * - 下单接口：瓶颈在数据库事务（冻结余额）和 Redis 幂等校验
 * - 行情查询：有双层缓存，瓶颈极少出现
 *
 * 优化方向：
 * - 撮合引擎：可按品种分片，多线程并行撮合不同品种
 * - 数据库：连接池调优、SQL 索引优化、读写分离
 * - Redis：集群模式、Pipeline 批量操作
 */
@DisplayName("性能基准测试")
class PerformanceTest {

    @Test
    @DisplayName("撮合引擎吞吐量基准：10000 次撮合")
    void matchEngine_throughputBenchmark() throws Exception {
        MatchEngine engine = new MatchEngine();
        int totalOrders = 10000;

        // 预挂卖单
        for (int i = 0; i < totalOrders; i++) {
            engine.submitOrder(createOrder("SELL_" + i, (long) (2000 + i), 1L,
                    false, new BigDecimal("100"), new BigDecimal("1")));
        }

        // 计时：提交买单触发撮合
        long startTime = System.nanoTime();

        for (int i = 0; i < totalOrders; i++) {
            engine.submitOrder(createOrder("BUY_" + i, (long) (3000 + i), 1L,
                    true, new BigDecimal("100"), new BigDecimal("1")));
        }

        long elapsed = System.nanoTime() - startTime;
        double elapsedMs = elapsed / 1_000_000.0;
        double tps = totalOrders / (elapsedMs / 1000.0);

        System.out.println("==================== 撮合引擎性能基准 ====================");
        System.out.printf("总订单数: %d%n", totalOrders);
        System.out.printf("耗时: %.2f ms%n", elapsedMs);
        System.out.printf("吞吐量: %.0f TPS%n", tps);
        System.out.printf("平均延迟: %.4f ms/order%n", elapsedMs / totalOrders);
        System.out.println("=========================================================");
    }

    @Test
    @DisplayName("并发撮合吞吐量：20线程 x 500订单")
    void matchEngine_concurrentThroughput() throws Exception {
        MatchEngine engine = new MatchEngine();
        int threadCount = 20;
        int ordersPerThread = 500;
        int totalOrders = threadCount * ordersPerThread;

        // 预挂卖单
        for (int i = 0; i < totalOrders; i++) {
            engine.submitOrder(createOrder("SELL_" + i, (long) (2000 + i), 1L,
                    false, new BigDecimal("100"), new BigDecimal("1")));
        }

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        LongAdder matchedCount = new LongAdder();
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        long startTime = System.nanoTime();
        startLatch.countDown(); // 放在计时开始之前

        for (int t = 0; t < threadCount; t++) {
            int threadIdx = t;
            executor.submit(() -> {
                try {
                    for (int i = 0; i < ordersPerThread; i++) {
                        int orderIdx = threadIdx * ordersPerThread + i;
                        var results = engine.submitOrder(createOrder(
                                "BUY_" + orderIdx, (long) (3000 + orderIdx), 1L,
                                true, new BigDecimal("100"), new BigDecimal("1")));
                        matchedCount.add(results.size());
                    }
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        doneLatch.await(60, TimeUnit.SECONDS);
        long elapsed = System.nanoTime() - startTime;
        double elapsedMs = elapsed / 1_000_000.0;
        double tps = totalOrders / (elapsedMs / 1000.0);

        executor.shutdown();

        System.out.println("==================== 并发撮合性能基准 ====================");
        System.out.printf("线程数: %d%n", threadCount);
        System.out.printf("总订单数: %d%n", totalOrders);
        System.out.printf("成交笔数: %d%n", matchedCount.sum());
        System.out.printf("耗时: %.2f ms%n", elapsedMs);
        System.out.printf("吞吐量: %.0f TPS%n", tps);
        System.out.println("=========================================================");
    }

    // ==================== 工具方法 ====================

    private MatchEngine.OrderEntry createOrder(String orderNo, Long userId, Long symbolId,
                                                boolean buy, BigDecimal price, BigDecimal quantity) {
        MatchEngine.OrderEntry entry = new MatchEngine.OrderEntry();
        entry.setOrderNo(orderNo);
        entry.setUserId(userId);
        entry.setSymbolId(symbolId);
        entry.setBuy(buy);
        entry.setPrice(price);
        entry.setQuantity(quantity);
        entry.setFilledQuantity(BigDecimal.ZERO);
        entry.setCreateTime(LocalDateTime.now());
        return entry;
    }
}
