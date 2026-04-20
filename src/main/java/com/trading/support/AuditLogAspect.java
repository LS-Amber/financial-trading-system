package com.trading.support;

import com.trading.common.util.TraceIdUtil;
import com.trading.entity.OperationLog;
import com.trading.mapper.OperationLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 审计日志切面
 * 自动采集接口调用信息，异步写入审计日志表
 *
 * 设计思路：
 * - 使用 AOP 统一拦截，避免业务代码侵入
 * - 异步写入，不影响主流程性能
 * - 记录 traceId 便于链路追踪
 */
@Slf4j
@Aspect
@Component
public class AuditLogAspect {

    private final OperationLogMapper operationLogMapper;

    public AuditLogAspect(OperationLogMapper operationLogMapper) {
        this.operationLogMapper = operationLogMapper;
    }

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = true;
        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            success = false;
            throw e;
        } finally {
            long costMs = System.currentTimeMillis() - start;
            saveLogAsync(auditLog, success, costMs);
        }
    }

    @Async("asyncExecutor")
    public void saveLogAsync(AuditLog auditLog, boolean success, long costMs) {
        try {
            OperationLog logEntity = new OperationLog();
            logEntity.setUserId(UserContext.getUserId());
            logEntity.setModule(auditLog.module());
            logEntity.setAction(auditLog.action());
            logEntity.setDetail(auditLog.description());
            logEntity.setTraceId(TraceIdUtil.get());
            logEntity.setResult(success ? 1 : 0);
            logEntity.setCostMs(costMs);

            // 尝试获取请求信息
            try {
                ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                if (attrs != null) {
                    HttpServletRequest request = attrs.getRequest();
                    logEntity.setIp(getClientIp(request));
                    logEntity.setUri(request.getRequestURI());
                    logEntity.setMethod(request.getMethod());
                }
            } catch (Exception ignored) {
                // 异步线程可能获取不到 RequestContext
            }

            logEntity.setCreateTime(LocalDateTime.now());
            logEntity.setUpdateTime(LocalDateTime.now());
            logEntity.setDeleted(0);
            operationLogMapper.insert(logEntity);
        } catch (Exception e) {
            log.error("审计日志写入失败", e);
        }
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // 多代理取第一个
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
