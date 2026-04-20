package com.trading.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.common.result.Result;
import com.trading.dto.request.OrderCreateRequest;
import com.trading.dto.response.MatchResponse;
import com.trading.dto.response.OrderResponse;
import com.trading.service.OrderService;
import com.trading.support.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * 订单接口
 */
@Tag(name = "订单模块", description = "下单、查单、撤单")
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "创建订单（下单）")
    @PostMapping
    @Idempotent(prefix = "order", key = "#request.clientOrderId != null ? #request.clientOrderId : #userId", expireSeconds = 5)
    @RateLimit(prefix = "order", maxRequests = 10, windowSeconds = 1)
    @AuditLog(module = "ORDER", action = "CREATE", description = "创建订单")
    public Result<OrderResponse> createOrder(@Valid @RequestBody OrderCreateRequest request) {
        Long userId = UserContext.getUserId();
        return Result.success(orderService.createOrder(userId, request));
    }

    @Operation(summary = "取消订单")
    @PutMapping("/{orderNo}/cancel")
    @AuditLog(module = "ORDER", action = "CANCEL", description = "取消订单")
    public Result<Void> cancelOrder(@PathVariable String orderNo) {
        orderService.cancelOrder(UserContext.getUserId(), orderNo);
        return Result.success();
    }

    @Operation(summary = "查询订单详情")
    @GetMapping("/{orderNo}")
    public Result<OrderResponse> getOrder(@PathVariable String orderNo) {
        return Result.success(orderService.getOrder(UserContext.getUserId(), orderNo));
    }

    @Operation(summary = "查询用户订单列表")
    @GetMapping
    public Result<Page<OrderResponse>> getUserOrders(
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(orderService.getUserOrders(UserContext.getUserId(), status, page, size));
    }

    @Operation(summary = "查询用户成交记录")
    @GetMapping("/matches")
    public Result<Page<MatchResponse>> getUserMatches(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(orderService.getUserMatches(UserContext.getUserId(), page, size));
    }
}
