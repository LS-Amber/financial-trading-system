package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 风控规则实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_risk_rule")
public class RiskRule extends BaseEntity {

    /** 规则编码 */
    private String ruleCode;

    /** 规则名称 */
    private String ruleName;

    /** 规则类型 */
    private String ruleType;

    /** 阈值 */
    private BigDecimal threshold;

    /** 状态: 1=启用, 0=停用 */
    private Integer status;

    /** 描述 */
    private String description;
}
