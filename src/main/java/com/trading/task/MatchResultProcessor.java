package com.trading.task;

import com.trading.common.enums.OrderSide;
import com.trading.common.enums.OrderStatus;
import com.trading.common.util.SnowflakeIdGenerator;
import com.trading.entity.TradeMatch;
import com.trading.entity.TradeOrder;
import com.trading.mapper.TradeMatchMapper;
import com.trading.mapper.TradeOrderMapper;
import com.trading.match.MatchEngine;
import com.trading.service.AccountService;
import com.trading.service.PositionService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 撮合结果异步处理器
 *
 * JUC 核心落地点：
 * 1. BlockingQueue：撮合任务队列，解耦下单与撮合
 * 2. 单线程 ExecutorService：保证同品种撮合顺序
 * 3. CompletableFuture：异步落库，不阻塞撮合主线程
 * 4. AtomicInteger：统计成交笔数
 * 5. CountDownLatch：优雅关闭等待
 *
 * 设计思路：
 * - 下单线程把订单放入 BlockingQueue
 * - 撮合线程从队列取出订单，调用 MatchEngine 执行撮合
 * - 成交结果通过 CompletableFuture 异步写入数据库
 * - 分离关注点：撮合速度不受数据库IO影响
 */
@Slf4j
@Component
public class MatchResultProcessor {

    private final MatchEngine matchEngine;
    private final TradeOrderMapper orderMapper;
    private final TradeMatchMapper matchMapper;
    private final AccountService accountService;
    private final PositionService positionService;
    private final SnowflakeIdGenerator idGenerator;
    private final ExecutorService matchExecutor;
    private final Executor asyncExecutor;

    /** 撮合任务队列（JUC: BlockingQueue） */
    private final BlockingQueue<MatchTask> matchQueue = new LinkedBlockingQueue<>(5000);

    /** 成交计数器（JUC: AtomicInteger） */
    private final AtomicInteger matchCount = new AtomicInteger(0);

    /** 运行标志 */
    private volatile boolean running = true;

    /** 关闭等待锁（JUC: CountDownLatch） */
    private final CountDownLatch shutdownLatch = new CountDownLatch(1);

    public MatchResultProcessor(MatchEngine matchEngine,
                                TradeOrderMapper orderMapper,
                                TradeMatchMapper matchMapper,
                                AccountService accountService,
                                PositionService positionService,
                                SnowflakeIdGenerator idGenerator,
                                @Qualifier("matchExecutor") ExecutorService matchExecutor,
                                @Qualifier("asyncExecutor") Executor asyncExecutor) {
        this.matchEngine = matchEngine;
        this.orderMapper = orderMapper;
        this.matchMapper = matchMapper;
        this.accountService = accountService;
        this.positionService = positionService;
        this.idGenerator = idGenerator;
        this.matchExecutor = matchExecutor;
        this.asyncExecutor = asyncExecutor;
    }

