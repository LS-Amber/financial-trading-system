package com.trading.common.util;

/**
 * Redis Key 常量定义
 *
 * Key 设计规范：
 * - 使用冒号分层：模块:业务:具体标识
 * - 保持简短但可读
 * - 统一管理避免 Key 冲突
 *
 * TTL 设计思路：
 * - 行情数据：5秒（高频更新，短 TTL）
 * - 品种列表：5分钟（变更不频繁）
 * - 热门品种：1分钟（需要较新数据）
 * - 幂等Key：30分钟（防止重复提交的窗口期）
 * - 限流Key：1秒（滑动窗口限流）
 */
public final class RedisKeyConstants {

    private RedisKeyConstants() {
    }

    /** ==================== 行情缓存 ==================== */
    /** 行情价格缓存 trading:quote:{symbolId} */
    public static final String QUOTE_PREFIX = "trading:quote:";
    /** 行情缓存过期时间（秒） */
    public static final long QUOTE_TTL_SECONDS = 5;

    /** ==================== 交易品种缓存 ==================== */
    /** 全部启用品种列表 trading:symbols:active */
    public static final String SYMBOLS_ACTIVE = "trading:symbols:active";
    /** 品种详情 trading:symbol:{symbolId} */
    public static final String SYMBOL_PREFIX = "trading:symbol:";
    /** 品种缓存过期时间（秒） */
    public static final long SYMBOL_TTL_SECONDS = 300;

    /** ==================== 热门品种 ==================== */
    /** 热门品种排行 trading:hot:symbols */
    public static final String HOT_SYMBOLS = "trading:hot:symbols";
    /** 热门品种缓存过期时间（秒） */
    public static final long HOT_SYMBOLS_TTL_SECONDS = 60;

    /** ==================== 幂等控制 ==================== */
    /** 幂等Key前缀 trading:idempotent:{业务类型}:{唯一标识} */
    public static final String IDEMPOTENT_PREFIX = "trading:idempotent:";
    /** 幂等Key过期时间（秒） */
    public static final long IDEMPOTENT_TTL_SECONDS = 1800;

    /** ==================== 限流控制 ==================== */
    /** 下单限流 trading:ratelimit:order:{userId} */
    public static final String RATE_LIMIT_ORDER_PREFIX = "trading:ratelimit:order:";
    /** 查询限流 trading:ratelimit:query:{userId} */
    public static final String RATE_LIMIT_QUERY_PREFIX = "trading:ratelimit:query:";

    /** ==================== 用户会话 ==================== */
    /** 用户Token缓存 trading:user:token:{userId} */
    public static final String USER_TOKEN_PREFIX = "trading:user:token:";
    /** 用户Token过期时间（秒） */
    public static final long USER_TOKEN_TTL_SECONDS = 7200;

    /** ==================== 配置缓存 ==================== */
    /** 风控规则缓存 trading:config:risk */
    public static final String RISK_CONFIG = "trading:config:risk";
    /** 配置缓存过期时间（秒） */
    public static final long CONFIG_TTL_SECONDS = 600;

    /**
     * 构建行情缓存Key
     */
    public static String quoteKey(Long symbolId) {
        return QUOTE_PREFIX + symbolId;
    }

    /**
     * 构建品种详情Key
     */
    public static String symbolKey(Long symbolId) {
        return SYMBOL_PREFIX + symbolId;
    }

    /**
     * 构建幂等Key
     */
    public static String idempotentKey(String bizType, String uniqueId) {
        return IDEMPOTENT_PREFIX + bizType + ":" + uniqueId;
    }

    /**
     * 构建下单限流Key
     */
    public static String orderRateLimitKey(Long userId) {
        return RATE_LIMIT_ORDER_PREFIX + userId;
    }
}
