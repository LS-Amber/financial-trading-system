package com.trading.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.dto.request.OrderCreateRequest;
import com.trading.dto.response.MatchResponse;
import com.trading.dto.response.OrderResponse;

import java.util.List;

/**
 * 订单服务接口
 */
public interface OrderService {

    /**
     * 创建订单
     */
    OrderResponse createOrder(Long userId, OrderCreateRequest request);

    /**
     * 取消订单
     */
    void cancelOrder(Long userId, String orderNo);

    /**
     * 查询订单详情
     */
    OrderResponse getOrder(Long userId, String orderNo);

    /**
     * 查询用户订单列表
     */
    Page<OrderResponse> getUserOrders(Long userId, Integer status, int page, int size);

    /**
     * 查询用户成交记录
     */
    Page<MatchResponse> getUserMatches(Long userId, int page, int size);
}