    /**
     * 启动撮合消费线程
     */
    @PostConstruct
    public void start() {
        matchExecutor.submit(() -> {
            log.info("撮合处理线程启动");
            while (running) {
                try {
                    MatchTask task = matchQueue.poll(1, TimeUnit.SECONDS);
                    if (task != null) {
                        processMatch(task);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("撮合处理异常", e);
                }
            }
            shutdownLatch.countDown();
            log.info("撮合处理线程停止");
        });
    }

    /**
     * 提交撮合任务到队列
     */
    public void submitMatchTask(MatchEngine.OrderEntry entry, String symbolCode) {
        MatchTask task = new MatchTask(entry, symbolCode);
        boolean offered = matchQueue.offer(task);
        if (!offered) {
            log.error("撮合队列已满，任务被拒绝 | orderNo={}", entry.getOrderNo());
            // 降级：直接在当前线程处理
            processMatch(task);
        }
        log.debug("撮合任务入队 | orderNo={} | queueSize={}", entry.getOrderNo(), matchQueue.size());
    }

    /**
     * 执行撮合并异步处理结果
     */
    private void processMatch(MatchTask task) {
        MatchEngine.OrderEntry entry = task.entry;
        try {
            // 执行撮合
            List<MatchEngine.MatchResult> results = matchEngine.submitOrder(entry);

            if (results.isEmpty()) {
                log.info("无成交，订单挂盘 | orderNo={}", entry.getOrderNo());
                return;
            }

            // 使用 CompletableFuture 异步落库（JUC亮点）
            CompletableFuture.runAsync(() -> {
                try {
                    persistMatchResults(entry, results, task.symbolCode);
                } catch (Exception e) {
                    log.error("成交结果落库失败 | orderNo={}", entry.getOrderNo(), e);
                    // TODO: 补偿机制 - 可以写入失败队列稍后重试
                }
            }, asyncExecutor).exceptionally(ex -> {
                log.error("异步落库异常 | orderNo={}", entry.getOrderNo(), ex);
                return null;
            });

        } catch (Exception e) {
            log.error("撮合执行异常 | orderNo={}", entry.getOrderNo(), e);
            updateOrderStatus(entry.getOrderNo(), OrderStatus.FAILED);
        }
    }

    /**
     * 持久化成交结果（事务性操作）
     */
    private void persistMatchResults(MatchEngine.OrderEntry takerEntry,
                                     List<MatchEngine.MatchResult> results,
                                     String symbolCode) {
        for (MatchEngine.MatchResult result : results) {
            // 1. 保存成交记录
            TradeMatch match = new TradeMatch();
            match.setMatchNo(idGenerator.nextIdStr());
            match.setSymbolId(result.getSymbolId());
            match.setSymbolCode(symbolCode);
            match.setBuyOrderNo(result.getBuyOrderNo());
            match.setBuyUserId(result.getBuyUserId());
            match.setSellOrderNo(result.getSellOrderNo());
            match.setSellUserId(result.getSellUserId());
            match.setPrice(result.getPrice());
            match.setQuantity(result.getQuantity());
            match.setAmount(result.getAmount());
            match.setMatchTime(result.getMatchTime());
            matchMapper.insert(match);

            // 2. 更新买方订单
            updateOrderFilled(result.getBuyOrderNo(), result.getQuantity(), result.getAmount());

            // 3. 更新卖方订单
            updateOrderFilled(result.getSellOrderNo(), result.getQuantity(), result.getAmount());

            // 4. 买方：扣减冻结资金 + 增加持仓
            accountService.deductFrozen(result.getBuyUserId(), result.getAmount(), result.getBuyOrderNo());
            positionService.addPosition(result.getBuyUserId(), result.getSymbolId(),
                    symbolCode, result.getQuantity(), result.getPrice());

            // 5. 卖方：减少持仓 + 增加余额
            positionService.reducePosition(result.getSellUserId(), result.getSymbolId(), result.getQuantity());
            accountService.addBalance(result.getSellUserId(), result.getAmount(), result.getSellOrderNo());

            matchCount.incrementAndGet();
            log.info("成交落库完成 | matchNo={} | price={} | qty={}", match.getMatchNo(), result.getPrice(), result.getQuantity());
        }
    }

    /**
     * 更新订单的成交数量和状态
     */
    private void updateOrderFilled(String orderNo, BigDecimal filledQty, BigDecimal filledAmount) {
        TradeOrder order = orderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (order == null) return;

        order.setFilledQuantity(order.getFilledQuantity().add(filledQty));
        order.setFilledAmount(order.getFilledAmount().add(filledAmount));

        // 判断是否完全成交
        if (order.getFilledQuantity().compareTo(order.getQuantity()) >= 0) {
            order.setStatus(OrderStatus.FILLED.getCode());
            order.setFinishTime(LocalDateTime.now());
        } else {
            order.setStatus(OrderStatus.PARTIAL_FILLED.getCode());
        }

        orderMapper.updateById(order);
    }

    private void updateOrderStatus(String orderNo, OrderStatus status) {
        TradeOrder order = orderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getOrderNo, orderNo));
        if (order != null) {
            order.setStatus(status.getCode());
            order.setFinishTime(LocalDateTime.now());
            orderMapper.updateById(order);
        }
    }

    /**
     * 获取成交笔数
     */
    public int getMatchCount() {
        return matchCount.get();
    }

    /**
     * 获取队列积压数
     */
    public int getQueueSize() {
        return matchQueue.size();
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        try {
            shutdownLatch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("撮合处理器关闭 | 累计成交笔数={}", matchCount.get());
    }

    // ==================== 内部数据结构 ====================
    private record MatchTask(MatchEngine.OrderEntry entry, String symbolCode) {}
}
