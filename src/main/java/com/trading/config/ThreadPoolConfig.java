package com.trading.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.*;

/**
 * 线程池配置
 *
 * 设计思路：
 * 1. 撮合线程池（matchExecutor）：核心线程少但队列大，撮合任务顺序执行
 * 2. 通用异步线程池（asyncExecutor）：处理落库、通知等异步任务
 * 3. 拒绝策略：CallerRunsPolicy - 调用方线程兜底执行，确保任务不丢失
 *
 * 面试要点：
 * - 为什么不用 Executors.newFixedThreadPool？因为其队列是无界的 LinkedBlockingQueue，可能导致 OOM
 * - 核心线程数设置依据：CPU密集型 = CPU核数+1，IO密集型 = CPU核数*2
 * - 撮合线程池设置单线程，避免并发撮合的复杂锁竞争
 */
@Slf4j
@Configuration
public class ThreadPoolConfig implements AsyncConfigurer {

    @Value("${trading.thread-pool.core-size:4}")
    private int coreSize;

    @Value("${trading.thread-pool.max-size:8}")
    private int maxSize;

    @Value("${trading.thread-pool.queue-capacity:1000}")
    private int queueCapacity;

    @Value("${trading.thread-pool.keep-alive-seconds:60}")
    private int keepAliveSeconds;

    /**
     * 撮合引擎专用线程池
     * 单线程顺序处理，保证同一品种订单按序撮合，避免并发一致性问题
     */
    @Bean("matchExecutor")
    public ExecutorService matchExecutor() {
        return new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(5000),
                r -> {
                    Thread t = new Thread(r, "match-engine-thread");
                    t.setDaemon(true);
                    return t;
                },
                (r, executor) -> {
                    log.error("撮合任务被拒绝，队列已满！当前队列大小: {}", ((ThreadPoolExecutor) executor).getQueue().size());
                    // CallerRunsPolicy：调用方线程执行，确保任务不丢失
                    if (!executor.isShutdown()) {
                        r.run();
                    }
                }
        );
    }

    /**
     * 通用异步任务线程池
     * 用于异步落库、缓存更新、日志记录等非关键路径任务
     */
    @Bean("asyncExecutor")
    public ThreadPoolTaskExecutor asyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(coreSize);
        executor.setMaxPoolSize(maxSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAliveSeconds);
        executor.setThreadNamePrefix("trading-async-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Override
    public Executor getAsyncExecutor() {
        return asyncExecutor();
    }
}
