package com.trading.common.result;

import lombok.Getter;

/**
 * 统一响应码枚举
 * 按模块划分响应码范围，便于排查问题
 */
@Getter
public enum ResultCode {

    // ==================== 通用 1xxx ====================
    SUCCESS(1000, "操作成功"),
    FAIL(1001, "操作失败"),
    PARAM_ERROR(1002, "参数错误"),
    UNAUTHORIZED(1003, "未登录或Token已过期"),
    FORBIDDEN(1004, "无权限访问"),
    NOT_FOUND(1005, "资源不存在"),
    RATE_LIMITED(1006, "请求过于频繁，请稍后再试"),
    DUPLICATE_REQUEST(1007, "重复请求，请勿重复提交"),
    SYSTEM_ERROR(1999, "系统内部错误"),

    // ==================== 用户模块 2xxx ====================
    USER_NOT_FOUND(2001, "用户不存在"),
    USER_ALREADY_EXISTS(2002, "用户名已存在"),
    USER_PASSWORD_ERROR(2003, "密码错误"),
    USER_DISABLED(2004, "用户已被禁用"),
    USER_TOKEN_INVALID(2005, "Token无效"),

    // ==================== 账户模块 3xxx ====================
    ACCOUNT_NOT_FOUND(3001, "账户不存在"),
    ACCOUNT_BALANCE_NOT_ENOUGH(3002, "账户余额不足"),
    ACCOUNT_FROZEN(3003, "账户已冻结"),
    ACCOUNT_FLOW_ERROR(3004, "资金流水记录异常"),

    // ==================== 交易品种模块 4xxx ====================
    SYMBOL_NOT_FOUND(4001, "交易品种不存在"),
    SYMBOL_DISABLED(4002, "交易品种已停用"),
    SYMBOL_ALREADY_EXISTS(4003, "交易品种已存在"),

    // ==================== 订单模块 5xxx ====================
    ORDER_NOT_FOUND(5001, "订单不存在"),
    ORDER_CANNOT_CANCEL(5002, "订单状态不允许取消"),
    ORDER_CREATE_FAIL(5003, "创单失败"),
    ORDER_AMOUNT_EXCEED(5004, "订单金额超过限额"),
    ORDER_QUANTITY_INVALID(5005, "订单数量不合法"),

    // ==================== 撮合模块 6xxx ====================
    MATCH_ENGINE_ERROR(6001, "撮合引擎异常"),
    MATCH_ENGINE_BUSY(6002, "撮合引擎繁忙"),

    // ==================== 风控模块 7xxx ====================
    RISK_CHECK_FAIL(7001, "风控校验未通过"),
    RISK_BALANCE_NOT_ENOUGH(7002, "风控：余额不足"),
    RISK_AMOUNT_EXCEED(7003, "风控：超过单笔限额"),
    RISK_SYMBOL_DISABLED(7004, "风控：品种不可交易"),
    RISK_USER_DISABLED(7005, "风控：用户状态异常"),

    // ==================== 持仓模块 8xxx ====================
    POSITION_NOT_FOUND(8001, "持仓不存在"),
    POSITION_NOT_ENOUGH(8002, "持仓数量不足");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
