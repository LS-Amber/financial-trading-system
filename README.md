# 金融撮合交易系统

> 基于 Spring Boot 3 + MySQL + Redis + JUC 的简化金融撮合交易系统  
> 覆盖用户、账户、行情、订单、撮合引擎、持仓、风控、稳定性等核心模块

## 技术栈

| 类别       | 技术                          |
|----------|-------------------------------|
| 语言       | Java 17                       |
| 框架       | Spring Boot 3.2.5             |
| ORM      | MyBatis-Plus 3.5.6            |
| 数据库     | MySQL 8.0                     |
| 缓存       | Redis 7                       |
| 鉴权       | JWT (jjwt 0.12.5)             |
| 并发       | JUC (线程池/阻塞队列/原子类等)  |
| API文档    | SpringDoc OpenAPI 2.5         |
| 测试       | JUnit 5 + Mockito + Testcontainers |
| 容器化     | Docker Compose                 |

## 核心功能

- **用户认证**：注册/登录、BCrypt 密码加密、JWT Token 鉴权
- **账户管理**：余额查询、模拟充值、资金冻结/解冻、流水记录
- **交易品种**：品种 CRUD、Redis 缓存、热门品种查询
- **行情系统**：双层缓存（本地 + Redis）、定时模拟行情波动
- **订单系统**：下单/撤单、状态流转、雪花算法订单号
- **撮合引擎**：内存订单簿、价格优先/时间优先规则、异步落库
- **持仓管理**：持仓增减、冻结/解冻、平均成本计算、浮动盈亏
- **风控校验**：独立模块化、余额/限额/品种/用户状态多维校验
- **稳定性**：幂等防重、限流、统一异常、审计日志、Redis 降级

## 项目结构

```
financial-trading-system/
├── docs/                           # 技术文档
│   ├── technical-design.md         # 技术设计文档
│   └── test-design.md              # 测试设计文档
├── sql/
│   ├── schema.sql                  # 建表 DDL
│   └── test-data.sql               # 测试数据（幂等可重复执行）
├── src/main/java/com/trading/
│   ├── common/                     # 通用：枚举、异常、响应体、工具类
│   ├── config/                     # 配置：Redis、线程池、MyBatis-Plus、Swagger
│   ├── controller/                 # 接口层（7个 Controller）
│   ├── service/                    # 业务层
│   ├── entity/                     # 数据库实体
│   ├── mapper/                     # MyBatis Mapper
│   ├── dto/                        # 请求/响应 DTO
│   ├── cache/                      # 缓存管理器
│   ├── risk/                       # 风控模块
│   ├── match/                      # 撮合引擎
│   ├── task/                       # 异步任务
│   └── support/                    # 支撑：鉴权、幂等、限流、审计、统计
├── src/test/java/com/trading/
│   ├── unit/                       # 单元测试
│   ├── integration/                # 集成测试
│   ├── api/                        # 接口测试
│   ├── concurrency/                # 并发测试
│   └── performance/                # 性能测试
├── docker-compose.yml
├── pom.xml
└── README.md
```

## 快速启动

### 1. 启动基础设施

```bash
docker-compose up -d
```

启动后可用服务：
- MySQL: `localhost:3306` (用户: trading / 密码: Trading@2024)
- Redis: `localhost:6379` (密码: Trading@Redis2024)
- Adminer: `http://localhost:8081` (数据库管理界面)

### 2. 启动应用

```bash
mvn spring-boot:run
```

### 3. 访问 API 文档

```
http://localhost:8080/api/swagger-ui.html
```

### 4. 快速体验

```bash
# 登录（使用测试用户 alice / Test@123456）
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"Test@123456"}'

# 用返回的 token 查询账户
curl http://localhost:8080/api/account/info \
  -H "Authorization: Bearer <your_token>"

# 查询行情
curl http://localhost:8080/api/market/quotes

# 下单
curl -X POST http://localhost:8080/api/orders \
  -H "Authorization: Bearer <your_token>" \
  -H "Content-Type: application/json" \
  -d '{"symbolId":4001,"side":1,"price":"65000","quantity":"0.01"}'
```

## 测试执行

```bash
# 运行全部测试
mvn test

# 仅运行单元测试
mvn test -Dtest="com.trading.unit.*"

# 仅运行并发测试
mvn test -Dtest="com.trading.concurrency.*"

# 仅运行性能测试
mvn test -Dtest="com.trading.performance.*"
```

## 关键接口

| 方法   | 路径                        | 说明         | 鉴权 |
|--------|---------------------------|-------------|-----|
| POST   | /api/auth/register        | 用户注册     | 否  |
| POST   | /api/auth/login           | 用户登录     | 否  |
| GET    | /api/auth/me              | 当前用户信息  | 是  |
| GET    | /api/account/info         | 账户信息     | 是  |
| POST   | /api/account/deposit      | 模拟充值     | 是  |
| GET    | /api/account/flows        | 资金流水     | 是  |
| GET    | /api/market/quotes        | 全部行情     | 否  |
| GET    | /api/market/quotes/{id}   | 单品种行情   | 否  |
| GET    | /api/symbols              | 品种列表     | 否  |
| POST   | /api/orders               | 创建订单     | 是  |
| GET    | /api/orders               | 订单列表     | 是  |
| PUT    | /api/orders/{no}/cancel   | 取消订单     | 是  |
| GET    | /api/positions            | 持仓列表     | 是  |
| GET    | /api/admin/monitor        | 系统监控     | 管理员 |

## 项目亮点

1. **撮合引擎**：内存订单簿 + PriorityQueue 实现价格/时间优先撮合，成交结果异步落库
2. **JUC 深度应用**：BlockingQueue 任务队列、CompletableFuture 异步落库、ReadWriteLock 行情缓存、LongAdder 高并发统计、Semaphore 并发控制、CountDownLatch 并发测试
3. **双层缓存**：本地 ConcurrentHashMap + Redis 缓存，含穿透/击穿/雪崩防护
4. **乐观锁**：账户余额和持仓使用 @Version 乐观锁 + 自动重试，防止并发脏写
5. **稳定性设计**：幂等注解 + 限流注解 + Redis 降级 + 全局异常处理 + 审计日志
6. **专业测试**：单元/集成/并发/性能四层测试体系，并发测试使用 CountDownLatch 模拟瞬时高并发

## 后续优化方向

- 按品种分片并行撮合
- 引入消息队列（RocketMQ/Kafka）解耦撮合结果
- 读写分离与分库分表
- Sentinel 限流熔断
- WebSocket 推送行情
- K8s 容器化部署
