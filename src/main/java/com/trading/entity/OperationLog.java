package com.trading.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 操作审计日志实体
 * 记录关键业务操作，便于问题追溯
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_operation_log")
public class OperationLog extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 操作模块 */
    private String module;

    /** 操作类型 */
    private String action;

    /** 操作详情 */
    private String detail;

    /** 请求IP */
    private String ip;

    /** 请求URI */
    private String uri;

    /** 请求方法 */
    private String method;

    /** 链路追踪ID */
    private String traceId;

    /** 操作结果: 1=成功, 0=失败 */
    private Integer result;

    /** 耗时（毫秒） */
    private Long costMs;
}
