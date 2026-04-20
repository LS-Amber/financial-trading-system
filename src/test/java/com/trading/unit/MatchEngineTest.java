package com.trading.unit;

import com.trading.match.MatchEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 撮合引擎单元测试
 *
 * 测试重点：
 * - 价格优先、时间优先撮合规则
 * - 完全成交、部分成交场景
 * - 无法撮合时挂盘
 * - 成交价取 Maker 价格
 */
@DisplayName("撮合引擎单元测试")
class MatchEngineTest {

    private MatchEngine matchEngine;

    @BeforeEach
    void setUp() {
        matchEngine = new MatchEngine();
    }

    @Test
    @DisplayName("买卖单价格匹配时应成交")
    void shouldMatch_whenBuyPriceGteSellerPrice() {
        // 先挂一个卖单: 100元卖1个
        MatchEngine.OrderEntry sellOrder = createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1"));
        List<MatchEngine.MatchResult> sellResults = matchEngine.submitOrder(sellOrder);
        assertTrue(sellResults.isEmpty(), "卖单先挂盘，不应有成交");

        // 再来一个买单: 100元买1个
        MatchEngine.OrderEntry buyOrder = createOrder("BUY001", 1002L, 1L, true,
                new BigDecimal("100"), new BigDecimal("1"));
        List<MatchEngine.MatchResult> buyResults = matchEngine.submitOrder(buyOrder);

        assertEquals(1, buyResults.size(), "应产生1笔成交");
        MatchEngine.MatchResult result = buyResults.get(0);
        assertEquals(new BigDecimal("100"), result.getPrice(), "成交价应为Maker价格（卖单价格）");
        assertEquals(new BigDecimal("1"), result.getQuantity(), "成交数量应为1");
        assertEquals("BUY001", result.getBuyOrderNo());
        assertEquals("SELL001", result.getSellOrderNo());
    }

    @Test
    @DisplayName("买单价格低于卖单价格时不应成交")
    void shouldNotMatch_whenBuyPriceLtSellPrice() {
        // 卖单: 110元
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("110"), new BigDecimal("1")));

        // 买单: 100元 < 110元，无法成交
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1002L, 1L, true,
                        new BigDecimal("100"), new BigDecimal("1")));

        assertTrue(results.isEmpty(), "价格不匹配，不应有成交");
    }

    @Test
    @DisplayName("部分成交场景")
    void shouldPartialFill_whenQuantityMismatch() {
        // 卖单: 100元卖3个
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("3")));

        // 买单: 100元买2个 (数量小于卖单)
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1002L, 1L, true,
                        new BigDecimal("100"), new BigDecimal("2")));

        assertEquals(1, results.size());
        assertEquals(new BigDecimal("2"), results.get(0).getQuantity(), "成交数量应为2");

        // 卖单应还剩1个挂在盘口
        MatchEngine.OrderBookSnapshot snapshot = matchEngine.getSnapshot(1L);
        assertEquals(1, snapshot.getSellOrders().size());
        assertEquals(new BigDecimal("1"), snapshot.getSellOrders().get(0).getRemainingQuantity());
    }

    @Test
    @DisplayName("价格优先规则：最优价格先成交")
    void shouldMatchBestPrice_pricePriority() {
        // 挂两个卖单: 100元和95元
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1")));
        matchEngine.submitOrder(createOrder("SELL002", 1002L, 1L, false,
                new BigDecimal("95"), new BigDecimal("1")));

        // 买单: 100元买1个，应和95元的卖单成交（价格更优）
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1003L, 1L, true,
                        new BigDecimal("100"), new BigDecimal("1")));

        assertEquals(1, results.size());
        assertEquals(new BigDecimal("95"), results.get(0).getPrice(), "应与最优卖价95成交");
        assertEquals("SELL002", results.get(0).getSellOrderNo());
    }

    @Test
    @DisplayName("时间优先规则：同价格先到先成交")
    void shouldMatchFirstOrder_timePriority() {
        // 两个同价卖单，SELL001先挂
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1"),
                LocalDateTime.of(2024, 1, 1, 10, 0, 0)));
        matchEngine.submitOrder(createOrder("SELL002", 1002L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1"),
                LocalDateTime.of(2024, 1, 1, 10, 0, 1)));

        // 买1个，应与先挂盘的SELL001成交
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1003L, 1L, true,
                        new BigDecimal("100"), new BigDecimal("1")));

        assertEquals(1, results.size());
        assertEquals("SELL001", results.get(0).getSellOrderNo(), "应与先到达的订单成交");
    }

    @Test
    @DisplayName("多笔连续成交")
    void shouldMatchMultiple_whenLargeOrder() {
        // 挂3个小卖单
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1")));
        matchEngine.submitOrder(createOrder("SELL002", 1002L, 1L, false,
                new BigDecimal("101"), new BigDecimal("1")));
        matchEngine.submitOrder(createOrder("SELL003", 1003L, 1L, false,
                new BigDecimal("102"), new BigDecimal("1")));

        // 一个大买单：102元买3个，应连续吃掉3个卖单
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1004L, 1L, true,
                        new BigDecimal("102"), new BigDecimal("3")));

        assertEquals(3, results.size(), "应产生3笔成交");
        assertEquals(new BigDecimal("100"), results.get(0).getPrice(), "第1笔成交价100");
        assertEquals(new BigDecimal("101"), results.get(1).getPrice(), "第2笔成交价101");
        assertEquals(new BigDecimal("102"), results.get(2).getPrice(), "第3笔成交价102");
    }

    @Test
    @DisplayName("取消订单后不应成交")
    void shouldNotMatch_afterCancel() {
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("100"), new BigDecimal("1")));

        // 取消卖单
        boolean cancelled = matchEngine.cancelOrder(1L, "SELL001");
        assertTrue(cancelled);

        // 买单来了，应无法成交
        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1002L, 1L, true,
                        new BigDecimal("100"), new BigDecimal("1")));
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("成交金额计算正确")
    void shouldCalculateAmount_correctly() {
        matchEngine.submitOrder(createOrder("SELL001", 1001L, 1L, false,
                new BigDecimal("50.5"), new BigDecimal("2.5")));

        List<MatchEngine.MatchResult> results = matchEngine.submitOrder(
                createOrder("BUY001", 1002L, 1L, true,
                        new BigDecimal("50.5"), new BigDecimal("2.5")));

        assertEquals(1, results.size());
        BigDecimal expectedAmount = new BigDecimal("50.5").multiply(new BigDecimal("2.5"));
        assertEquals(expectedAmount, results.get(0).getAmount(), "成交金额 = 价格 × 数量");
    }

    // ==================== 工具方法 ====================

    private MatchEngine.OrderEntry createOrder(String orderNo, Long userId, Long symbolId,
                                                boolean buy, BigDecimal price, BigDecimal quantity) {
        return createOrder(orderNo, userId, symbolId, buy, price, quantity, LocalDateTime.now());
    }

    private MatchEngine.OrderEntry createOrder(String orderNo, Long userId, Long symbolId,
                                                boolean buy, BigDecimal price, BigDecimal quantity,
                                                LocalDateTime createTime) {
        MatchEngine.OrderEntry entry = new MatchEngine.OrderEntry();
        entry.setOrderNo(orderNo);
        entry.setUserId(userId);
        entry.setSymbolId(symbolId);
        entry.setBuy(buy);
        entry.setPrice(price);
        entry.setQuantity(quantity);
        entry.setFilledQuantity(BigDecimal.ZERO);
        entry.setCreateTime(createTime);
        return entry;
    }
}
