package com.trading.cache;

import com.trading.common.util.RedisKeyConstants;
import com.trading.dto.response.QuoteResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 行情缓存管理器
 *
 * 双层缓存设计：
 * 1. 本地缓存（ConcurrentHashMap）：最快访问速度，TTL 2秒
 * 2. Redis 缓存：跨实例共享，TTL 5秒
 *
 * 并发控制：
 * - 使用 ReadWriteLock 实现读多写少的高效并发访问
 * - 读操作共享锁，写操作排他锁
 * - 面试要点：为什么不用 synchronized？因为读操作之间不需要互斥
 *
 * 缓存击穿防护：
 * - 热点行情使用本地缓存 + Redis 双层兜底
 * - 即使 Redis 不可用，本地缓存也能短时间内提供服务
 */
@Slf4j
@Component
public class MarketCacheManager {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /** 本地行情缓存 */
    private final ConcurrentHashMap<Long, CacheEntry<QuoteResponse>> localCache = new ConcurrentHashMap<>();

    /** 读写锁：控制行情数据的并发读写 */
    private final ReadWriteLock rwLock = new ReentrantReadWriteLock();

    /** 本地缓存 TTL（毫秒） */
    private static final long LOCAL_CACHE_TTL_MS = 2000;

    public MarketCacheManager(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取行情（双层缓存）
     */
    public QuoteResponse getQuote(Long symbolId) {
        // 1. 先查本地缓存（读锁）
        rwLock.readLock().lock();
        try {
            CacheEntry<QuoteResponse> entry = localCache.get(symbolId);
            if (entry != null && !entry.isExpired()) {
                return entry.getValue();
            }
        } finally {
            rwLock.readLock().unlock();
        }

        // 2. 本地缓存未命中，查 Redis
        try {
            String json = redisTemplate.opsForValue().get(RedisKeyConstants.quoteKey(symbolId));
            if (json != null && !json.isEmpty()) {
                QuoteResponse quote = objectMapper.readValue(json, QuoteResponse.class);
                // 回填本地缓存
                putLocalCache(symbolId, quote);
                return quote;
            }
        } catch (Exception e) {
            log.warn("Redis行情缓存读取失败 | symbolId={}", symbolId, e);
        }

        return null;
    }

    /**
     * 更新行情缓存（写锁）
     */
    public void putQuote(Long symbolId, QuoteResponse quote) {
        // 1. 更新本地缓存（写锁）
        putLocalCache(symbolId, quote);

        // 2. 更新 Redis
        try {
            String json = objectMapper.writeValueAsString(quote);
            redisTemplate.opsForValue().set(
                    RedisKeyConstants.quoteKey(symbolId), json,
                    RedisKeyConstants.QUOTE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Redis行情缓存写入失败 | symbolId={}", symbolId, e);
            // Redis 不可用时降级：只使用本地缓存
        }
    }

    private void putLocalCache(Long symbolId, QuoteResponse quote) {
        rwLock.writeLock().lock();
        try {
            localCache.put(symbolId, new CacheEntry<>(quote, LOCAL_CACHE_TTL_MS));
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    /**
     * 缓存条目（带过期时间）
     */
    private static class CacheEntry<T> {
        private final T value;
        private final long expireTime;

        CacheEntry(T value, long ttlMs) {
            this.value = value;
            this.expireTime = System.currentTimeMillis() + ttlMs;
        }

        boolean isExpired() {
            return System.currentTimeMillis() > expireTime;
        }

        T getValue() {
            return value;
        }
    }
}
