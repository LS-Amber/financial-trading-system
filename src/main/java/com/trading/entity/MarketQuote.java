package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 行情报价实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_market_quote")
public class MarketQuote extends BaseEntity {

    /** 品种ID */
    private Long symbolId;

    /** 品种编码 */
    private String symbolCode;

    /** 最新价格 */
    private BigDecimal lastPrice;

    /** 买一价 */
    private BigDecimal bidPrice;

    /** 卖一价 */
    private BigDecimal askPrice;

    /** 24小时最高价 */
    private BigDecimal highPrice;

    /** 24小时最低价 */
    private BigDecimal lowPrice;

    /** 24小时成交量 */
    private BigDecimal volume;

    /** 24小时涨跌幅（百分比） */
    private BigDecimal changePercent;
}
