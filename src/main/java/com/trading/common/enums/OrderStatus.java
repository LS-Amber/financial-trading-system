package com.trading.common.enums;

import lombok.Getter;

/**
 * 订单状态枚举
 * 状态流转：PENDING -> SUBMITTED -> PARTIAL_FILLED / FILLED / CANCELLED / FAILED
 */
@Getter
public enum OrderStatus {

    PENDING(0, "待提交"),
    SUBMITTED(1, "已提交"),
    PARTIAL_FILLED(2, "部分成交"),
    FILLED(3, "全部成交"),
    CANCELLED(4, "已取消"),
    FAILED(5, "成交失败");

    private final int code;
    private final String desc;

    OrderStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static OrderStatus fromCode(int code) {
        for (OrderStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知订单状态码: " + code);
    }

    /**
     * 判断订单是否可取消
     */
    public boolean isCancellable() {
        return this == PENDING || this == SUBMITTED;
    }

    /**
     * 判断订单是否为终态
     */
    public boolean isFinal() {
        return this == FILLED || this == CANCELLED || this == FAILED;
    }
}
