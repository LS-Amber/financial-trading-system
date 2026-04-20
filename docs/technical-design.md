# 技术设计文档

## 1. 项目概述

### 1.1 背景
本项目是一个简化的金融撮合交易系统，定位为实习/校招简历项目，旨在体现 Java 后端工程化能力。

### 1.2 核心亮点
- 撮合引擎：内存订单簿 + 异步落库
- JUC 并发：线程池、阻塞队列、原子类、读写锁、信号量
- 双层缓存：本地 + Redis，含降级机制
- 乐观锁：账户/持仓并发更新保护
- 稳定性：幂等、限流、降级、审计
- 专业测试：单元/集成/并发/性能四层覆盖

## 2. 技术选型

| 技术              | 选型理由                                                                 |
|-------------------|-------------------------------------------------------------------------|
| Spring Boot 3.2   | 主流框架，Java 17+ 支持，生态成熟                                         |
| MySQL 8.0         | 金融系统对事务 ACID 要求高，关系型数据库最合适                               |
| Redis 7           | 行情热点数据缓存、幂等控制、限流计数器，读写性能极高                          |
| MyBatis-Plus      | 简化 CRUD、内置分页和乐观锁插件，比原生 MyBatis 开发效率高                   |
| JUC               | 金融系统天然高并发，JUC 是 Java 并发的核心，面试高频考点                      |
| JUnit 5           | 现代化测试框架，参数化测试、嵌套测试支持好                                   |

## 3. 系统架构

```
┌─────────────────────────────────────────────────────────────┐
│                       Controller 层                          │
│  AuthController │ OrderController │ MarketController │ ...   │
├─────────────────────────────────────────────────────────────┤
│                  Support 层（AOP 切面）                       │
│  AuthInterceptor │ IdempotentAspect │ RateLimitAspect │ ... │
├─────────────────────────────────────────────────────────────┤
│                       Service 层                             │
│  AuthService │ OrderService │ AccountService │ PositionSvc   │
├────────────────┬──────────────────┬──────────────────────────┤
│   Risk 风控    │   Match 撮合     │     Cache 缓存            │
│  RiskChecker   │  MatchEngine     │  SymbolCacheManager      │
│                │  MatchProcessor  │  MarketCacheManager      │
├────────────────┴──────────────────┴──────────────────────────┤
│                       Mapper 层                              │
│  UserMapper │ AccountMapper │ OrderMapper │ MatchMapper │... │
├─────────────────────────────────────────────────────────────┤
│            MySQL 8.0              │         Redis 7          │
└───────────────────────────────────┴──────────────────────────┘
```

## 4. 核心业务流程

### 4.1 用户下单流程

```
用户请求 -> AuthInterceptor(鉴权) -> IdempotentAspect(幂等) -> RateLimitAspect(限流)
  -> OrderController.createOrder()
    -> RiskChecker.checkOrder()          [风控校验]
    -> AccountService.freezeBalance()     [冻结资金/持仓]
    -> TradeOrderMapper.insert()          [订单落库]
    -> MatchResultProcessor.submitMatchTask()  [异步提交撮合]
      -> BlockingQueue.offer()            [入队]
```

### 4.2 撮合流程

```
MatchResultProcessor 消费线程（单线程循环）:
  BlockingQueue.poll() -> MatchEngine.submitOrder()
    -> OrderBook.match()
      -> 价格匹配 -> 计算成交量 -> 生成 MatchResult
    -> CompletableFuture.runAsync() [异步落库]
      -> TradeMatchMapper.insert()         [成交记录]
      -> TradeOrderMapper.update()         [更新订单状态]
      -> AccountService.deductFrozen()     [买方扣款]
      -> PositionService.addPosition()     [买方加仓]
      -> PositionService.reducePosition()  [卖方减仓]
      -> AccountService.addBalance()       [卖方入账]
```

### 4.3 缓存读写流程

```
读：请求 -> 本地缓存(ConcurrentHashMap) -> Redis -> 数据库 -> 回填缓存
写：更新数据库 -> 删除缓存（Cache-Aside 模式）
```

## 5. 数据库设计

### 5.1 核心表

| 表名             | 用途         | 关键索引                          |
|-----------------|-------------|----------------------------------|
| t_user          | 用户         | uk_username                      |
| t_account       | 资金账户     | uk_user_id + version (乐观锁)    |
| t_account_flow  | 资金流水     | idx_user_time, idx_biz_id        |
| t_trade_symbol  | 交易品种     | uk_symbol_code                   |
| t_market_quote  | 行情         | uk_symbol_id                     |
| t_trade_order   | 订单         | uk_order_no, idx_user_time, idx_symbol_status |
| t_trade_match   | 成交记录     | uk_match_no, idx_buy/sell_order  |
| t_position      | 持仓         | uk_user_symbol + version         |
| t_risk_rule     | 风控规则     | uk_rule_code                     |
| t_operation_log | 审计日志     | idx_user_id, idx_create_time     |

### 5.2 乐观锁使用场景

- **t_account.version**：并发扣款/充值时防止脏写
- **t_position.version**：并发增减持仓时防止脏写
- 冲突处理：最多重试 3 次，超过后抛异常

### 5.3 事务设计

- 注册事务：创建用户 + 创建账户（同一事务）
- 下单事务：风控 + 冻结 + 创建订单（同一事务）
- 成交落库：成交记录 + 更新订单 + 扣款/入账 + 持仓变更（各自独立事务，失败可补偿）

## 6. 缓存设计

### 6.1 缓存场景

