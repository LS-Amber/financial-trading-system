package com.trading.unit;

import com.trading.common.util.RedisKeyConstants;
import com.trading.common.util.SnowflakeIdGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 工具类单元测试
 */
@DisplayName("工具类单元测试")
class UtilTest {

    @Test
    @DisplayName("雪花算法应生成唯一ID")
    void snowflake_shouldGenerateUniqueIds() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1);
        Set<Long> ids = new HashSet<>();

        for (int i = 0; i < 10000; i++) {
            long id = generator.nextId();
            assertTrue(ids.add(id), "生成了重复ID: " + id);
        }

        assertEquals(10000, ids.size(), "应生成10000个唯一ID");
    }

    @Test
    @DisplayName("雪花算法ID应递增")
    void snowflake_shouldGenerateIncreasingIds() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1);
        long prev = 0;

        for (int i = 0; i < 100; i++) {
            long id = generator.nextId();
            assertTrue(id > prev, "ID应递增: prev=" + prev + ", current=" + id);
            prev = id;
        }
    }

    @Test
    @DisplayName("雪花算法ID应为正数")
    void snowflake_shouldGeneratePositiveIds() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1);
        for (int i = 0; i < 100; i++) {
            assertTrue(generator.nextId() > 0);
        }
    }

    @Test
    @DisplayName("非法workerId应抛异常")
    void snowflake_shouldThrow_whenInvalidWorkerId() {
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(32, 1));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(-1, 1));
    }

    @Test
    @DisplayName("Redis Key 构建正确")
    void redisKey_shouldBuildCorrectly() {
        assertEquals("trading:quote:4001", RedisKeyConstants.quoteKey(4001L));
        assertEquals("trading:symbol:4001", RedisKeyConstants.symbolKey(4001L));
        assertEquals("trading:idempotent:order:abc123",
                RedisKeyConstants.idempotentKey("order", "abc123"));
        assertEquals("trading:ratelimit:order:1001",
                RedisKeyConstants.orderRateLimitKey(1001L));
    }
}
