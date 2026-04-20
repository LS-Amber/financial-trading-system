package com.trading.support;

import com.trading.common.exception.BusinessException;
import com.trading.common.result.ResultCode;
import com.trading.common.util.RedisKeyConstants;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 幂等切面
 *
 * 实现原理：
 * 1. 从注解中获取幂等Key前缀和SpEL表达式
 * 2. 解析SpEL拿到具体的幂等值
 * 3. 使用 Redis SETNX 原子操作抢占幂等锁
 * 4. 抢占失败则抛出重复请求异常
 * 5. 请求结束后幂等Key自然过期（不主动删除，保证时间窗口内的幂等）
 *
 * 面试要点：为什么不用完成后删除Key？
 * -> 因为幂等的语义是"一段时间内重复请求返回相同结果"，过早删除Key会导致窗口期内重复请求再次执行
 */
@Slf4j
@Aspect
@Component
public class IdempotentAspect {

    private final StringRedisTemplate redisTemplate;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    public IdempotentAspect(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        String idempotentKey = buildKey(joinPoint, idempotent);

        // SETNX 原子抢占
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(idempotentKey, "1", idempotent.expireSeconds(), TimeUnit.SECONDS);

        if (Boolean.FALSE.equals(acquired)) {
            log.warn("幂等拦截 | key={} | msg={}", idempotentKey, idempotent.message());
            throw new BusinessException(ResultCode.DUPLICATE_REQUEST, idempotent.message());
        }

        log.debug("幂等通过 | key={} | expire={}s", idempotentKey, idempotent.expireSeconds());
        return joinPoint.proceed();
    }

    /**
     * 构建幂等Key
     */
    private String buildKey(ProceedingJoinPoint joinPoint, Idempotent idempotent) {
        String prefix = idempotent.prefix();
        String keyExpression = idempotent.key();

        String uniqueValue;
        if (keyExpression.isEmpty()) {
            // 没有指定SpEL，用userId + 方法名作为默认Key
            Long userId = UserContext.getUserId();
            String methodName = joinPoint.getSignature().getName();
            uniqueValue = userId + ":" + methodName;
        } else {
            // 解析SpEL表达式
            uniqueValue = parseSpEL(joinPoint, keyExpression);
        }

        return RedisKeyConstants.idempotentKey(prefix, uniqueValue);
    }

    /**
     * 解析SpEL表达式
     */
    private String parseSpEL(ProceedingJoinPoint joinPoint, String expression) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Object[] args = joinPoint.getArgs();
        String[] paramNames = nameDiscoverer.getParameterNames(method);

        EvaluationContext context = new StandardEvaluationContext();
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                context.setVariable(paramNames[i], args[i]);
            }
        }
        // 注入当前userId
        context.setVariable("userId", UserContext.getUserId());

        Object value = parser.parseExpression(expression).getValue(context);
        return value != null ? value.toString() : "null";
    }
}
