package com.trading.common.enums;

import lombok.Getter;

/**
 * 交易品种状态枚举
 */
@Getter
public enum SymbolStatus {

    ENABLED(1, "启用"),
    DISABLED(0, "停用");

    private final int code;
    private final String desc;

    SymbolStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
