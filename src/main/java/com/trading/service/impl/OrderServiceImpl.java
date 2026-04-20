package com.trading.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.common.enums.OrderSide;
import com.trading.common.enums.OrderStatus;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.common.util.SnowflakeIdGenerator;
import com.trading.dto.request.OrderCreateRequest;
import com.trading.dto.response.AccountResponse;
import com.trading.dto.response.MatchResponse;
import com.trading.dto.response.OrderResponse;
import com.trading.entity.*;
import com.trading.mapper.TradeMatchMapper;
import com.trading.mapper.TradeOrderMapper;
import com.trading.mapper.UserMapper;
import com.trading.match.MatchEngine;
import com.trading.risk.RiskChecker;
import com.trading.service.AccountService;
import com.trading.service.OrderService;
import com.trading.service.PositionService;
import com.trading.service.SymbolService;
import com.trading.task.MatchResultProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 订单服务实现
 *
 * 核心流程：创建订单 -> 风控校验 -> 冻结资金/持仓 -> 提交撮合 -> 异步处理成交结果
 *
 * 设计要点：
 * 1. 下单先同步完成风控+冻结，再异步提交撮合
 * 2. 撮合结果通过 MatchResultProcessor 异步落库
 * 3. 幂等控制通过 clientOrderId + Redis 实现
 */
@Slf4j
@Service
public class OrderServiceImpl implements OrderService {

    private final TradeOrderMapper orderMapper;
    private final TradeMatchMapper matchMapper;
    private final UserMapper userMapper;
    private final SnowflakeIdGenerator idGenerator;
    private final RiskChecker riskChecker;
    private final MatchEngine matchEngine;
    private final AccountService accountService;
    private final PositionService positionService;
    private final SymbolService symbolService;
    private final MatchResultProcessor matchResultProcessor;

    public OrderServiceImpl(TradeOrderMapper orderMapper, TradeMatchMapper matchMapper,
                            UserMapper userMapper, SnowflakeIdGenerator idGenerator,
                            RiskChecker riskChecker, MatchEngine matchEngine,
                            AccountService accountService, PositionService positionService,
                            SymbolService symbolService, MatchResultProcessor matchResultProcessor) {
        this.orderMapper = orderMapper;
        this.matchMapper = matchMapper;
        this.userMapper = userMapper;
        this.idGenerator = idGenerator;
        this.riskChecker = riskChecker;
        this.matchEngine = matchEngine;
        this.accountService = accountService;
        this.positionService = positionService;
        this.symbolService = symbolService;
        this.matchResultProcessor = matchResultProcessor;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderResponse createOrder(Long userId, OrderCreateRequest request) {
        // 1. 查询基础数据
        User user = userMapper.selectById(userId);
        TradeSymbol symbol = symbolService.getById(request.getSymbolId());
        AccountResponse accountResp = null;
        Account account = null;
        Position position = null;

        // 构造简化的 Account 对象用于风控
        var accountInfo = accountService.getAccountInfo(userId);
        account = new Account();
        account.setUserId(userId);
        account.setBalance(accountInfo.getBalance());
        account.setFrozenAmount(accountInfo.getFrozenAmount());

        if (request.getSide() == OrderSide.SELL.getCode()) {
            try {
                var posInfo = positionService.getPosition(userId, request.getSymbolId());
                position = new Position();
                position.setUserId(userId);
                position.setSymbolId(request.getSymbolId());
                position.setAvailableQuantity(posInfo.getAvailableQuantity());
                position.setQuantity(posInfo.getQuantity());
            } catch (BusinessException e) {
                position = null;
            }
        }

        // 2. 风控校验
        riskChecker.checkOrder(request, user, symbol, account, position);

        // 3. 生成订单号
        String orderNo = idGenerator.nextIdStr();
        BigDecimal orderAmount = request.getPrice().multiply(request.getQuantity());

        // 4. 冻结资金或持仓
        if (request.getSide() == OrderSide.BUY.getCode()) {
            boolean frozen = accountService.freezeBalance(userId, orderAmount, orderNo);
            if (!frozen) {
                throw new BusinessException(ResultCode.ACCOUNT_BALANCE_NOT_ENOUGH, "资金冻结失败");
            }
        } else {
            boolean frozen = positionService.freezePosition(userId, request.getSymbolId(), request.getQuantity());
            if (!frozen) {
                throw new BusinessException(ResultCode.POSITION_NOT_ENOUGH, "持仓冻结失败");
            }
        }

        // 5. 创建订单记录
        TradeOrder order = new TradeOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setSymbolId(request.getSymbolId());
        order.setSymbolCode(symbol.getSymbolCode());
        order.setSide(request.getSide());
        order.setPrice(request.getPrice());
        order.setQuantity(request.getQuantity());
        order.setFilledQuantity(BigDecimal.ZERO);
        order.setFilledAmount(BigDecimal.ZERO);
        order.setStatus(OrderStatus.SUBMITTED.getCode());
        order.setFrozenAmount(request.getSide() == OrderSide.BUY.getCode() ? orderAmount : BigDecimal.ZERO);
        order.setIdempotentKey(request.getClientOrderId());
        order.setSubmitTime(LocalDateTime.now());
        orderMapper.insert(order);

        log.info("订单创建成功 | orderNo={} | userId={} | symbol={} | side={} | price={} | qty={}",
                orderNo, userId, symbol.getSymbolCode(), request.getSide(),
                request.getPrice(), request.getQuantity());

        // 6. 提交撮合引擎（异步处理成交结果）
        MatchEngine.OrderEntry entry = new MatchEngine.OrderEntry();
        entry.setOrderNo(orderNo);
        entry.setUserId(userId);
        entry.setSymbolId(request.getSymbolId());
        entry.setBuy(request.getSide() == OrderSide.BUY.getCode());
        entry.setPrice(request.getPrice());
        entry.setQuantity(request.getQuantity());
        entry.setFilledQuantity(BigDecimal.ZERO);
        entry.setCreateTime(LocalDateTime.now());

        // 异步提交撮合任务
        matchResultProcessor.submitMatchTask(entry, symbol.getSymbolCode());

        return toOrderResponse(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long userId, String orderNo) {
        TradeOrder order = orderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getOrderNo, orderNo)
                        .eq(TradeOrder::getUserId, userId));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }

