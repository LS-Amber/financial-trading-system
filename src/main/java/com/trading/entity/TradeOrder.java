package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易订单实体
 *
 * 状态流转：
 * PENDING(0) -> SUBMITTED(1) -> PARTIAL_FILLED(2) / FILLED(3)
 *                             -> CANCELLED(4)
 *                             -> FAILED(5)
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_trade_order")
public class TradeOrder extends BaseEntity {

    /** 订单号（雪花算法生成） */
    private String orderNo;

    /** 用户ID */
    private Long userId;

    /** 品种ID */
    private Long symbolId;

    /** 品种编码 */
    private String symbolCode;

    /** 方向: 1=买入, 2=卖出 */
    private Integer side;

    /** 委托价格 */
    private BigDecimal price;

    /** 委托数量 */
    private BigDecimal quantity;

    /** 已成交数量 */
    private BigDecimal filledQuantity;

    /** 已成交金额 */
    private BigDecimal filledAmount;

    /** 订单状态: 0=待提交, 1=已提交, 2=部分成交, 3=全部成交, 4=已取消, 5=失败 */
    private Integer status;

    /** 冻结金额（买单冻结资金） */
    private BigDecimal frozenAmount;

    /** 幂等Key */
    private String idempotentKey;

    /** 提交时间 */
    private LocalDateTime submitTime;

    /** 完成时间 */
    private LocalDateTime finishTime;

    /** 备注 */
    private String remark;
}
