package com.trading.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trading.common.util.RedisKeyConstants;
import com.trading.entity.TradeSymbol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 交易品种缓存管理器
 *
 * 缓存策略：Cache-Aside（旁路缓存）
 * - 读：先读缓存 -> 缓存未命中读数据库 -> 写入缓存
 * - 写：先更新数据库 -> 再删除缓存（而非更新缓存，避免并发导致脏数据）
 *
 * 缓存穿透防护：
 * - 空结果缓存30秒，防止恶意查询不存在的品种导致穿透到数据库
 *
 * 缓存雪崩防护：
 * - TTL 加随机偏移量，避免大量Key同时过期
 */
@Slf4j
@Component
public class SymbolCacheManager {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public SymbolCacheManager(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取启用的品种列表缓存
     */
    public List<TradeSymbol> getActiveSymbols() {
        try {
            String json = redisTemplate.opsForValue().get(RedisKeyConstants.SYMBOLS_ACTIVE);
            if (json == null || json.isEmpty()) {
                return null;
            }
            if ("[]".equals(json)) {
                // 空结果缓存命中
                return List.of();
            }
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("品种列表缓存读取失败，降级查库", e);
            return null;
        }
    }

    /**
     * 写入品种列表缓存
     */
    public void putActiveSymbols(List<TradeSymbol> symbols) {
        try {
            String json = objectMapper.writeValueAsString(symbols);
            // TTL 加随机偏移（防雪崩）
            long ttl = RedisKeyConstants.SYMBOL_TTL_SECONDS + (long) (Math.random() * 60);
            redisTemplate.opsForValue().set(RedisKeyConstants.SYMBOLS_ACTIVE, json, ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("品种列表缓存写入失败", e);
        }
    }

    /**
     * 获取单个品种缓存
     */
    public TradeSymbol getSymbol(Long symbolId) {
        try {
            String json = redisTemplate.opsForValue().get(RedisKeyConstants.symbolKey(symbolId));
            if (json == null || json.isEmpty()) {
                return null;
            }
            if ("null".equals(json)) {
                // 穿透防护：空结果也缓存了
                return null;
            }
            return objectMapper.readValue(json, TradeSymbol.class);
        } catch (Exception e) {
            log.warn("品种缓存读取失败 | symbolId={}", symbolId, e);
            return null;
        }
    }

    /**
     * 写入单个品种缓存
     */
    public void putSymbol(TradeSymbol symbol) {
        try {
            String json = objectMapper.writeValueAsString(symbol);
            long ttl = RedisKeyConstants.SYMBOL_TTL_SECONDS + (long) (Math.random() * 60);
            redisTemplate.opsForValue().set(RedisKeyConstants.symbolKey(symbol.getId()), json, ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("品种缓存写入失败 | symbolId={}", symbol.getId(), e);
        }
    }

    /**
     * 清除品种列表缓存
     */
    public void evictActiveSymbols() {
        redisTemplate.delete(RedisKeyConstants.SYMBOLS_ACTIVE);
    }

    /**
     * 清除单个品种缓存
     */
    public void evictSymbol(Long symbolId) {
        redisTemplate.delete(RedisKeyConstants.symbolKey(symbolId));
    }
}