        OrderStatus status = OrderStatus.fromCode(order.getStatus());
        if (!status.isCancellable()) {
            throw new BusinessException(ResultCode.ORDER_CANNOT_CANCEL,
                    "当前状态[" + status.getDesc() + "]不允许取消");
        }

        // 从撮合引擎移除
        matchEngine.cancelOrder(order.getSymbolId(), orderNo);

        // 解冻资金或持仓
        if (order.getSide() == OrderSide.BUY.getCode()) {
            BigDecimal unfreezeAmount = order.getFrozenAmount().subtract(order.getFilledAmount());
            if (unfreezeAmount.compareTo(BigDecimal.ZERO) > 0) {
                accountService.unfreezeBalance(userId, unfreezeAmount, orderNo);
            }
        } else {
            BigDecimal unfreezeQty = order.getQuantity().subtract(order.getFilledQuantity());
            if (unfreezeQty.compareTo(BigDecimal.ZERO) > 0) {
                positionService.unfreezePosition(userId, order.getSymbolId(), unfreezeQty);
            }
        }

        // 更新订单状态
        order.setStatus(OrderStatus.CANCELLED.getCode());
        order.setFinishTime(LocalDateTime.now());
        orderMapper.updateById(order);

        log.info("订单取消成功 | orderNo={} | userId={}", orderNo, userId);
    }

    @Override
    public OrderResponse getOrder(Long userId, String orderNo) {
        TradeOrder order = orderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getOrderNo, orderNo)
                        .eq(TradeOrder::getUserId, userId));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        return toOrderResponse(order);
    }

    @Override
    public Page<OrderResponse> getUserOrders(Long userId, Integer status, int page, int size) {
        LambdaQueryWrapper<TradeOrder> wrapper = new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getUserId, userId)
                .orderByDesc(TradeOrder::getCreateTime);
        if (status != null) {
            wrapper.eq(TradeOrder::getStatus, status);
        }

        Page<TradeOrder> orderPage = orderMapper.selectPage(new Page<>(page, size), wrapper);

        Page<OrderResponse> responsePage = new Page<>(orderPage.getCurrent(), orderPage.getSize(), orderPage.getTotal());
        responsePage.setRecords(orderPage.getRecords().stream()
                .map(this::toOrderResponse)
                .collect(Collectors.toList()));
        return responsePage;
    }

    @Override
    public Page<MatchResponse> getUserMatches(Long userId, int page, int size) {
        LambdaQueryWrapper<TradeMatch> wrapper = new LambdaQueryWrapper<TradeMatch>()
                .and(w -> w.eq(TradeMatch::getBuyUserId, userId)
                        .or()
                        .eq(TradeMatch::getSellUserId, userId))
                .orderByDesc(TradeMatch::getMatchTime);

        Page<TradeMatch> matchPage = matchMapper.selectPage(new Page<>(page, size), wrapper);

        Page<MatchResponse> responsePage = new Page<>(matchPage.getCurrent(), matchPage.getSize(), matchPage.getTotal());
        responsePage.setRecords(matchPage.getRecords().stream()
                .map(this::toMatchResponse)
                .collect(Collectors.toList()));
        return responsePage;
    }

    // ==================== 转换方法 ====================

    private OrderResponse toOrderResponse(TradeOrder order) {
        return OrderResponse.builder()
                .id(order.getId())
                .orderNo(order.getOrderNo())
                .userId(order.getUserId())
                .symbolId(order.getSymbolId())
                .symbolCode(order.getSymbolCode())
                .side(order.getSide())
                .sideDesc(OrderSide.fromCode(order.getSide()).getDesc())
                .price(order.getPrice())
                .quantity(order.getQuantity())
                .filledQuantity(order.getFilledQuantity())
                .filledAmount(order.getFilledAmount())
                .status(order.getStatus())
                .statusDesc(OrderStatus.fromCode(order.getStatus()).getDesc())
                .submitTime(order.getSubmitTime())
                .finishTime(order.getFinishTime())
                .createTime(order.getCreateTime())
                .build();
    }

    private MatchResponse toMatchResponse(TradeMatch match) {
        return MatchResponse.builder()
                .id(match.getId())
                .matchNo(match.getMatchNo())
                .symbolId(match.getSymbolId())
                .symbolCode(match.getSymbolCode())
                .buyOrderNo(match.getBuyOrderNo())
                .buyUserId(match.getBuyUserId())
                .sellOrderNo(match.getSellOrderNo())
                .sellUserId(match.getSellUserId())
                .price(match.getPrice())
                .quantity(match.getQuantity())
                .amount(match.getAmount())
                .matchTime(match.getMatchTime())
                .build();
    }
}
