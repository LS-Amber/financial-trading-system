package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 账户流水实体
 * 记录每一笔资金变动，保证资金可追溯、可审计
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_account_flow")
public class AccountFlow extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 账户ID */
    private Long accountId;

    /** 流水类型: 1=充值, 2=提现, 3=冻结, 4=解冻, 5=买入扣款, 6=卖出入账, 7=手续费 */
    private Integer flowType;

    /** 变动金额（正为入，负为出） */
    private BigDecimal amount;

    /** 变动前余额 */
    private BigDecimal balanceBefore;

    /** 变动后余额 */
    private BigDecimal balanceAfter;

    /** 关联业务ID（如订单号） */
    private String bizId;

    /** 备注 */
    private String remark;
}
