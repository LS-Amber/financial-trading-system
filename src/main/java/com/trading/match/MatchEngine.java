package com.trading.match;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 撮合引擎
 *
 * 核心设计：
 * 1. 内存订单簿：使用 ConcurrentHashMap<symbolId, OrderBook> 管理每个品种的买卖盘
 * 2. 买单按价格降序、时间升序排列（PriorityQueue）
 * 3. 卖单按价格升序、时间升序排列（PriorityQueue）
 * 4. 成交价 = 先到达订单的价格（Maker Price）
 * 5. 每次新订单到达时触发一次撮合循环
 *
 * 线程安全设计：
 * - OrderBook 内部方法使用 synchronized 保护
 * - 外部通过单线程的 matchExecutor 保证串行撮合
 *
 * 面试要点：
 * Q: 为什么用内存订单簿而不直接写数据库？
 * A: 撮合引擎对延迟敏感，内存操作纳秒级，数据库毫秒级，差距三个数量级。
 *    成交结果异步落库，兼顾速度和持久化。
 */
@Slf4j
@Component
public class MatchEngine {

    /** 每个品种一个独立的订单簿 */
    private final ConcurrentHashMap<Long, OrderBook> orderBooks = new ConcurrentHashMap<>();

    /**
     * 提交订单到撮合引擎，返回成交结果列表
     */
    public List<MatchResult> submitOrder(OrderEntry order) {
        OrderBook book = orderBooks.computeIfAbsent(order.getSymbolId(), id -> new OrderBook());
        return book.match(order);
    }

    /**
     * 取消订单（从订单簿中移除）
     */
    public boolean cancelOrder(Long symbolId, String orderNo) {
        OrderBook book = orderBooks.get(symbolId);
        if (book == null) {
            return false;
        }
        return book.remove(orderNo);
    }

    /**
     * 获取当前买卖盘深度（用于调试/展示）
     */
    public OrderBookSnapshot getSnapshot(Long symbolId) {
        OrderBook book = orderBooks.get(symbolId);
        if (book == null) {
            return new OrderBookSnapshot(List.of(), List.of());
        }
        return book.snapshot();
    }

    // ==================== 内部订单簿 ====================

    private static class OrderBook {

        /** 买单：价格降序，同价格时间升序 */
        private final PriorityQueue<OrderEntry> buyOrders = new PriorityQueue<>((a, b) -> {
            int cmp = b.getPrice().compareTo(a.getPrice()); // 价格降序
            return cmp != 0 ? cmp : a.getCreateTime().compareTo(b.getCreateTime()); // 时间升序
        });

        /** 卖单：价格升序，同价格时间升序 */
        private final PriorityQueue<OrderEntry> sellOrders = new PriorityQueue<>((a, b) -> {
            int cmp = a.getPrice().compareTo(b.getPrice()); // 价格升序
            return cmp != 0 ? cmp : a.getCreateTime().compareTo(b.getCreateTime()); // 时间升序
        });

