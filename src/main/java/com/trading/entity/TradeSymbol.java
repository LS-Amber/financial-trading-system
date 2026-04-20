package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 交易品种实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_trade_symbol")
public class TradeSymbol extends BaseEntity {

    /** 品种编码（如 BTC_USDT） */
    private String symbolCode;

    /** 品种名称 */
    private String symbolName;

    /** 基础货币（如 BTC） */
    private String baseCurrency;

    /** 计价货币（如 USDT） */
    private String quoteCurrency;

    /** 最小交易数量 */
    private BigDecimal minQuantity;

    /** 最大交易数量 */
    private BigDecimal maxQuantity;

    /** 价格精度（小数位数） */
    private Integer pricePrecision;

    /** 数量精度（小数位数） */
    private Integer quantityPrecision;

    /** 状态: 1=启用, 0=停用 */
    private Integer status;

    /** 排序权重 */
    private Integer sortOrder;
}
