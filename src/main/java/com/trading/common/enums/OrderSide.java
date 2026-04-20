package com.trading.common.enums;

import lombok.Getter;

/**
 * 交易方向枚举
 */
@Getter
public enum OrderSide {

    BUY(1, "买入"),
    SELL(2, "卖出");

    private final int code;
    private final String desc;

    OrderSide(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static OrderSide fromCode(int code) {
        for (OrderSide side : values()) {
            if (side.code == code) {
                return side;
            }
        }
        throw new IllegalArgumentException("未知交易方向: " + code);
    }
}
