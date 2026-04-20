package com.trading.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.trading.common.result.Result;
import com.trading.dto.request.DepositRequest;
import com.trading.dto.response.AccountResponse;
import com.trading.entity.AccountFlow;
import com.trading.service.AccountService;
import com.trading.support.AuditLog;
import com.trading.support.Idempotent;
import com.trading.support.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * 账户接口
 */
@Tag(name = "账户模块", description = "账户查询、充值、流水")
@RestController
@RequestMapping("/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @Operation(summary = "查询账户信息")
    @GetMapping("/info")
    public Result<AccountResponse> getAccountInfo() {
        return Result.success(accountService.getAccountInfo(UserContext.getUserId()));
    }

    @Operation(summary = "模拟充值")
    @PostMapping("/deposit")
    @Idempotent(prefix = "deposit", key = "#userId + ':' + #request.amount", expireSeconds = 10)
    @AuditLog(module = "ACCOUNT", action = "DEPOSIT", description = "模拟充值")
    public Result<Void> deposit(@Valid @RequestBody DepositRequest request) {
        accountService.deposit(UserContext.getUserId(), request.getAmount());
        return Result.success();
    }

    @Operation(summary = "查询资金流水")
    @GetMapping("/flows")
    public Result<Page<AccountFlow>> getFlows(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(accountService.getFlowList(UserContext.getUserId(), page, size));
    }
}
