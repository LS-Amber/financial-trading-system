package com.trading.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponse {

    private Long id;
    private String orderNo;
    private Long userId;
    private Long symbolId;
    private String symbolCode;
    private Integer side;
    private String sideDesc;
    private BigDecimal price;
    private BigDecimal quantity;
    private BigDecimal filledQuantity;
    private BigDecimal filledAmount;
    private Integer status;
    private String statusDesc;
    private LocalDateTime submitTime;
    private LocalDateTime finishTime;
    private LocalDateTime createTime;
}
