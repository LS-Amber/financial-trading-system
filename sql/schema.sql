-- ============================================================
-- 金融撮合交易系统 - 数据库初始化脚本
-- 数据库: MySQL 8.0+
-- 字符集: utf8mb4
-- ============================================================

CREATE DATABASE IF NOT EXISTS trading_db DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE trading_db;

-- ============================================================
-- 1. 用户表
-- 索引设计：username 唯一索引（登录查询），phone/email 普通索引
-- ============================================================
DROP TABLE IF EXISTS t_user;
CREATE TABLE t_user (
    id            BIGINT          NOT NULL COMMENT '主键ID（雪花算法）',
    username      VARCHAR(50)     NOT NULL COMMENT '用户名',
    password      VARCHAR(200)    NOT NULL COMMENT '密码哈希（BCrypt）',
    nickname      VARCHAR(50)     DEFAULT NULL COMMENT '昵称',
    email         VARCHAR(100)    DEFAULT NULL COMMENT '邮箱',
    phone         VARCHAR(20)     DEFAULT NULL COMMENT '手机号',
    role          TINYINT         NOT NULL DEFAULT 0 COMMENT '角色: 0=普通用户, 1=管理员',
    status        TINYINT         NOT NULL DEFAULT 1 COMMENT '状态: 1=正常, 0=禁用',
    create_time   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=未删除, 1=已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_phone (phone),
    KEY idx_email (email),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ============================================================
-- 2. 资金账户表
-- 设计说明：
--   - 使用乐观锁（version）防止并发余额更新的脏写问题
--   - balance 为总余额，frozen_amount 为冻结金额
--   - 可用余额 = balance - frozen_amount
-- 索引设计：userId 唯一索引（一对一关系）
-- ============================================================
DROP TABLE IF EXISTS t_account;
CREATE TABLE t_account (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    user_id         BIGINT          NOT NULL COMMENT '用户ID',
    balance         DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '账户余额',
    frozen_amount   DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '冻结金额',
    version         INT             NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='资金账户表';

-- ============================================================
-- 3. 账户流水表
-- 设计说明：只增不改，保证资金变动可追溯
-- 索引设计：userId+createTime 联合索引（用户流水时间线查询）
-- ============================================================
DROP TABLE IF EXISTS t_account_flow;
CREATE TABLE t_account_flow (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    user_id         BIGINT          NOT NULL COMMENT '用户ID',
    account_id      BIGINT          NOT NULL COMMENT '账户ID',
    flow_type       TINYINT         NOT NULL COMMENT '流水类型: 1=充值,2=提现,3=冻结,4=解冻,5=买入扣款,6=卖出入账,7=手续费',
    amount          DECIMAL(20,8)   NOT NULL COMMENT '变动金额',
    balance_before  DECIMAL(20,8)   NOT NULL COMMENT '变动前余额',
    balance_after   DECIMAL(20,8)   NOT NULL COMMENT '变动后余额',
    biz_id          VARCHAR(64)     DEFAULT NULL COMMENT '关联业务ID',
    remark          VARCHAR(200)    DEFAULT NULL COMMENT '备注',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_user_time (user_id, create_time),
    KEY idx_biz_id (biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='账户流水表';

-- ============================================================
-- 4. 交易品种表
-- 索引设计：symbolCode 唯一索引（品种编码查询）
-- ============================================================
DROP TABLE IF EXISTS t_trade_symbol;
CREATE TABLE t_trade_symbol (
    id                  BIGINT          NOT NULL COMMENT '主键ID',
    symbol_code         VARCHAR(30)     NOT NULL COMMENT '品种编码（如 BTC_USDT）',
    symbol_name         VARCHAR(50)     NOT NULL COMMENT '品种名称',
    base_currency       VARCHAR(10)     NOT NULL COMMENT '基础货币',
    quote_currency      VARCHAR(10)     NOT NULL COMMENT '计价货币',
    min_quantity        DECIMAL(20,8)   NOT NULL DEFAULT 0.00010000 COMMENT '最小交易数量',
    max_quantity        DECIMAL(20,8)   NOT NULL DEFAULT 10000.00000000 COMMENT '最大交易数量',
    price_precision     INT             NOT NULL DEFAULT 2 COMMENT '价格精度',
    quantity_precision  INT             NOT NULL DEFAULT 4 COMMENT '数量精度',
    status              TINYINT         NOT NULL DEFAULT 1 COMMENT '状态: 1=启用, 0=停用',
    sort_order          INT             NOT NULL DEFAULT 0 COMMENT '排序权重',
    create_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted             TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_symbol_code (symbol_code),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='交易品种表';

-- ============================================================
-- 5. 行情表
-- 索引设计：symbolId 唯一索引（每个品种一条最新行情）
-- ============================================================
DROP TABLE IF EXISTS t_market_quote;
CREATE TABLE t_market_quote (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    symbol_id       BIGINT          NOT NULL COMMENT '品种ID',
    symbol_code     VARCHAR(30)     NOT NULL COMMENT '品种编码',
    last_price      DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '最新价格',
    bid_price       DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '买一价',
    ask_price       DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '卖一价',
    high_price      DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '24h最高价',
    low_price       DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '24h最低价',
    volume          DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '24h成交量',
    change_percent  DECIMAL(10,4)   NOT NULL DEFAULT 0.0000 COMMENT '24h涨跌幅(%)',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_symbol_id (symbol_id),
    KEY idx_symbol_code (symbol_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='行情表';

-- ============================================================
-- 6. 交易订单表
-- 设计说明：
--   - order_no 使用雪花算法生成，不依赖自增ID
--   - 状态字段 status 驱动订单生命周期
--   - idempotent_key 用于防重复提交
-- 索引设计：
--   - orderNo 唯一索引（订单号查询）
--   - userId+createTime 联合索引（用户订单列表）
--   - symbolId+status 联合索引（撮合引擎查询待撮合订单）
-- ============================================================
DROP TABLE IF EXISTS t_trade_order;
CREATE TABLE t_trade_order (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    order_no        VARCHAR(64)     NOT NULL COMMENT '订单号（雪花算法）',
    user_id         BIGINT          NOT NULL COMMENT '用户ID',
    symbol_id       BIGINT          NOT NULL COMMENT '品种ID',
    symbol_code     VARCHAR(30)     NOT NULL COMMENT '品种编码',
    side            TINYINT         NOT NULL COMMENT '方向: 1=买入, 2=卖出',
    price           DECIMAL(20,8)   NOT NULL COMMENT '委托价格',
    quantity        DECIMAL(20,8)   NOT NULL COMMENT '委托数量',
    filled_quantity DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '已成交数量',
    filled_amount   DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '已成交金额',
    status          TINYINT         NOT NULL DEFAULT 0 COMMENT '订单状态: 0=待提交,1=已提交,2=部分成交,3=全部成交,4=已取消,5=失败',
    frozen_amount   DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '冻结金额',
    idempotent_key  VARCHAR(64)     DEFAULT NULL COMMENT '幂等Key',
    submit_time     DATETIME        DEFAULT NULL COMMENT '提交时间',
    finish_time     DATETIME        DEFAULT NULL COMMENT '完成时间',
    remark          VARCHAR(200)    DEFAULT NULL COMMENT '备注',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_user_time (user_id, create_time),
    KEY idx_symbol_status (symbol_id, status),
    KEY idx_idempotent (idempotent_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='交易订单表';

-- ============================================================
-- 7. 成交记录表
-- 索引设计：买卖双方订单号索引（通过订单查成交）
-- ============================================================
DROP TABLE IF EXISTS t_trade_match;
CREATE TABLE t_trade_match (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    match_no        VARCHAR(64)     NOT NULL COMMENT '成交编号',
    symbol_id       BIGINT          NOT NULL COMMENT '品种ID',
    symbol_code     VARCHAR(30)     NOT NULL COMMENT '品种编码',
    buy_order_no    VARCHAR(64)     NOT NULL COMMENT '买方订单号',
    buy_user_id     BIGINT          NOT NULL COMMENT '买方用户ID',
    sell_order_no   VARCHAR(64)     NOT NULL COMMENT '卖方订单号',
    sell_user_id    BIGINT          NOT NULL COMMENT '卖方用户ID',
    price           DECIMAL(20,8)   NOT NULL COMMENT '成交价格',
    quantity        DECIMAL(20,8)   NOT NULL COMMENT '成交数量',
    amount          DECIMAL(20,8)   NOT NULL COMMENT '成交金额',
    match_time      DATETIME        NOT NULL COMMENT '成交时间',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_match_no (match_no),
    KEY idx_buy_order (buy_order_no),
    KEY idx_sell_order (sell_order_no),
    KEY idx_buy_user (buy_user_id, match_time),
    KEY idx_sell_user (sell_user_id, match_time),
    KEY idx_symbol_time (symbol_id, match_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='成交记录表';

-- ============================================================
-- 8. 持仓表
-- 设计说明：用户+品种 唯一约束，乐观锁保护并发更新
-- ============================================================
DROP TABLE IF EXISTS t_position;
CREATE TABLE t_position (
    id                  BIGINT          NOT NULL COMMENT '主键ID',
    user_id             BIGINT          NOT NULL COMMENT '用户ID',
    symbol_id           BIGINT          NOT NULL COMMENT '品种ID',
    symbol_code         VARCHAR(30)     NOT NULL COMMENT '品种编码',
    quantity            DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '持仓数量',
    available_quantity  DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '可用数量',
    frozen_quantity     DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '冻结数量',
    avg_cost            DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '平均持仓成本',
    total_cost          DECIMAL(20,8)   NOT NULL DEFAULT 0.00000000 COMMENT '累计买入金额',
    version             INT             NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted             TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_symbol (user_id, symbol_id),
    KEY idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='持仓表';

-- ============================================================
-- 9. 风控规则表
-- ============================================================
DROP TABLE IF EXISTS t_risk_rule;
CREATE TABLE t_risk_rule (
    id              BIGINT          NOT NULL COMMENT '主键ID',
    rule_code       VARCHAR(50)     NOT NULL COMMENT '规则编码',
    rule_name       VARCHAR(100)    NOT NULL COMMENT '规则名称',
    rule_type       VARCHAR(30)     NOT NULL COMMENT '规则类型',
    threshold       DECIMAL(20,8)   DEFAULT NULL COMMENT '阈值',
    status          TINYINT         NOT NULL DEFAULT 1 COMMENT '状态: 1=启用, 0=停用',
    description     VARCHAR(500)    DEFAULT NULL COMMENT '描述',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_code (rule_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='风控规则表';

-- ============================================================
-- 10. 操作审计日志表
-- 设计说明：不做逻辑删除，只增不改
-- ============================================================
DROP TABLE IF EXISTS t_operation_log;
CREATE TABLE t_operation_log (
    id          BIGINT          NOT NULL COMMENT '主键ID',
    user_id     BIGINT          DEFAULT NULL COMMENT '用户ID',
    module      VARCHAR(50)     DEFAULT NULL COMMENT '操作模块',
    action      VARCHAR(50)     DEFAULT NULL COMMENT '操作类型',
    detail      VARCHAR(1000)   DEFAULT NULL COMMENT '操作详情',
    ip          VARCHAR(50)     DEFAULT NULL COMMENT '请求IP',
    uri         VARCHAR(200)    DEFAULT NULL COMMENT '请求URI',
    method      VARCHAR(10)     DEFAULT NULL COMMENT '请求方法',
    trace_id    VARCHAR(50)     DEFAULT NULL COMMENT '链路追踪ID',
    result      TINYINT         DEFAULT 1 COMMENT '操作结果: 1=成功, 0=失败',
    cost_ms     BIGINT          DEFAULT NULL COMMENT '耗时(ms)',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_module (module),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作审计日志表';
