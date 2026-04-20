package com.trading.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 交易系统统计收集器
 *
 * JUC 落地点：
 * 1. LongAdder：高并发下的计数器，比 AtomicLong 性能更优
 *    - AtomicLong 在高竞争下 CAS 自旋开销大
 *    - LongAdder 内部分散热点到多个 Cell，最终求和
 *    - 适合"写多读少"的统计场景
 *
 * 2. ConcurrentHashMap：线程安全的统计容器
 *    - 分段锁设计，并发读写性能好
 *
 * 3. AtomicLong：用于需要精确实时值的场景（如峰值记录）
 *
 * 面试要点：
 * Q: LongAdder 和 AtomicLong 有什么区别？
 * A: AtomicLong 是单一变量 CAS，高并发下自旋严重；
 *    LongAdder 将值分散到 Cell 数组中，最终 sum() 聚合，写性能更好但读有延迟。
 */
@Slf4j
@Component
public class TradingStatistics {

    /** 下单总数（LongAdder 高并发写优化） */
    private final LongAdder orderCount = new LongAdder();

    /** 成交总数 */
    private final LongAdder matchCount = new LongAdder();

    /** 拒绝总数（风控拦截） */
    private final LongAdder rejectCount = new LongAdder();

    /** 接口调用次数（按接口分类） */
    private final ConcurrentHashMap<String, LongAdder> apiCallCount = new ConcurrentHashMap<>();

    /** 峰值 QPS（AtomicLong 用于精确比较和更新） */
    private final AtomicLong peakQps = new AtomicLong(0);

    /** 当前秒内的请求计数 */
    private final LongAdder currentSecondCount = new LongAdder();

    /** 上一秒的时间戳 */
    private volatile long lastSecondTimestamp = System.currentTimeMillis() / 1000;

    // ==================== 计数方法 ====================

    public void incrementOrderCount() {
        orderCount.increment();
        incrementQps();
    }

    public void incrementMatchCount() {
        matchCount.increment();
    }

    public void incrementRejectCount() {
        rejectCount.increment();
    }

    public void recordApiCall(String apiName) {
        apiCallCount.computeIfAbsent(apiName, k -> new LongAdder()).increment();
        incrementQps();
    }

    /**
     * 更新峰值 QPS（使用 CAS 无锁更新）
     */
    private void incrementQps() {
        long currentSecond = System.currentTimeMillis() / 1000;
        if (currentSecond != lastSecondTimestamp) {
            long lastCount = currentSecondCount.sumThenReset();
            // CAS 更新峰值
            peakQps.updateAndGet(prev -> Math.max(prev, lastCount));
            lastSecondTimestamp = currentSecond;
        }
        currentSecondCount.increment();
    }

    // ==================== 查询方法 ====================

    public long getOrderCount() {
        return orderCount.sum();
    }

    public long getMatchCount() {
        return matchCount.sum();
    }

    public long getRejectCount() {
        return rejectCount.sum();
    }

    public long getPeakQps() {
        return peakQps.get();
    }

    public Map<String, Long> getApiCallCounts() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        apiCallCount.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }

    /**
     * 定时打印统计信息（每30秒）
     */
    @Scheduled(fixedRate = 30000, initialDelay = 30000)
    public void printStatistics() {
        log.info("系统统计 | 下单={} | 成交={} | 拒绝={} | 峰值QPS={}",
                orderCount.sum(), matchCount.sum(), rejectCount.sum(), peakQps.get());
    }
}
