package com.trading.concurrency;

import com.trading.match.MatchEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 并发测试
 *
 * 使用 JUC 工具构造并发场景：
 * - CountDownLatch：让所有线程同时开始（模拟瞬时并发）
 * - ThreadPoolExecutor：控制并发线程数
 * - AtomicInteger：线程安全的结果统计
 *
 * 测试目标：
 * 1. 并发下单时撮合引擎不丢单、不重复成交
 * 2. 并发操作下数据一致性
 * 3. 高并发下无异常抛出
 */
@DisplayName("并发测试")
class ConcurrencyTest {

    private MatchEngine matchEngine;

    @BeforeEach
    void setUp() {
        matchEngine = new MatchEngine();
    }

    @Test
    @DisplayName("并发下单撮合：100个买单对100个卖单应全部成交")
    void concurrentMatching_shouldMatchAll() throws Exception {
        int orderCount = 100;
        BigDecimal price = new BigDecimal("100");
        BigDecimal quantity = new BigDecimal("1");

        // 先挂100个卖单
        for (int i = 0; i < orderCount; i++) {
            MatchEngine.OrderEntry sell = createOrder("SELL_" + i, (long) (2000 + i), 1L,
                    false, price, quantity);
            matchEngine.submitOrder(sell);
        }

        // 并发提交100个买单
        CountDownLatch startLatch = new CountDownLatch(1);  // 统一起跑
        CountDownLatch doneLatch = new CountDownLatch(orderCount);
        List<MatchEngine.MatchResult> allResults = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger errorCount = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(20);

        for (int i = 0; i < orderCount; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await(); // 等待所有线程就位
                    MatchEngine.OrderEntry buy = createOrder("BUY_" + idx, (long) (3000 + idx), 1L,
                            true, price, quantity);
                    List<MatchEngine.MatchResult> results = matchEngine.submitOrder(buy);
                    allResults.addAll(results);
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // 所有线程同时开始
        startLatch.countDown();
        // 等待所有线程完成
        assertTrue(doneLatch.await(30, TimeUnit.SECONDS), "并发测试超时");

        executor.shutdown();

        // 验证结果
        assertEquals(0, errorCount.get(), "不应有异常");
        assertEquals(orderCount, allResults.size(), "100个买单应全部成交");

        // 验证订单簿应为空（全部成交完毕）
        MatchEngine.OrderBookSnapshot snapshot = matchEngine.getSnapshot(1L);
        assertEquals(0, snapshot.getBuyOrders().size(), "买单簿应为空");
        assertEquals(0, snapshot.getSellOrders().size(), "卖单簿应为空");
    }

    @Test
    @DisplayName("并发提交同向订单不应死锁")
    void concurrentSameSideOrders_shouldNotDeadlock() throws Exception {
        int threadCount = 50;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger errorCount = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(10);

        for (int i = 0; i < threadCount; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    MatchEngine.OrderEntry buy = createOrder("BUY_" + idx, (long) (1000 + idx), 1L,
                            true, new BigDecimal("100").add(BigDecimal.valueOf(idx)), new BigDecimal("1"));
                    matchEngine.submitOrder(buy);
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        assertTrue(doneLatch.await(10, TimeUnit.SECONDS), "不应死锁导致超时");

        executor.shutdown();
        assertEquals(0, errorCount.get(), "不应有异常");

        // 所有买单应挂在盘口
        MatchEngine.OrderBookSnapshot snapshot = matchEngine.getSnapshot(1L);
        assertEquals(threadCount, snapshot.getBuyOrders().size(), "所有买单应挂盘");
    }

    @Test
    @DisplayName("高频并发撮合：成交总量应一致")
    void highFrequencyMatching_totalQuantityShouldBeConsistent() throws Exception {
        int sellCount = 50;
        int buyCount = 50;
        BigDecimal price = new BigDecimal("200");
        BigDecimal quantity = new BigDecimal("2");

        // 先挂卖单
        for (int i = 0; i < sellCount; i++) {
            matchEngine.submitOrder(createOrder("SELL_" + i, (long) (2000 + i), 1L,
                    false, price, quantity));
        }

        // 并发买入
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(buyCount);
        List<MatchEngine.MatchResult> allResults = Collections.synchronizedList(new ArrayList<>());

        ExecutorService executor = Executors.newFixedThreadPool(20);

        for (int i = 0; i < buyCount; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                            createOrder("BUY_" + idx, (long) (3000 + idx), 1L,
                                    true, price, quantity));
                    allResults.addAll(results);
                } catch (Exception e) {
                    // ignore
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        // 验证成交总数量 = 卖单总数量 = 买单总数量
        BigDecimal totalMatchedQty = allResults.stream()
                .map(MatchEngine.MatchResult::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal expectedTotal = quantity.multiply(BigDecimal.valueOf(sellCount));
        assertEquals(0, expectedTotal.compareTo(totalMatchedQty),
                "成交总量应等于挂单总量: expected=" + expectedTotal + " actual=" + totalMatchedQty);
    }

    @Test
    @DisplayName("并发取消订单不应异常")
    void concurrentCancel_shouldNotThrow() throws Exception {
        // 先挂50个卖单
        for (int i = 0; i < 50; i++) {
            matchEngine.submitOrder(createOrder("SELL_" + i, (long) (1000 + i), 1L,
                    false, new BigDecimal("100"), new BigDecimal("1")));
        }

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(50);
        AtomicInteger cancelledCount = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(10);

        for (int i = 0; i < 50; i++) {
            int idx = i;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    boolean cancelled = matchEngine.cancelOrder(1L, "SELL_" + idx);
                    if (cancelled) cancelledCount.incrementAndGet();
                } catch (Exception e) {
                    // should not happen
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(50, cancelledCount.get(), "所有50个取消应成功");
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
