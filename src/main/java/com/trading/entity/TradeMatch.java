package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 成交记录实体
 * 一次撮合可能产生一条或多条成交记录（部分成交场景）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_trade_match")
public class TradeMatch extends BaseEntity {

    /** 成交编号 */
    private String matchNo;

    /** 品种ID */
    private Long symbolId;

    /** 品种编码 */
    private String symbolCode;

    /** 买方订单号 */
    private String buyOrderNo;

    /** 买方用户ID */
    private Long buyUserId;

    /** 卖方订单号 */
    private String sellOrderNo;

    /** 卖方用户ID */
    private Long sellUserId;

    /** 成交价格 */
    private BigDecimal price;

    /** 成交数量 */
    private BigDecimal quantity;

    /** 成交金额 */
    private BigDecimal amount;

    /** 成交时间 */
    private LocalDateTime matchTime;
}
