package com.trading.risk;

import com.trading.common.enums.OrderSide;
import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.dto.request.OrderCreateRequest;
import com.trading.entity.Account;
import com.trading.entity.Position;
import com.trading.entity.TradeSymbol;
import com.trading.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 风控校验器
 *
 * 设计思路：
 * - 独立模块化，不与 Service 层耦合
 * - 每个校验规则是独立方法，便于扩展和测试
 * - 校验失败直接抛出带有具体风控码的异常
 *
 * 风控校验链：
 * 1. 用户状态校验
 * 2. 品种状态校验
 * 3. 数量范围校验
 * 4. 金额限额校验
 * 5. 余额/持仓充足性校验
 */
@Slf4j
@Component
public class RiskChecker {

    @Value("${trading.risk.max-single-order-amount:1000000}")
    private BigDecimal maxSingleOrderAmount;

    @Value("${trading.risk.max-single-order-quantity:10000}")
    private BigDecimal maxSingleOrderQuantity;

    @Value("${trading.risk.min-order-quantity:0.0001}")
    private BigDecimal minOrderQuantity;

    /**
     * 完整风控校验（下单前调用）
     */
    public void checkOrder(OrderCreateRequest request, User user, TradeSymbol symbol,
                           Account account, Position position) {
        checkUserStatus(user);
        checkSymbolStatus(symbol);
        checkQuantityRange(request, symbol);
        checkAmountLimit(request);
        checkBalanceOrPosition(request, account, position);

        log.info("风控校验通过 | userId={} | symbol={} | side={} | price={} | qty={}",
                user.getId(), symbol.getSymbolCode(), request.getSide(),
                request.getPrice(), request.getQuantity());
    }

    /**
     * 校验用户状态
     */
    public void checkUserStatus(User user) {
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        if (user.getStatus() == 0) {
            throw new BusinessException(ResultCode.RISK_USER_DISABLED, "风控：用户已被禁用，无法下单");
        }
    }

    /**
     * 校验品种状态
     */
    public void checkSymbolStatus(TradeSymbol symbol) {
        if (symbol == null) {
            throw new BusinessException(ResultCode.SYMBOL_NOT_FOUND);
        }
        if (symbol.getStatus() == 0) {
            throw new BusinessException(ResultCode.RISK_SYMBOL_DISABLED,
                    "风控：品种[" + symbol.getSymbolCode() + "]已停用");
        }
    }

    /**
     * 校验数量范围
     */
    public void checkQuantityRange(OrderCreateRequest request, TradeSymbol symbol) {
        BigDecimal qty = request.getQuantity();

        if (qty.compareTo(minOrderQuantity) < 0) {
            throw new BusinessException(ResultCode.ORDER_QUANTITY_INVALID,
                    "下单数量不能小于 " + minOrderQuantity);
        }
        if (qty.compareTo(maxSingleOrderQuantity) > 0) {
            throw new BusinessException(ResultCode.ORDER_QUANTITY_INVALID,
                    "下单数量不能超过 " + maxSingleOrderQuantity);
        }
        if (symbol.getMinQuantity() != null && qty.compareTo(symbol.getMinQuantity()) < 0) {
            throw new BusinessException(ResultCode.ORDER_QUANTITY_INVALID,
                    "下单数量不能小于品种最小数量 " + symbol.getMinQuantity());
        }
        if (symbol.getMaxQuantity() != null && qty.compareTo(symbol.getMaxQuantity()) > 0) {
            throw new BusinessException(ResultCode.ORDER_QUANTITY_INVALID,
                    "下单数量不能超过品种最大数量 " + symbol.getMaxQuantity());
        }
    }

    /**
     * 校验金额限额
     */
    public void checkAmountLimit(OrderCreateRequest request) {
        BigDecimal orderAmount = request.getPrice().multiply(request.getQuantity());
        if (orderAmount.compareTo(maxSingleOrderAmount) > 0) {
            throw new BusinessException(ResultCode.RISK_AMOUNT_EXCEED,
                    "风控：订单金额 " + orderAmount + " 超过单笔限额 " + maxSingleOrderAmount);
        }
    }

    /**
     * 校验余额（买单）或持仓（卖单）是否充足
     */
    public void checkBalanceOrPosition(OrderCreateRequest request, Account account, Position position) {
        BigDecimal orderAmount = request.getPrice().multiply(request.getQuantity());

        if (request.getSide() == OrderSide.BUY.getCode()) {
            // 买单：校验可用余额
            if (account == null) {
                throw new BusinessException(ResultCode.ACCOUNT_NOT_FOUND);
            }
            BigDecimal available = account.getAvailableBalance();
            if (available.compareTo(orderAmount) < 0) {
                throw new BusinessException(ResultCode.RISK_BALANCE_NOT_ENOUGH,
                        "风控：可用余额 " + available + " 不足，需要 " + orderAmount);
            }
        } else if (request.getSide() == OrderSide.SELL.getCode()) {
            // 卖单：校验可用持仓
            if (position == null || position.getAvailableQuantity().compareTo(request.getQuantity()) < 0) {
                BigDecimal available = position != null ? position.getAvailableQuantity() : BigDecimal.ZERO;
                throw new BusinessException(ResultCode.POSITION_NOT_ENOUGH,
                        "风控：可用持仓 " + available + " 不足，需要 " + request.getQuantity());
            }
        }
    }
}
