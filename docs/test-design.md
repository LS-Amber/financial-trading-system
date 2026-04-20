# 测试设计文档

## 1. 测试范围

覆盖金融撮合交易系统的核心模块：

| 模块       | 测试类型              | 覆盖项                                |
|-----------|-----------------------|--------------------------------------|
| 撮合引擎   | 单元测试 + 并发测试    | 撮合规则、成交逻辑、并发安全           |
| 风控校验   | 单元测试              | 各项风控规则独立验证                   |
| 订单状态   | 单元测试              | 状态流转、可取消判断                   |
| 工具类     | 单元测试              | 雪花算法、Redis Key 构建              |
| 认证模块   | 集成测试              | 注册/登录/Token 全链路                 |
| 订单模块   | 集成测试              | 下单/查询/撤单/成交闭环               |
| 行情模块   | 接口测试              | 行情查询/品种查询                     |
| JUC 组件   | 并发测试              | LongAdder/Semaphore/ConcurrentHashMap |
| 撮合性能   | 性能测试              | 吞吐量基准                           |

## 2. 测试环境

- JDK 17
- MySQL 8.0（docker-compose 或本地安装）
- Redis 7（docker-compose 或本地安装）
- 测试框架：JUnit 5、Mockito、Spring Boot Test
- 测试 Profile：application-test.yml（Redis 使用独立 database 1）

## 3. 测试分类

### 3.1 单元测试 (src/test/java/com/trading/unit/)

| 测试类                | 测试内容                                |
|----------------------|----------------------------------------|
| MatchEngineTest      | 撮合引擎核心逻辑（7个测试用例）           |
| RiskCheckerTest      | 风控校验器各规则（9个测试用例）            |
| OrderStatusTest      | 订单状态枚举行为（6个测试用例）            |
| UtilTest             | 雪花算法唯一性/递增性、Redis Key 构建     |

### 3.2 集成测试 (src/test/java/com/trading/integration/)

| 测试类                | 测试内容                                |
|----------------------|----------------------------------------|
| AuthIntegrationTest  | 注册->登录->获取信息完整链路             |
| OrderIntegrationTest | 账户查询->下单->查单->撤单->持仓->流水    |

### 3.3 接口测试 (src/test/java/com/trading/api/)

| 测试类                | 测试内容                                |
|----------------------|----------------------------------------|
| MarketApiTest        | 行情/品种公开接口正确性                   |

### 3.4 并发测试 (src/test/java/com/trading/concurrency/)

| 测试类                | 测试内容                                    |
|----------------------|--------------------------------------------|
| ConcurrencyTest      | 100 并发撮合、同向并发、高频撮合、并发取消     |
| JucConcurrencyTest   | LongAdder 准确性、Semaphore 并发控制         |

### 3.5 性能测试 (src/test/java/com/trading/performance/)

| 测试类                | 测试内容                                |
|----------------------|----------------------------------------|
| PerformanceTest      | 撮合引擎万次基准、20线程并发吞吐           |

## 4. 关键测试场景

### 4.1 撮合引擎

- 买卖价格匹配 -> 成交
- 买价 < 卖价 -> 不成交，挂盘
- 部分成交 -> 剩余挂盘
- 价格优先 -> 最优价先成交
- 时间优先 -> 同价先到先成交
- 大单吃多笔 -> 连续成交
- 取消后 -> 不再参与撮合
- 成交金额 = 价格 × 数量

### 4.2 风控校验

- 用户禁用 -> 拦截
- 品种停用 -> 拦截
- 数量 < 最小值 -> 拦截
- 数量 > 最大值 -> 拦截
- 金额 > 单笔限额 -> 拦截
- 买单余额不足 -> 拦截
- 卖单持仓不足 -> 拦截
- 正常参数 -> 全部通过

### 4.3 并发安全

- 100 线程并发撮合：不丢单、不重复、总量一致
- 50 线程同向下单：不死锁
- 高频撮合：成交总量精确
- 并发取消：全部成功
- LongAdder：100 线程×1000 次计数准确
- Semaphore：并发数不超过 permits

## 5. 并发测试设计

### 5.1 工具选择

使用 JUC 原生工具构造并发场景：

```java
CountDownLatch startLatch = new CountDownLatch(1);  // 统一起跑信号
CountDownLatch doneLatch = new CountDownLatch(N);    // 等待全部完成
ExecutorService executor = Executors.newFixedThreadPool(20);  // 线程池

// 所有线程等待 startLatch，保证同时开始（模拟瞬时并发）
startLatch.countDown(); // 发令枪
doneLatch.await(30, TimeUnit.SECONDS); // 等待完成
```

### 5.2 验证指标

- 错误计数 = 0（无异常抛出）
- 成交总笔数 = 预期笔数
- 成交总量 = 挂单总量
- 订单簿状态正确（全成交后应为空）
- 最大并发数 ≤ Semaphore permits

## 6. 性能测试设计

### 6.1 测试方法

JUnit 内置简化版基准测试 + 推荐 JMeter 压测

### 6.2 基准数据（参考）

| 场景               | 预期指标            |
|-------------------|---------------------|
| 撮合引擎 10000次   | > 50,000 TPS       |
| 下单接口（含DB/Redis）| > 200 TPS       |
| 行情查询（有缓存）  | > 1,000 TPS        |

### 6.3 瓶颈分析

- 撮合引擎：单线程，瓶颈在 PriorityQueue 操作 O(log n)
- 下单接口：数据库事务（冻结余额乐观锁重试）
- 行情查询：双层缓存后基本无瓶颈

## 7. 已知限制

- 集成测试和接口测试需要运行中的 MySQL 和 Redis
- 性能测试为简化版，完整压测建议使用 JMeter
- 未覆盖分布式场景（多实例部署）
- 未做 Testcontainers 自动化集成（已引入依赖，可按需启用）

## 8. 测试执行命令

```bash
mvn test                                    # 全部测试
mvn test -Dtest="com.trading.unit.*"        # 单元测试
mvn test -Dtest="com.trading.concurrency.*" # 并发测试
mvn test -Dtest="com.trading.performance.*" # 性能测试
```
