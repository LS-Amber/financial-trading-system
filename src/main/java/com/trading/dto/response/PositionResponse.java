package com.trading.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 持仓响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PositionResponse {

    private Long id;
    private Long userId;
    private Long symbolId;
    private String symbolCode;
    private BigDecimal quantity;
    private BigDecimal availableQuantity;
    private BigDecimal frozenQuantity;
    private BigDecimal avgCost;
    private BigDecimal totalCost;
    /** 当前市值（需要结合行情计算） */
    private BigDecimal marketValue;
    /** 浮动盈亏 */
    private BigDecimal unrealizedPnl;
}
