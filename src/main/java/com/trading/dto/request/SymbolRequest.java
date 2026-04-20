package com.trading.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 交易品种创建/更新请求（管理员）
 */
@Data
public class SymbolRequest {

    @NotBlank(message = "品种编码不能为空")
    private String symbolCode;

    @NotBlank(message = "品种名称不能为空")
    private String symbolName;

    @NotBlank(message = "基础货币不能为空")
    private String baseCurrency;

    @NotBlank(message = "计价货币不能为空")
    private String quoteCurrency;

    private BigDecimal minQuantity;
    private BigDecimal maxQuantity;
    private Integer pricePrecision;
    private Integer quantityPrecision;

    @NotNull(message = "状态不能为空")
    private Integer status;

    private Integer sortOrder;
}
