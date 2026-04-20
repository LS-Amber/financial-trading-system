package com.trading.task;

import com.trading.entity.TradeSymbol;
import com.trading.service.MarketService;
import com.trading.service.SymbolService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 行情模拟定时任务
 * 每5秒对每个启用品种的价格做小幅随机波动，模拟真实行情变化
 */
@Slf4j
@Component
public class MarketSimulationTask {

    private final MarketService marketService;
    private final SymbolService symbolService;

    public MarketSimulationTask(MarketService marketService, SymbolService symbolService) {
        this.marketService = marketService;
        this.symbolService = symbolService;
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 10000)
    public void simulateQuotes() {
        try {
            List<TradeSymbol> symbols = symbolService.listActiveSymbols();
            for (TradeSymbol symbol : symbols) {
                try {
                    var quote = marketService.getQuote(symbol.getId());
                    if (quote == null) continue;

                    // 随机波动 -0.5% ~ +0.5%
                    double changePct = ThreadLocalRandom.current().nextDouble(-0.005, 0.005);
                    BigDecimal newPrice = quote.getLastPrice()
                            .multiply(BigDecimal.ONE.add(BigDecimal.valueOf(changePct)))
                            .setScale(symbol.getPricePrecision(), RoundingMode.HALF_UP);

                    if (newPrice.compareTo(BigDecimal.ZERO) > 0) {
                        marketService.updateQuote(symbol.getId(), newPrice);
                    }
                } catch (Exception e) {
                    log.debug("模拟行情更新失败 | symbolId={}", symbol.getId());
                }
            }
        } catch (Exception e) {
            log.warn("行情模拟任务执行异常", e);
        }
    }
}
