package com.trading.controller;

import com.trading.common.result.Result;
import com.trading.dto.response.PositionResponse;
import com.trading.service.PositionService;
import com.trading.support.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 持仓接口
 */
@Tag(name = "持仓模块", description = "持仓查询")
@RestController
@RequestMapping("/positions")
public class PositionController {

    private final PositionService positionService;

    public PositionController(PositionService positionService) {
        this.positionService = positionService;
    }

    @Operation(summary = "查询所有持仓")
    @GetMapping
    public Result<List<PositionResponse>> getUserPositions() {
        return Result.success(positionService.getUserPositions(UserContext.getUserId()));
    }

    @Operation(summary = "查询单个品种持仓")
    @GetMapping("/{symbolId}")
    public Result<PositionResponse> getPosition(@PathVariable Long symbolId) {
        return Result.success(positionService.getPosition(UserContext.getUserId(), symbolId));
    }
}
