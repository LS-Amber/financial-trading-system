package com.trading.controller;

import com.trading.common.result.Result;
import com.trading.dto.response.QuoteResponse;
import com.trading.service.MarketService;
import com.trading.support.RateLimit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * 行情接口
 */
@Tag(name = "行情模块", description = "行情查询、热门品种")
@RestController
@RequestMapping("/market")
public class MarketController {

    private final MarketService marketService;

    public MarketController(MarketService marketService) {
        this.marketService = marketService;
    }

    @Operation(summary = "查询品种行情")
    @GetMapping("/quotes/{symbolId}")
    public Result<QuoteResponse> getQuote(@PathVariable Long symbolId) {
        return Result.success(marketService.getQuote(symbolId));
    }

    @Operation(summary = "查询所有品种行情")
    @GetMapping("/quotes")
    public Result<List<QuoteResponse>> getAllQuotes() {
        return Result.success(marketService.getAllQuotes());
    }

    @Operation(summary = "查询热门品种行情")
    @GetMapping("/hot")
    public Result<List<QuoteResponse>> getHotQuotes() {
        return Result.success(marketService.getHotQuotes());
    }

    @Operation(summary = "更新行情（管理员）")
    @PutMapping("/quotes/{symbolId}")
    public Result<Void> updateQuote(@PathVariable Long symbolId, @RequestParam BigDecimal price) {
        marketService.updateQuote(symbolId, price);
        return Result.success();
    }
}
