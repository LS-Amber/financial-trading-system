package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 持仓实体
 * 记录用户在每个品种上的持仓数量和成本
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_position")
public class Position extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 品种ID */
    private Long symbolId;

    /** 品种编码 */
    private String symbolCode;

    /** 持仓数量 */
    private BigDecimal quantity;

    /** 可用数量（总数量 - 卖出冻结数量） */
    private BigDecimal availableQuantity;

    /** 冻结数量（挂卖单时冻结） */
    private BigDecimal frozenQuantity;

    /** 平均持仓成本 */
    private BigDecimal avgCost;

    /** 累计买入金额 */
    private BigDecimal totalCost;

    /** 乐观锁版本号 */
    @Version
    private Integer version;
}
