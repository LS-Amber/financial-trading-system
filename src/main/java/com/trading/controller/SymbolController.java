package com.trading.controller;

import com.trading.common.result.Result;
import com.trading.dto.request.SymbolRequest;
import com.trading.entity.TradeSymbol;
import com.trading.service.SymbolService;
import com.trading.support.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 交易品种接口
 */
@Tag(name = "交易品种模块", description = "品种查询与管理")
@RestController
@RequestMapping("/symbols")
public class SymbolController {

    private final SymbolService symbolService;

    public SymbolController(SymbolService symbolService) {
        this.symbolService = symbolService;
    }

    @Operation(summary = "查询所有启用品种")
    @GetMapping
    public Result<List<TradeSymbol>> listActive() {
        return Result.success(symbolService.listActiveSymbols());
    }

    @Operation(summary = "查询品种详情")
    @GetMapping("/{id}")
    public Result<TradeSymbol> getById(@PathVariable Long id) {
        return Result.success(symbolService.getById(id));
    }

    @Operation(summary = "创建品种（管理员）")
    @PostMapping
    @AuditLog(module = "SYMBOL", action = "CREATE", description = "创建交易品种")
    public Result<Void> create(@Valid @RequestBody SymbolRequest request) {
        symbolService.createSymbol(request);
        return Result.success();
    }

    @Operation(summary = "更新品种（管理员）")
    @PutMapping("/{id}")
    @AuditLog(module = "SYMBOL", action = "UPDATE", description = "更新交易品种")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SymbolRequest request) {
        symbolService.updateSymbol(id, request);
        return Result.success();
    }

    @Operation(summary = "更新品种状态（管理员）")
    @PutMapping("/{id}/status")
    @AuditLog(module = "SYMBOL", action = "UPDATE_STATUS", description = "更新品种状态")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        symbolService.updateStatus(id, status);
        return Result.success();
    }
}
