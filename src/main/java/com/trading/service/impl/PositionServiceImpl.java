package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.dto.response.PositionResponse;
import com.trading.dto.response.QuoteResponse;
import com.trading.entity.Position;
import com.trading.mapper.PositionMapper;
import com.trading.service.MarketService;
import com.trading.service.PositionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 持仓服务实现
 *
 * 设计要点：
 * - 乐观锁保护并发更新（version 字段）
 * - 冻结/解冻逻辑支持卖单挂撤
 * - 平均成本动态计算
 */
@Slf4j
@Service
public class PositionServiceImpl implements PositionService {

    private static final int MAX_RETRY = 3;

    private final PositionMapper positionMapper;
    private final MarketService marketService;

    public PositionServiceImpl(PositionMapper positionMapper, @Lazy MarketService marketService) {
        this.positionMapper = positionMapper;
        this.marketService = marketService;
    }

    @Override
    public List<PositionResponse> getUserPositions(Long userId) {
        List<Position> positions = positionMapper.selectList(
                new LambdaQueryWrapper<Position>()
                        .eq(Position::getUserId, userId)
                        .gt(Position::getQuantity, BigDecimal.ZERO));

        return positions.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    public PositionResponse getPosition(Long userId, Long symbolId) {
        Position position = getOrNull(userId, symbolId);
        if (position == null) {
            throw new BusinessException(ResultCode.POSITION_NOT_FOUND);
        }
        return toResponse(position);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addPosition(Long userId, Long symbolId, String symbolCode,
                            BigDecimal quantity, BigDecimal price) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Position position = getOrNull(userId, symbolId);

            if (position == null) {
                // 新建持仓
                position = new Position();
                position.setUserId(userId);
                position.setSymbolId(symbolId);
                position.setSymbolCode(symbolCode);
                position.setQuantity(quantity);
                position.setAvailableQuantity(quantity);
                position.setFrozenQuantity(BigDecimal.ZERO);
                position.setAvgCost(price);
                position.setTotalCost(price.multiply(quantity));
                position.setVersion(0);
                positionMapper.insert(position);
                log.info("新建持仓 | userId={} | symbol={} | qty={} | cost={}", userId, symbolCode, quantity, price);
                return;
            }

            // 更新现有持仓：重新计算平均成本
            BigDecimal newTotalCost = position.getTotalCost().add(price.multiply(quantity));
            BigDecimal newTotalQty = position.getQuantity().add(quantity);
            BigDecimal newAvgCost = newTotalCost.divide(newTotalQty, 8, RoundingMode.HALF_UP);

            position.setQuantity(newTotalQty);
            position.setAvailableQuantity(position.getAvailableQuantity().add(quantity));
            position.setTotalCost(newTotalCost);
            position.setAvgCost(newAvgCost);

            int rows = positionMapper.updateById(position);
            if (rows > 0) {
                log.info("持仓增加 | userId={} | symbol={} | qty={} | avgCost={}", userId, symbolCode, quantity, newAvgCost);
                return;
            }
            log.warn("持仓更新乐观锁冲突，重试 {}/{}", retry + 1, MAX_RETRY);
        }
        throw new BusinessException(ResultCode.SYSTEM_ERROR, "持仓更新失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reducePosition(Long userId, Long symbolId, BigDecimal quantity) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Position position = getOrNull(userId, symbolId);
            if (position == null || position.getQuantity().compareTo(quantity) < 0) {
                throw new BusinessException(ResultCode.POSITION_NOT_ENOUGH);
            }

            BigDecimal soldCost = position.getAvgCost().multiply(quantity);
            position.setQuantity(position.getQuantity().subtract(quantity));
            position.setFrozenQuantity(position.getFrozenQuantity().subtract(quantity));
            position.setTotalCost(position.getTotalCost().subtract(soldCost));

            int rows = positionMapper.updateById(position);
            if (rows > 0) {
                log.info("持仓减少 | userId={} | symbolId={} | qty={}", userId, symbolId, quantity);
                return;
            }
            log.warn("持仓减少乐观锁冲突，重试 {}/{}", retry + 1, MAX_RETRY);
        }
        throw new BusinessException(ResultCode.SYSTEM_ERROR, "持仓减少失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean freezePosition(Long userId, Long symbolId, BigDecimal quantity) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Position position = getOrNull(userId, symbolId);
            if (position == null || position.getAvailableQuantity().compareTo(quantity) < 0) {
                return false;
            }

            position.setFrozenQuantity(position.getFrozenQuantity().add(quantity));
            position.setAvailableQuantity(position.getAvailableQuantity().subtract(quantity));

            int rows = positionMapper.updateById(position);
            if (rows > 0) {
                return true;
            }
        }
        return false;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean unfreezePosition(Long userId, Long symbolId, BigDecimal quantity) {
        for (int retry = 0; retry < MAX_RETRY; retry++) {
            Position position = getOrNull(userId, symbolId);
            if (position == null) return false;

            position.setFrozenQuantity(position.getFrozenQuantity().subtract(quantity));
            position.setAvailableQuantity(position.getAvailableQuantity().add(quantity));

            int rows = positionMapper.updateById(position);
            if (rows > 0) return true;
        }
        return false;
    }

    // ==================== 私有方法 ====================

    private Position getOrNull(Long userId, Long symbolId) {
        return positionMapper.selectOne(
                new LambdaQueryWrapper<Position>()
                        .eq(Position::getUserId, userId)
                        .eq(Position::getSymbolId, symbolId));
    }

    private PositionResponse toResponse(Position pos) {
        BigDecimal marketValue = BigDecimal.ZERO;
        BigDecimal unrealizedPnl = BigDecimal.ZERO;
        try {
            QuoteResponse quote = marketService.getQuote(pos.getSymbolId());
            if (quote != null) {
                marketValue = quote.getLastPrice().multiply(pos.getQuantity());
                unrealizedPnl = marketValue.subtract(pos.getTotalCost());
            }
        } catch (Exception e) {
            log.debug("计算市值失败 | symbolId={}", pos.getSymbolId());
        }

        return PositionResponse.builder()
                .id(pos.getId())
                .userId(pos.getUserId())
                .symbolId(pos.getSymbolId())
                .symbolCode(pos.getSymbolCode())
                .quantity(pos.getQuantity())
                .availableQuantity(pos.getAvailableQuantity())
                .frozenQuantity(pos.getFrozenQuantity())
                .avgCost(pos.getAvgCost())
                .totalCost(pos.getTotalCost())
                .marketValue(marketValue)
                .unrealizedPnl(unrealizedPnl)
                .build();
    }
}