        /**
         * 撮合逻辑（synchronized 保证线程安全）
         */
        synchronized List<MatchResult> match(OrderEntry taker) {
            List<MatchResult> results = new ArrayList<>();

            PriorityQueue<OrderEntry> oppositeQueue = taker.isBuy() ? sellOrders : buyOrders;
            BigDecimal remainQty = taker.getRemainingQuantity();

            while (remainQty.compareTo(BigDecimal.ZERO) > 0 && !oppositeQueue.isEmpty()) {
                OrderEntry maker = oppositeQueue.peek();

                // 价格匹配判断
                if (!canMatch(taker, maker)) {
                    break;
                }

                // 计算成交数量 = min(taker剩余, maker剩余)
                BigDecimal makerRemain = maker.getRemainingQuantity();
                BigDecimal matchQty = remainQty.min(makerRemain);

                // 成交价 = Maker 价格（先到达的订单价格）
                BigDecimal matchPrice = maker.getPrice();
                BigDecimal matchAmount = matchPrice.multiply(matchQty);

                // 构建成交结果
                MatchResult result = new MatchResult();
                result.setSymbolId(taker.getSymbolId());
                result.setBuyOrderNo(taker.isBuy() ? taker.getOrderNo() : maker.getOrderNo());
                result.setBuyUserId(taker.isBuy() ? taker.getUserId() : maker.getUserId());
                result.setSellOrderNo(taker.isBuy() ? maker.getOrderNo() : taker.getOrderNo());
                result.setSellUserId(taker.isBuy() ? maker.getUserId() : taker.getUserId());
                result.setPrice(matchPrice);
                result.setQuantity(matchQty);
                result.setAmount(matchAmount);
                result.setMatchTime(LocalDateTime.now());
                results.add(result);

                // 更新剩余数量
                remainQty = remainQty.subtract(matchQty);
                taker.setFilledQuantity(taker.getFilledQuantity().add(matchQty));

                maker.setFilledQuantity(maker.getFilledQuantity().add(matchQty));
                if (maker.getRemainingQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                    oppositeQueue.poll(); // Maker 完全成交，移除
                }

                log.info("撮合成交 | buy={} | sell={} | price={} | qty={} | amount={}",
                        result.getBuyOrderNo(), result.getSellOrderNo(),
                        matchPrice, matchQty, matchAmount);
            }

            // Taker 未完全成交，挂单等待
            if (remainQty.compareTo(BigDecimal.ZERO) > 0) {
                PriorityQueue<OrderEntry> sameQueue = taker.isBuy() ? buyOrders : sellOrders;
                sameQueue.offer(taker);
                log.info("订单挂盘等待 | orderNo={} | remainQty={}", taker.getOrderNo(), remainQty);
            }

            return results;
        }

        /**
         * 判断是否可以撮合
         */
        private boolean canMatch(OrderEntry taker, OrderEntry maker) {
            if (taker.isBuy()) {
                // 买单价格 >= 卖单价格 时可撮合
                return taker.getPrice().compareTo(maker.getPrice()) >= 0;
            } else {
                // 卖单价格 <= 买单价格 时可撮合
                return taker.getPrice().compareTo(maker.getPrice()) <= 0;
            }
        }

        /**
         * 移除指定订单
         */
        synchronized boolean remove(String orderNo) {
            boolean removed = buyOrders.removeIf(o -> o.getOrderNo().equals(orderNo));
            if (!removed) {
                removed = sellOrders.removeIf(o -> o.getOrderNo().equals(orderNo));
            }
            return removed;
        }

        /**
         * 获取快照
         */
        synchronized OrderBookSnapshot snapshot() {
            List<OrderEntry> buys = new ArrayList<>(buyOrders);
            List<OrderEntry> sells = new ArrayList<>(sellOrders);
            buys.sort((a, b) -> b.getPrice().compareTo(a.getPrice()));
            sells.sort(Comparator.comparing(OrderEntry::getPrice));
            return new OrderBookSnapshot(buys, sells);
        }
    }

    // ==================== 数据结构 ====================

    /**
     * 订单簿条目
     */
    @Data
    public static class OrderEntry {
        private String orderNo;
        private Long userId;
        private Long symbolId;
        private boolean buy; // true=买, false=卖
        private BigDecimal price;
        private BigDecimal quantity;
        private BigDecimal filledQuantity = BigDecimal.ZERO;
        private LocalDateTime createTime;

        public BigDecimal getRemainingQuantity() {
            return quantity.subtract(filledQuantity);
        }
    }

    /**
     * 成交结果
     */
    @Data
    public static class MatchResult {
        private Long symbolId;
        private String buyOrderNo;
        private Long buyUserId;
        private String sellOrderNo;
        private Long sellUserId;
        private BigDecimal price;
        private BigDecimal quantity;
        private BigDecimal amount;
        private LocalDateTime matchTime;
    }

    /**
     * 订单簿快照
     */
    @Data
    @AllArgsConstructor
    public static class OrderBookSnapshot {
        private List<OrderEntry> buyOrders;
        private List<OrderEntry> sellOrders;
    }
}
