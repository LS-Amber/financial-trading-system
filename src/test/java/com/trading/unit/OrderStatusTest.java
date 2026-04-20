package com.trading.unit;

import com.trading.common.enums.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 订单状态流转单元测试
 */
@DisplayName("订单状态枚举单元测试")
class OrderStatusTest {

    @Test
    @DisplayName("待提交和已提交状态可取消")
    void shouldBeCancellable_whenPendingOrSubmitted() {
        assertTrue(OrderStatus.PENDING.isCancellable());
        assertTrue(OrderStatus.SUBMITTED.isCancellable());
    }

    @Test
    @DisplayName("终态订单不可取消")
    void shouldNotBeCancellable_whenInFinalState() {
        assertFalse(OrderStatus.FILLED.isCancellable());
        assertFalse(OrderStatus.CANCELLED.isCancellable());
        assertFalse(OrderStatus.FAILED.isCancellable());
    }

    @Test
    @DisplayName("全部成交/已取消/失败为终态")
    void shouldBeFinal_forTerminalStates() {
        assertTrue(OrderStatus.FILLED.isFinal());
        assertTrue(OrderStatus.CANCELLED.isFinal());
        assertTrue(OrderStatus.FAILED.isFinal());
    }

    @Test
    @DisplayName("待提交/已提交/部分成交非终态")
    void shouldNotBeFinal_forActiveStates() {
        assertFalse(OrderStatus.PENDING.isFinal());
        assertFalse(OrderStatus.SUBMITTED.isFinal());
        assertFalse(OrderStatus.PARTIAL_FILLED.isFinal());
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    @DisplayName("所有状态码应能正确反查")
    void shouldResolveFromCode(OrderStatus status) {
        assertEquals(status, OrderStatus.fromCode(status.getCode()));
    }

    @Test
    @DisplayName("无效状态码应抛异常")
    void shouldThrow_forInvalidCode() {
        assertThrows(IllegalArgumentException.class, () -> OrderStatus.fromCode(99));
    }
}
