package com.trading.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 创建订单请求
 */
@Data
public class OrderCreateRequest {

    @NotNull(message = "品种ID不能为空")
    private Long symbolId;

    @NotNull(message = "交易方向不能为空")
    @Min(value = 1, message = "交易方向: 1=买入, 2=卖出")
    @Max(value = 2, message = "交易方向: 1=买入, 2=卖出")
    private Integer side;

    @NotNull(message = "委托价格不能为空")
    @DecimalMin(value = "0.00000001", message = "委托价格必须大于0")
    private BigDecimal price;

    @NotNull(message = "委托数量不能为空")
    @DecimalMin(value = "0.00000001", message = "委托数量必须大于0")
    private BigDecimal quantity;

    /**
     * 幂等Key（客户端生成，防止重复提交）
     */
    private String clientOrderId;
}
