package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 资金账户实体
 *
 * 设计说明：
 * - balance: 总余额
 * - frozenAmount: 冻结金额（下单时冻结，成交后扣除，撤单解冻）
 * - 可用余额 = balance - frozenAmount
 * - version: 乐观锁版本号，防止并发更新余额导致数据不一致
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_account")
public class Account extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 账户余额 */
    private BigDecimal balance;

    /** 冻结金额 */
    private BigDecimal frozenAmount;

    /** 乐观锁版本号 */
    @Version
    private Integer version;

    /**
     * 计算可用余额
     */
    public BigDecimal getAvailableBalance() {
        return balance.subtract(frozenAmount);
    }
}
