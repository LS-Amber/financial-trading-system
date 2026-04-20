package com.trading.service;

import com.trading.dto.response.QuoteResponse;

import java.math.BigDecimal;
import java.util.List;

/**
 * 行情服务接口
 */
public interface MarketService {

    /**
     * 获取品种行情
     */
    QuoteResponse getQuote(Long symbolId);

    /**
     * 获取所有品种行情
     */
    List<QuoteResponse> getAllQuotes();

    /**
     * 更新行情（管理员 / 定时任务模拟）
     */
    void updateQuote(Long symbolId, BigDecimal lastPrice);

    /**
     * 获取热门品种行情
     */
    List<QuoteResponse> getHotQuotes();
}
