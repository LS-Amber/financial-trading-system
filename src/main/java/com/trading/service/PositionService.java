package com.trading.service;

import com.trading.dto.response.PositionResponse;

import java.math.BigDecimal;
import java.util.List;

/**
 * 持仓服务接口
 */
public interface PositionService {

    /**
     * 查询用户所有持仓
     */
    List<PositionResponse> getUserPositions(Long userId);

    /**
     * 查询用户某品种持仓
     */
    PositionResponse getPosition(Long userId, Long symbolId);

    /**
     * 买入增加持仓
     */
    void addPosition(Long userId, Long symbolId, String symbolCode, BigDecimal quantity, BigDecimal price);

    /**
     * 卖出减少持仓
     */
    void reducePosition(Long userId, Long symbolId, BigDecimal quantity);

    /**
     * 冻结持仓（挂卖单时）
     */
    boolean freezePosition(Long userId, Long symbolId, BigDecimal quantity);

    /**
     * 解冻持仓（撤卖单时）
     */
    boolean unfreezePosition(Long userId, Long symbolId, BigDecimal quantity);
}