| 缓存项       | Key 模式                     | TTL   | 策略             |
|-------------|------------------------------|-------|-----------------|
| 行情价格     | trading:quote:{symbolId}     | 5秒   | 双层缓存(本地+Redis) |
| 品种列表     | trading:symbols:active       | 5分钟  | Cache-Aside     |
| 品种详情     | trading:symbol:{symbolId}    | 5分钟  | Cache-Aside     |
| 幂等Key      | trading:idempotent:*         | 30分钟 | SETNX           |
| 限流计数     | trading:ratelimit:*          | 1秒   | INCR + EXPIRE   |

### 6.2 防护措施

- **穿透防护**：空结果缓存短时间（30秒）
- **击穿防护**：热点行情使用本地缓存兜底
- **雪崩防护**：TTL 加随机偏移量（±60秒）
- **降级机制**：Redis 连续失败 3 次自动降级，定期探测恢复

## 7. JUC 并发设计

### 7.1 使用清单

| JUC 组件           | 使用位置               | 用途                               |
|-------------------|----------------------|-----------------------------------|
| ThreadPoolExecutor | ThreadPoolConfig     | 撮合线程池 + 通用异步线程池           |
| BlockingQueue     | MatchResultProcessor  | 撮合任务队列，解耦下单与撮合          |
| CompletableFuture | MatchResultProcessor  | 成交结果异步落库                     |
| ReentrantReadWriteLock | MarketCacheManager | 行情缓存读多写少场景                 |
| ConcurrentHashMap | MatchEngine / CacheManager | 订单簿 / 本地缓存               |
| LongAdder         | TradingStatistics     | 高并发计数（优于 AtomicLong）        |
| AtomicInteger     | MatchResultProcessor  | 成交笔数统计                        |
| AtomicLong        | TradingStatistics     | 峰值 QPS 记录（CAS更新）            |
| Semaphore         | ConcurrencyLimiter    | 并发数控制（下单/查询）              |
| CountDownLatch    | MatchResultProcessor / 测试 | 优雅关闭 / 并发测试同步            |
| volatile          | MatchResultProcessor  | 运行标志可见性保证                   |

### 7.2 线程池参数设计

**撮合线程池**：核心1、最大1、队列5000。单线程保证同品种撮合有序。

**通用异步线程池**：核心4、最大8、队列1000。拒绝策略 CallerRunsPolicy（调用方兜底）。

设计依据：撮合属于 CPU 密集型，核心数设为 1 避免锁竞争。异步落库属于 IO 密集型，核心数设为 CPU 核数。

## 8. 稳定性设计

### 8.1 已实现

| 机制       | 实现方式                    | 适用场景           |
|-----------|---------------------------|-------------------|
| 幂等       | Redis SETNX + AOP 注解    | 下单、充值          |
| 限流       | Redis INCR + AOP 注解      | 下单、查询          |
| 并发控制   | Semaphore                  | 撮合流程入口        |
| 统一异常   | @RestControllerAdvice      | 全局                |
| 参数校验   | @Valid + BindingResult     | 所有接口            |
| 审计日志   | AOP + 异步写库             | 关键操作            |
| 链路追踪   | TraceId + MDC              | 全链路日志          |
| Redis 降级 | 连续失败熔断 + 定期探测     | 缓存不可用时        |

### 8.2 降级设计说明

Redis 不可用时的影响和降级方案：

| 功能       | 影响                    | 降级方案                 |
|-----------|------------------------|-------------------------|
| 行情缓存   | 查询变慢               | 本地缓存兜底，直查数据库    |
| 幂等控制   | 防重复失效             | 数据库唯一索引兜底         |
| 限流       | 限流失效               | Semaphore 控制并发上限     |
| 品种缓存   | 查询变慢               | 直查数据库                |

## 9. 测试设计

见 `docs/test-design.md`

## 10. 面试高频问题

### Q1: 为什么撮合引擎要用内存+异步落库？
A: 撮合对延迟极敏感，内存操作纳秒级，数据库毫秒级，差距三个数量级。异步落库使用 CompletableFuture + 异步线程池，不阻塞撮合主线程。即使异步失败也可通过补偿队列重试。

### Q2: 哪里用了乐观锁？版本号冲突怎么处理？
A: t_account 和 t_position 表都有 version 字段，通过 MyBatis-Plus @Version 注解自动在 UPDATE 时携带版本条件。冲突时 updateById 返回 0 行影响，业务层最多重试 3 次。选乐观锁而非悲观锁是因为交易系统读多写少，乐观锁减少锁等待时间。

### Q3: Redis 缓存穿透了系统会怎么样？
A: 三层防护：(1) 空结果也缓存 30 秒防穿透 (2) 本地缓存兜底防击穿 (3) TTL随机偏移防雪崩。极端情况下 Redis 完全不可用，降级助手自动熔断，退化为直查数据库。

### Q4: 如何保证下单接口的幂等性？
A: 客户端生成 clientOrderId，服务端使用 @Idempotent 注解 + Redis SETNX 原子操作。相同 clientOrderId 在 5 秒窗口内只允许一次请求通过。Redis 不可用时降级到数据库 idempotent_key 唯一索引兜底。

### Q5: 线程池参数怎么设的？拒绝策略为什么？
A: 撮合池：核心1最大1队列5000，单线程保证撮合有序，大队列缓冲峰值。通用异步池：核心4最大8队列1000，IO密集型任务。拒绝策略选 CallerRunsPolicy，让调用方线程兜底执行，确保任务不丢失（相比 AbortPolicy 不会抛异常，相比 DiscardPolicy 不会丢任务）。
