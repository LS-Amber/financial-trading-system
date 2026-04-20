package com.trading.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.Result;
import com.trading.common.result.ResultCode;
import com.trading.dto.response.UserResponse;
import com.trading.common.enums.UserRole;
import com.trading.entity.TradeOrder;
import com.trading.entity.TradeMatch;
import com.trading.entity.User;
import com.trading.mapper.TradeMatchMapper;
import com.trading.mapper.TradeOrderMapper;
import com.trading.mapper.UserMapper;
import com.trading.support.AuditLog;
import com.trading.support.UserContext;
import com.trading.task.MatchResultProcessor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理后台接口
 * 仅管理员可访问
 */
@Tag(name = "管理后台", description = "用户管理、数据查询、系统监控")
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final UserMapper userMapper;
    private final TradeOrderMapper orderMapper;
    private final TradeMatchMapper matchMapper;
    private final MatchResultProcessor matchResultProcessor;

    public AdminController(UserMapper userMapper, TradeOrderMapper orderMapper,
                           TradeMatchMapper matchMapper, MatchResultProcessor matchResultProcessor) {
        this.userMapper = userMapper;
        this.orderMapper = orderMapper;
        this.matchMapper = matchMapper;
        this.matchResultProcessor = matchResultProcessor;
    }

    private void checkAdmin() {
        if (!UserContext.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
    }

    @Operation(summary = "查询用户列表")
    @GetMapping("/users")
    public Result<Page<UserResponse>> listUsers(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        checkAdmin();
        Page<User> userPage = userMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<User>().orderByDesc(User::getCreateTime));

        Page<UserResponse> responsePage = new Page<>(userPage.getCurrent(), userPage.getSize(), userPage.getTotal());
        responsePage.setRecords(userPage.getRecords().stream()
                .map(u -> UserResponse.builder()
                        .id(u.getId())
                        .username(u.getUsername())
                        .nickname(u.getNickname())
                        .email(u.getEmail())
                        .phone(u.getPhone())
                        .role(u.getRole())
                        .roleDesc(UserRole.fromCode(u.getRole()).getDesc())
                        .status(u.getStatus())
                        .createTime(u.getCreateTime())
                        .build())
                .collect(Collectors.toList()));
        return Result.success(responsePage);
    }

    @Operation(summary = "查询所有订单")
    @GetMapping("/orders")
    public Result<Page<TradeOrder>> listOrders(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        checkAdmin();
        return Result.success(orderMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<TradeOrder>().orderByDesc(TradeOrder::getCreateTime)));
    }

    @Operation(summary = "查询所有成交记录")
    @GetMapping("/matches")
    public Result<Page<TradeMatch>> listMatches(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        checkAdmin();
        return Result.success(matchMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<TradeMatch>().orderByDesc(TradeMatch::getMatchTime)));
    }

    @Operation(summary = "系统监控信息")
    @GetMapping("/monitor")
    public Result<Map<String, Object>> monitor() {
        checkAdmin();
        Map<String, Object> info = new HashMap<>();
        info.put("matchCount", matchResultProcessor.getMatchCount());
        info.put("queueSize", matchResultProcessor.getQueueSize());
        info.put("totalUsers", userMapper.selectCount(null));
        info.put("totalOrders", orderMapper.selectCount(null));
        info.put("totalMatches", matchMapper.selectCount(null));
        return Result.success(info);
    }
}
