package com.trading.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.dto.response.AccountResponse;
import com.trading.entity.AccountFlow;

import java.math.BigDecimal;

/**
 * 账户服务接口
 */
public interface AccountService {

    /**
     * 查询账户信息
     */
    AccountResponse getAccountInfo(Long userId);

    /**
     * 充值（模拟）
     */
    void deposit(Long userId, BigDecimal amount);

    /**
     * 冻结资金（下单时调用）
     */
    boolean freezeBalance(Long userId, BigDecimal amount, String bizId);

    /**
     * 解冻资金（撤单时调用）
     */
    boolean unfreezeBalance(Long userId, BigDecimal amount, String bizId);

    /**
     * 扣减冻结资金（成交后调用，从冻结金额中实际扣除）
     */
    boolean deductFrozen(Long userId, BigDecimal amount, String bizId);

    /**
     * 增加余额（卖出成交入账）
     */
    boolean addBalance(Long userId, BigDecimal amount, String bizId);

    /**
     * 查询资金流水
     */
    Page<AccountFlow> getFlowList(Long userId, int page, int size);
}
