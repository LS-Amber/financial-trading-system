package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.trading.cache.SymbolCacheManager;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.dto.request.SymbolRequest;
import com.trading.entity.TradeSymbol;
import com.trading.mapper.TradeSymbolMapper;
import com.trading.service.SymbolService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 交易品种服务实现
 *
 * 设计要点：
 * 1. 品种列表使用 Redis 缓存，减少数据库查询
 * 2. 品种变更时主动清除缓存（Cache-Aside 模式）
 * 3. 缓存穿透防护：空结果也缓存短时间
 */
@Slf4j
@Service
public class SymbolServiceImpl implements SymbolService {

    private final TradeSymbolMapper symbolMapper;
    private final SymbolCacheManager cacheManager;

    public SymbolServiceImpl(TradeSymbolMapper symbolMapper, SymbolCacheManager cacheManager) {
        this.symbolMapper = symbolMapper;
        this.cacheManager = cacheManager;
    }

    @Override
    public List<TradeSymbol> listActiveSymbols() {
        // 优先从缓存读取
        List<TradeSymbol> cached = cacheManager.getActiveSymbols();
        if (cached != null) {
            return cached;
        }

        // 缓存未命中，查数据库
        List<TradeSymbol> symbols = symbolMapper.selectList(
                new LambdaQueryWrapper<TradeSymbol>()
                        .eq(TradeSymbol::getStatus, 1)
                        .orderByAsc(TradeSymbol::getSortOrder));

        // 写入缓存
        cacheManager.putActiveSymbols(symbols);
        return symbols;
    }

    @Override
    public TradeSymbol getById(Long symbolId) {
        // 优先缓存
        TradeSymbol cached = cacheManager.getSymbol(symbolId);
        if (cached != null) {
            return cached;
        }

        TradeSymbol symbol = symbolMapper.selectById(symbolId);
        if (symbol == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }

        cacheManager.putSymbol(symbol);
        return symbol;
    }

    @Override
    public TradeSymbol getByCode(String symbolCode) {
        TradeSymbol symbol = symbolMapper.selectOne(
                new LambdaQueryWrapper<TradeSymbol>().eq(TradeSymbol::getSymbolCode, symbolCode));
        if (symbol == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }
        return symbol;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createSymbol(SymbolRequest request) {
        // 校验编码唯一性
        Long count = symbolMapper.selectCount(
                new LambdaQueryWrapper<TradeSymbol>().eq(TradeSymbol::getSymbolCode, request.getSymbolCode()));
        if (count > 0) {
            throw new BusinessException(ResultCode.SYMBOL_ALREADY_EXISTS);
        }

        TradeSymbol symbol = new TradeSymbol();
        symbol.setSymbolCode(request.getSymbolCode());
        symbol.setSymbolName(request.getSymbolName());
        symbol.setBaseCurrency(request.getBaseCurrency());
        symbol.setQuoteCurrency(request.getQuoteCurrency());
        symbol.setMinQuantity(request.getMinQuantity());
        symbol.setMaxQuantity(request.getMaxQuantity());
        symbol.setPricePrecision(request.getPricePrecision() != null ? request.getPricePrecision() : 2);
        symbol.setQuantityPrecision(request.getQuantityPrecision() != null ? request.getQuantityPrecision() : 4);
        symbol.setStatus(request.getStatus());
        symbol.setSortOrder(request.getSortOrder() != null ? request.getSortOrder() : 0);
        symbolMapper.insert(symbol);

        // 清除缓存
        cacheManager.evictActiveSymbols();
        log.info("品种创建成功 | code={}", request.getSymbolCode());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSymbol(Long id, SymbolRequest request) {
        TradeSymbol symbol = symbolMapper.selectById(id);
        if (symbol == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }

        symbol.setSymbolName(request.getSymbolName());
        symbol.setMinQuantity(request.getMinQuantity());
        symbol.setMaxQuantity(request.getMaxQuantity());
        symbol.setPricePrecision(request.getPricePrecision());
        symbol.setQuantityPrecision(request.getQuantityPrecision());
        symbol.setStatus(request.getStatus());
        symbol.setSortOrder(request.getSortOrder());
        symbolMapper.updateById(symbol);

        // 清除缓存
        cacheManager.evictSymbol(id);
        cacheManager.evictActiveSymbols();
        log.info("品种更新成功 | id={} | code={}", id, symbol.getSymbolCode());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        TradeSymbol symbol = symbolMapper.selectById(id);
        if (symbol == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }

        symbol.setStatus(status);
        symbolMapper.updateById(symbol);

        cacheManager.evictSymbol(id);
        cacheManager.evictActiveSymbols();
        log.info("品种状态更新 | id={} | status={}", id, status);
    }
}
