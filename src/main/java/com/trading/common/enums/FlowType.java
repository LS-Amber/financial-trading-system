package com.trading.common.enums;

import lombok.Getter;

/**
 * 账户流水类型枚举
 */
@Getter
public enum FlowType {

    DEPOSIT(1, "充值"),
    WITHDRAW(2, "提现"),
    FREEZE(3, "冻结"),
    UNFREEZE(4, "解冻"),
    TRADE_BUY(5, "买入扣款"),
    TRADE_SELL(6, "卖出入账"),
    TRADE_FEE(7, "手续费");

    private final int code;
    private final String desc;

    FlowType(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
