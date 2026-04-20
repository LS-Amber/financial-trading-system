package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.trading.cache.MarketCacheManager;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.dto.response.QuoteResponse;
import com.trading.entity.MarketQuote;
import com.trading.entity.TradeSymbol;
import com.trading.mapper.MarketQuoteMapper;
import com.trading.service.MarketService;
import com.trading.service.SymbolService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;

/**
 * 行情服务实现
 *
 * 设计要点：
 * 1. 行情数据优先从缓存读取（双层缓存：本地 + Redis）
 * 2. 使用 LongAdder 统计行情查询次数（面试亮点：高并发计数）
 * 3. 行情更新通过定时任务模拟（简化实现）
 */
@Slf4j
@Service
public class MarketServiceImpl implements MarketService {

    private final MarketQuoteMapper quoteMapper;
    private final MarketCacheManager cacheManager;
    private final SymbolService symbolService;

    /** 使用 LongAdder 统计行情查询次数 - 比 AtomicLong 在高并发下性能更好 */
    private final LongAdder queryCounter = new LongAdder();

    public MarketServiceImpl(MarketQuoteMapper quoteMapper, MarketCacheManager cacheManager, SymbolService symbolService) {
        this.quoteMapper = quoteMapper;
        this.cacheManager = cacheManager;
        this.symbolService = symbolService;
    }

    @Override
    public QuoteResponse getQuote(Long symbolId) {
        queryCounter.increment();

        // 1. 优先从缓存获取
        QuoteResponse cached = cacheManager.getQuote(symbolId);
        if (cached != null) {
            return cached;
        }

        // 2. 缓存未命中，查数据库
        MarketQuote quote = quoteMapper.selectOne(
                new LambdaQueryWrapper<MarketQuote>().eq(MarketQuote::getSymbolId, symbolId));
        if (quote == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND, "行情数据不存在");
        }

        TradeSymbol symbol = symbolService.getById(symbolId);
        QuoteResponse response = buildQuoteResponse(quote, symbol);

        // 3. 写入缓存
        cacheManager.putQuote(symbolId, response);
        return response;
    }

    @Override
    public List<QuoteResponse> getAllQuotes() {
        List<TradeSymbol> symbols = symbolService.listActiveSymbols();
        return symbols.stream()
                .map(s -> {
                    try {
                        return getQuote(s.getId());
                    } catch (Exception e) {
                        log.warn("获取品种行情失败 | symbolId={}", s.getId());
                        return null;
                    }
                })
                .filter(q -> q != null)
                .collect(Collectors.toList());
    }

    @Override
    public void updateQuote(Long symbolId, BigDecimal lastPrice) {
        MarketQuote quote = quoteMapper.selectOne(
                new LambdaQueryWrapper<MarketQuote>().eq(MarketQuote::getSymbolId, symbolId));
        if (quote == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }

        BigDecimal oldPrice = quote.getLastPrice();
        BigDecimal change = BigDecimal.ZERO;
        if (oldPrice.compareTo(BigDecimal.ZERO) > 0) {
            change = lastPrice.subtract(oldPrice)
                    .divide(oldPrice, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        }

        quote.setLastPrice(lastPrice);
        quote.setBidPrice(lastPrice.subtract(BigDecimal.valueOf(0.1)));
        quote.setAskPrice(lastPrice.add(BigDecimal.valueOf(0.1)));
        quote.setChangePercent(change);

        if (lastPrice.compareTo(quote.getHighPrice()) > 0) {
            quote.setHighPrice(lastPrice);
        }
        if (lastPrice.compareTo(quote.getLowPrice()) < 0) {
            quote.setLowPrice(lastPrice);
        }

        quoteMapper.updateById(quote);

        // 更新缓存
        TradeSymbol symbol = symbolService.getById(symbolId);
        cacheManager.putQuote(symbolId, buildQuoteResponse(quote, symbol));

        log.debug("行情更新 | symbolId={} | price={} | change={}%", symbolId, lastPrice, change);
    }

    @Override
    public List<QuoteResponse> getHotQuotes() {
        // 简化实现：返回排序前3的品种行情
        List<TradeSymbol> symbols = symbolService.listActiveSymbols();
        return symbols.stream()
                .limit(3)
                .map(s -> getQuote(s.getId()))
                .collect(Collectors.toList());
    }

    /**
     * 获取查询计数（供监控使用）
     */
    public long getQueryCount() {
        return queryCounter.sum();
    }

    private QuoteResponse buildQuoteResponse(MarketQuote quote, TradeSymbol symbol) {
        return QuoteResponse.builder()
                .symbolId(quote.getSymbolId())
                .symbolCode(quote.getSymbolCode())
                .symbolName(symbol != null ? symbol.getSymbolName() : quote.getSymbolCode())
                .lastPrice(quote.getLastPrice())
                .bidPrice(quote.getBidPrice())
                .askPrice(quote.getAskPrice())
                .highPrice(quote.getHighPrice())
                .lowPrice(quote.getLowPrice())
                .volume(quote.getVolume())
                .changePercent(quote.getChangePercent())
                .build();
    }
}
