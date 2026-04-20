package com.trading.service;

import com.trading.dto.request.SymbolRequest;
import com.trading.entity.TradeSymbol;

import java.util.List;

/**
 * 交易品种服务接口
 */
public interface SymbolService {

    /**
     * 查询所有启用的品种
     */
    List<TradeSymbol> listActiveSymbols();

    /**
     * 根据ID查询品种
     */
    TradeSymbol getById(Long symbolId);

    /**
     * 根据编码查询品种
     */
    TradeSymbol getByCode(String symbolCode);

    /**
     * 创建品种（管理员）
     */
    void createSymbol(SymbolRequest request);

    /**
     * 更新品种（管理员）
     */
    void updateSymbol(Long id, SymbolRequest request);

    /**
     * 更新品种状态（管理员）
     */
    void updateStatus(Long id, Integer status);
}
