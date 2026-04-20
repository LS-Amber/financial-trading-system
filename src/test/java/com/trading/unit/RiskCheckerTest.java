package com.trading.unit;

import com.trading.common.enums.OrderSide;
import com.trading.common.exception.BusinessException;
import com.trading.dto.request.OrderCreateRequest;
import com.trading.entity.Account;
import com.trading.entity.Position;
import com.trading.entity.TradeSymbol;
import com.trading.entity.User;
import com.trading.risk.RiskChecker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 风控校验器单元测试
 *
 * 测试每个独立风控规则的正确性
 */
@DisplayName("风控校验器单元测试")
class RiskCheckerTest {

    private RiskChecker riskChecker;

    @BeforeEach
    void setUp() {
        riskChecker = new RiskChecker();
        ReflectionTestUtils.setField(riskChecker, "maxSingleOrderAmount", new BigDecimal("1000000"));
        ReflectionTestUtils.setField(riskChecker, "maxSingleOrderQuantity", new BigDecimal("10000"));
        ReflectionTestUtils.setField(riskChecker, "minOrderQuantity", new BigDecimal("0.0001"));
    }

    @Test
    @DisplayName("用户被禁用时应拦截")
    void shouldReject_whenUserDisabled() {
        User user = new User();
        user.setStatus(0);

        assertThrows(BusinessException.class,
                () -> riskChecker.checkUserStatus(user),
                "禁用用户应被风控拦截");
    }

    @Test
    @DisplayName("正常用户应通过")
    void shouldPass_whenUserActive() {
        User user = new User();
        user.setStatus(1);
        assertDoesNotThrow(() -> riskChecker.checkUserStatus(user));
    }

    @Test
    @DisplayName("品种停用时应拦截")
    void shouldReject_whenSymbolDisabled() {
        TradeSymbol symbol = new TradeSymbol();
        symbol.setStatus(0);
        symbol.setSymbolCode("BTC_USDT");

        assertThrows(BusinessException.class,
                () -> riskChecker.checkSymbolStatus(symbol));
    }

    @Test
    @DisplayName("数量低于最小值时应拦截")
    void shouldReject_whenQuantityTooSmall() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setQuantity(new BigDecimal("0.00001")); // 小于 0.0001

        TradeSymbol symbol = new TradeSymbol();
        symbol.setMinQuantity(new BigDecimal("0.0001"));
        symbol.setMaxQuantity(new BigDecimal("10000"));

        assertThrows(BusinessException.class,
                () -> riskChecker.checkQuantityRange(request, symbol));
    }

    @Test
    @DisplayName("数量超过最大值时应拦截")
    void shouldReject_whenQuantityTooLarge() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setQuantity(new BigDecimal("20000")); // 超过 10000

        TradeSymbol symbol = new TradeSymbol();
        symbol.setMinQuantity(new BigDecimal("0.0001"));
        symbol.setMaxQuantity(new BigDecimal("10000"));

        assertThrows(BusinessException.class,
                () -> riskChecker.checkQuantityRange(request, symbol));
    }

    @Test
    @DisplayName("订单金额超过限额时应拦截")
    void shouldReject_whenAmountExceedsLimit() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setPrice(new BigDecimal("100000"));
        request.setQuantity(new BigDecimal("20")); // 100000 * 20 = 2000000 > 1000000

        assertThrows(BusinessException.class,
                () -> riskChecker.checkAmountLimit(request));
    }

    @Test
    @DisplayName("正常金额应通过")
    void shouldPass_whenAmountWithinLimit() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setPrice(new BigDecimal("100"));
        request.setQuantity(new BigDecimal("10")); // 100 * 10 = 1000

        assertDoesNotThrow(() -> riskChecker.checkAmountLimit(request));
    }

    @Test
    @DisplayName("买单余额不足时应拦截")
    void shouldReject_whenBalanceInsufficient_forBuy() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setSide(OrderSide.BUY.getCode());
        request.setPrice(new BigDecimal("100"));
        request.setQuantity(new BigDecimal("100")); // 需要 10000

        Account account = new Account();
        account.setBalance(new BigDecimal("5000"));
        account.setFrozenAmount(BigDecimal.ZERO);

        assertThrows(BusinessException.class,
                () -> riskChecker.checkBalanceOrPosition(request, account, null));
    }

    @Test
    @DisplayName("卖单持仓不足时应拦截")
    void shouldReject_whenPositionInsufficient_forSell() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setSide(OrderSide.SELL.getCode());
        request.setPrice(new BigDecimal("100"));
        request.setQuantity(new BigDecimal("10"));

        Position position = new Position();
        position.setAvailableQuantity(new BigDecimal("5")); // 只有5个

        assertThrows(BusinessException.class,
                () -> riskChecker.checkBalanceOrPosition(request, null, position));
    }

    @Test
    @DisplayName("完整风控校验应全部通过")
    void shouldPass_fullCheck() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setSide(OrderSide.BUY.getCode());
        request.setPrice(new BigDecimal("100"));
        request.setQuantity(new BigDecimal("1"));

        User user = new User();
        user.setId(1L);
        user.setStatus(1);

        TradeSymbol symbol = new TradeSymbol();
        symbol.setSymbolCode("BTC_USDT");
        symbol.setStatus(1);
        symbol.setMinQuantity(new BigDecimal("0.0001"));
        symbol.setMaxQuantity(new BigDecimal("10000"));

        Account account = new Account();
        account.setBalance(new BigDecimal("10000"));
        account.setFrozenAmount(BigDecimal.ZERO);

        assertDoesNotThrow(() ->
                riskChecker.checkOrder(request, user, symbol, account, null));
    }
}
