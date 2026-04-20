package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.common.enums.FlowType;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.dto.response.AccountResponse;
import com.trading.entity.Account;
import com.trading.entity.AccountFlow;
import com.trading.mapper.AccountFlowMapper;
import com.trading.mapper.AccountMapper;
import com.trading.service.AccountService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 账户服务实现
 *
 * 核心设计：
 * 1. 使用乐观锁（@Version）保证并发更新余额时的数据一致性
 * 2. 每次资金变动都记录流水（AccountFlow），保证可审计
 * 3. 冻结/解冻逻辑分离，支持下单冻结、撤单解冻、成交扣减三种场景
 *
 * 面试要点：
 * - 为什么用乐观锁而不是悲观锁？
 *   -> 交易系统读多写少，乐观锁减少锁等待；冲突时重试即可
 * - 乐观锁冲突了怎么办？
 *   -> MyBatis-Plus 的 @Version 会在 UPDATE 时自动携带版本号条件
 *   -> 更新影响行数为0时说明版本冲突，返回 false 由上层处理
 */
@Slf4j
@Service
public class AccountServiceImpl implements AccountService {

    private static final int MAX_RETRY = 3;

    private final AccountMapper accountMapper;
    private final AccountFlowMapper accountFlowMapper;

    public AccountServiceImpl(AccountMapper accountMapper, AccountFlowMapper accountFlowMapper) {
        this.accountMapper = accountMapper;
        this.accountFlowMapper = accountFlowMapper;
    }

    @Override
    public AccountResponse getAccountInfo(Long userId) {
        Account account = getAccountByUserId(userId);
        return AccountResponse.builder()
                .accountId(account.getId())
                .userId(account.getUserId())
                .balance(account.getBalance())
                .frozenAmount(account.getFrozenAmount())
                .availableBalance(account.getAvailableBalance())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deposit(Long userId, BigDecimal amount) {
        Account account = getAccountByUserId(userId);
        BigDecimal balanceBefore = account.getBalance();
        BigDecimal balanceAfter = balanceBefore.add(amount);

        // 乐观锁更新余额
        account.setBalance(balanceAfter);
        int rows = accountMapper.updateById(account);
        if (rows == 0) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "充值失败，请重试");
        }

        // 记录流水
        saveFlow(userId, account.getId(), FlowType.DEPOSIT, amount, balanceBefore, balanceAfter, "DEPOSIT", "模拟充值");
        log.info("充值成功 | userId={} | amount={} | balanceAfter={}", userId, amount, balanceAfter);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean freezeBalance(Long userId, BigDecimal amount, String bizId) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Account account = getAccountByUserId(userId);

            // 校验可用余额
            if (account.getAvailableBalance().compareTo(amount) < 0) {
                throw new BusinessException(ResultCode.ACCOUNT_BALANCE_NOT_ENOUGH,
                        "可用余额不足，当前可用: " + account.getAvailableBalance());
            }

            BigDecimal frozenBefore = account.getFrozenAmount();
            account.setFrozenAmount(frozenBefore.add(amount));

            int rows = accountMapper.updateById(account);
            if (rows > 0) {
                saveFlow(userId, account.getId(), FlowType.FREEZE, amount,
                        account.getBalance(), account.getBalance(), bizId, "下单冻结");
                log.info("资金冻结成功 | userId={} | amount={} | bizId={}", userId, amount, bizId);
                return true;
            }
            log.warn("资金冻结乐观锁冲突，重试 {}/{} | userId={}", retry + 1, MAX_RETRY, userId);
        }
        log.error("资金冻结失败，超过最大重试次数 | userId={} | amount={}", userId, amount);
        return false;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean unfreezeBalance(Long userId, BigDecimal amount, String bizId) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Account account = getAccountByUserId(userId);

            BigDecimal frozenBefore = account.getFrozenAmount();
            if (frozenBefore.compareTo(amount) < 0) {
                log.error("解冻金额超过已冻结金额 | userId={} | frozen={} | unfreeze={}", userId, frozenBefore, amount);
                return false;
            }

            account.setFrozenAmount(frozenBefore.subtract(amount));
            int rows = accountMapper.updateById(account);
            if (rows > 0) {
                saveFlow(userId, account.getId(), FlowType.UNFREEZE, amount,
                        account.getBalance(), account.getBalance(), bizId, "撤单解冻");
                log.info("资金解冻成功 | userId={} | amount={} | bizId={}", userId, amount, bizId);
                return true;
            }
            log.warn("资金解冻乐观锁冲突，重试 {}/{}", retry + 1, MAX_RETRY);
        }
        return false;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deductFrozen(Long userId, BigDecimal amount, String bizId) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Account account = getAccountByUserId(userId);
            BigDecimal balanceBefore = account.getBalance();

            account.setBalance(balanceBefore.subtract(amount));
            account.setFrozenAmount(account.getFrozenAmount().subtract(amount));

            int rows = accountMapper.updateById(account);
            if (rows > 0) {
                saveFlow(userId, account.getId(), FlowType.TRADE_BUY, amount.negate(),
                        balanceBefore, account.getBalance(), bizId, "买入成交扣款");
                log.info("冻结扣减成功 | userId={} | amount={} | bizId={}", userId, amount, bizId);
                return true;
            }
            log.warn("冻结扣减乐观锁冲突，重试 {}/{}", retry + 1, MAX_RETRY);
        }
        return false;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean addBalance(Long userId, BigDecimal amount, String bizId) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Account account = getAccountByUserId(userId);
            BigDecimal balanceBefore = account.getBalance();

            account.setBalance(balanceBefore.add(amount));
            int rows = accountMapper.updateById(account);
            if (rows > 0) {
                saveFlow(userId, account.getId(), FlowType.TRADE_SELL, amount,
                        balanceBefore, account.getBalance(), bizId, "卖出成交入账");
                log.info("余额增加成功 | userId={} | amount={} | bizId={}", userId, amount, bizId);
                return true;
            }
            log.warn("余额增加乐观锁冲突，重试 {}/{}", retry + 1, MAX_RETRY);
        }
        return false;
    }

    @Override
    public Page<AccountFlow> getFlowList(Long userId, int page, int size) {
        return accountFlowMapper.selectPage(
                new Page<>(page, size),
                new LambdaQueryWrapper<AccountFlow>()
                        .eq(AccountFlow::getUserId, userId)
                        .orderByDesc(AccountFlow::getCreateTime)
        );
    }

    // ==================== 私有方法 ====================

    private Account getAccountByUserId(Long userId) {
        Account account = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>().eq(Account::getUserId, userId));
        if (account == null) {
            throw new BusinessException(ResultCode.ACCOUNT_NOT_FOUND);
        }
        return account;
    }

    private void saveFlow(Long userId, Long accountId, FlowType flowType,
                          BigDecimal amount, BigDecimal before, BigDecimal after,
                          String bizId, String remark) {
        AccountFlow flow = new AccountFlow();
        flow.setUserId(userId);
        flow.setAccountId(accountId);
        flow.setFlowType(flowType.getCode());
        flow.setAmount(amount);
        flow.setBalanceBefore(before);
        flow.setBalanceAfter(after);
        flow.setBizId(bizId);
        flow.setRemark(remark);
        accountFlowMapper.insert(flow);
    }
}
