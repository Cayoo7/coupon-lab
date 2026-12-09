# Coupon Lab：优惠券领取技术对照实验

基于 Java 17、Spring Boot、MySQL、Redis 和 RabbitMQ 的后端学习项目。以限量优惠券领取为业务背景，通过切换库存策略、缓存开关和同步/异步处理方式，观察幂等、库存竞争、缓存一致性及消费重试的行为与成本。

项目包含后端代码、JMeter 测试计划及原始结果。第一阶段核心实验已记录，完整条件、数据与验证范围见 [EXPERIMENTS.md](EXPERIMENTS.md)。故障恢复、重复投递及综合复测仍待补充。

## 技术栈

| 技术 | 用途 |
|---|---|
| Java 17 / Maven Wrapper | 开发、依赖管理、测试与打包 |
| Spring Boot 3.5.6 | Web 接口、配置与组件管理 |
| MyBatis Starter 3.0.5 / MySQL | 活动、领取记录与任务持久化 |
| Spring Data Redis / Lua | 详情缓存、原子库存预扣与补偿 |
| Spring AMQP / RabbitMQ | 异步投递、有限重试、死信路由 |
| Jakarta Validation | 请求参数校验 |
| JMeter | 并发请求和接口指标采集 |
| Spring Boot Test / H2 | 应用上下文加载测试 |

## 业务与架构

活动具有开放时间和库存。同一活动下每个用户只能领取一次；相同用户重试相同请求键时复用领取结果。应用逻辑与数据库唯一约束共同保证这一规则。

同步接口执行领取逻辑后返回；异步接口先创建任务、投递任务 ID，由消费者执行领取，再通过查询接口获取最终状态。HTTP 202 表示受理，不等于领取成功。

```mermaid
flowchart TD
    Client[客户端 / JMeter] --> API[Spring Boot]
    API --> Detail[详情查询：缓存开关]
    Detail --> Redis[(Redis)]
    Detail --> DB[(MySQL)]
    API --> Sync[同步领取]
    Sync --> Claim[领取逻辑：切换库存策略]
    Claim --> DB
    Claim --> Redis
    API --> Submit[创建任务并发布任务 ID]
    Submit --> Task[(claim_task)]
    Submit --> MQ[RabbitMQ 主队列]
    MQ --> Consumer[消费者]
    Consumer --> Claim
    Consumer --> Task
    Consumer --> Retry[系统异常：有限尝试]
    Retry --> DLQ[耗尽后进入死信队列]
```

| 关注点 | 当前实现 |
|---|---|
| 请求幂等 | 查询已有结果、数据库唯一约束与并发冲突处理 |
| 不超卖 | MySQL 条件更新检查库存和开放时间，事务内写领取记录 |
| Redis 库存 | Lua 内完成初始化、校验和扣减 |
| 缓存 | Cache Aside，TTL 5 分钟；开启缓存时领取成功删除详情缓存 |
| 异步任务 | PENDING → PROCESSING → SUCCESS / FAILED |
| 业务失败 | 写任务 FAILED，正常返回并确认消息 |
| 系统异常 | 最多尝试 3 次，耗尽后尝试写 FAILED 并拒绝消息，路由至 DLQ |

## 本机启动

### 1. 环境与依赖

准备 JDK 17、MySQL、Docker Desktop，以及实验用的 JMeter。默认端口：应用 8080，MySQL 3306，Redis 6379，RabbitMQ 5672，RabbitMQ 管理页 15672。

已有 Redis/RabbitMQ 容器时启动现有容器并检查端口映射。以下仅用于尚未创建容器的本机环境，避免同端口启动多个容器：

```powershell
docker run -d --name coupon-lab-redis -p 127.0.0.1:6379:6379 redis:7-alpine
docker run -d --name coupon-lab-rabbitmq -p 127.0.0.1:5672:5672 -p 127.0.0.1:15672:15672 rabbitmq:4-management
```

管理页：<http://localhost:15672>，上述本机示例默认账户为 guest / guest。示例未挂载数据卷，长期保存中间件数据应配置持久卷；复现时记录实际镜像版本。

### 2. 数据库

使用数据库 `coupon_lab`，包含 `activity`、`claim_record`、`claim_task`。当前没有自动迁移脚本。以下是根据 Mapper 与业务约束整理的参考建表 SQL，不是已有实验库的原样导出，尚未在全新环境端到端验证。

已有数据库可以沿用；`IF NOT EXISTS` 不会修复旧表的字段或索引差异。请特别核对两个领取记录唯一约束及任务请求唯一约束。

```sql
CREATE DATABASE IF NOT EXISTS coupon_lab
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE coupon_lab;

CREATE TABLE IF NOT EXISTS activity (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  total_stock INT NOT NULL,
  remaining_stock INT NOT NULL,
  start_at DATETIME NOT NULL,
  end_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS claim_record (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  request_key VARCHAR(64) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_claim_activity_user (activity_id, user_id),
  UNIQUE KEY uk_claim_user_request (user_id, request_key)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS claim_task (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  request_key VARCHAR(64) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  error_message VARCHAR(500) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_task_user_request (user_id, request_key)
) ENGINE=InnoDB;
```

### 3. 配置与启动应用

在项目根目录的 PowerShell 中填写本机数据库凭据并启动：

```powershell
$env:DB_USERNAME = '你的数据库用户名'
$env:DB_PASSWORD = '你的数据库密码'
.\mvnw.cmd spring-boot:run
```

环境变量对当前终端及其子进程生效。通过 IDEA 启动时，在运行配置的 Environment variables 中配置这两个变量。

默认连接和开关见 [application.properties](src/main/resources/application.properties)：

| 配置 | 默认值 | 含义 |
|---|---|---|
| `spring.datasource.url` | 本机 3306 的 coupon_lab | MySQL 数据库 |
| `spring.data.redis.database` | `1` | Redis 逻辑库 |
| `app.cache.activity.enabled` | `false` | 是否使用详情缓存 |
| `app.claim.stock-strategy` | `mysql` | 可选 mysql、redis-lua、redis-lua-sync |
| `app.claim.retry-test.enabled` | `false` | 对 retry-test- 请求键持续模拟系统异常 |

修改开关后重启应用。详情缓存键为 `activity:detail:{activityId}`；库存键为 `coupon:stock:{activityId}`。Redis-only 策略只在 Redis 扣库存，MySQL 保存领取记录而不扣剩余库存，这是对照设计的一部分。

### 4. 测试与打包

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
java -jar .\target\coupon-lab-0.0.1-SNAPSHOT.jar
```

先停止原应用再运行同端口 JAR。当前自动化测试只有 `contextLoads`，使用 H2 数据源，但启动回调仍会声明 RabbitMQ 拓扑，因此测试与打包前也需要 RabbitMQ 运行。构建通过证明上下文可以加载，不代表所有业务、并发和一致性场景都有自动化覆盖。

## 接口

写请求设置 `Content-Type: application/json`。

| 方法 | 路径 | 用途与正常响应 |
|---|---|---|
| POST | `/api/activities` | 创建活动，201 |
| GET | `/api/activities/{id}` | 详情查询，200 / 404 |
| POST | `/api/activities/{id}/claims` | 同步领取，200；业务冲突通常为 409 |
| GET | `/api/activities/{activityId}/claims/{userId}` | 领取记录，200 / 404 |
| POST | `/api/activities/{id}/claims/async` | 异步受理，202 |
| GET | `/api/claim-tasks/{taskId}` | 异步任务查询，200 / 404 |
| POST | `/api/rabbit/test?text=hello-rabbit` | RabbitMQ 连通性学习接口，202 |

创建活动的请求体示例，复现时改为当前有效时间，结束时间必须晚于开始时间：

```json
{
  "name": "优惠券领取实验",
  "totalStock": 10,
  "startAt": "2026-12-09T00:00:00",
  "endAt": "2026-12-10T00:00:00"
}
```

同步或异步领取的请求体：

```json
{
  "userId": 9900001,
  "requestKey": "demo-new-activity-run-001"
}
```

userId 为正数，requestKey 非空且不超过 64 字符。独立实验使用新用户范围与请求键；幂等实验则有意复用。异步提交复用已有任务，FAILED 任务不会因重复提交自动恢复。请求键按活动隔离；当前异步复用逻辑未额外检查跨活动复用相同键，列为待改进项。

## 八组实验与实际结论

| 编号 | 主题 | 本次观察 |
|---|---|---|
| 01 | MySQL 详情基准 | 50 次请求均为 200 |
| 02 | 相同请求并发幂等 | 10 次返回相同领取结果，库存只减少 1 |
| 03 | 有限库存竞争 | 库存 10、20 个请求：10 个 200、10 个 409，库存归零 |
| 04 | Redis 缓存开关 | 各统计 1000 个成功请求，本机结果未显示缓存提速 |
| 05 | 缓存一致性 | 领取后旧详情缓存失效，再查重建为最新库存 |
| 06 | 三种库存策略 | 各 20 个请求，成功数均为 10；Redis 组未显示性能优势，持久化语义不同 |
| 07 | 同步 / 异步 | 异步 20 个 202，最终 10 SUCCESS、10 FAILED；本机受理耗时高于同步组 |
| 08 | 失败分流与 DLQ | 正式系统组新增 10 条死信；有效业务组 10 个 FAILED，DLQ 不增加 |

实验 08 的两个有效 JTL 都是 10 个 202，平均受理耗时为 112.2 ms 和 112.9 ms。202 与 JMeter 的 0% 错误率只描述接口受理，业务结果需结合任务表、领取记录和队列状态判断。

以上来自本机小规模实验。当前结果不支持“Redis 一定更快”“异步一定提速”或某个生产环境高并发容量结论。详细数据、误配置轮次和限制见 [实验记录](EXPERIMENTS.md)。

## JMeter 复现与结果保存

根目录 `.jmx` 为测试计划，`results/` 中 `.jtl` 为请求原始结果，`*-summary.csv` 是可选汇总。只有 JTL 也可以统计样本数、响应码和平均耗时，无需为补汇总重新压测。

1. 启动依赖和应用，按实验选择开关与库存策略。
2. 写入类实验通常新建活动，记录返回 ID 并使用有效时间。失败分流实验可以有意复用不满足业务条件的活动。
3. 核对 JMX 的服务器、端口、路径、Body Data、JSON 请求头、断言与输出路径。现有计划含本机绝对路径和历史活动 ID，新环境需要修改。
4. 独立轮次使用独立用户范围、请求键与结果文件。Clear All 只清监听器显示，不重置数据库，也不删除磁盘 JTL。
5. 系统异常组开启故障注入，使用 retry-test- 请求键，记录 DLQ Ready 的前后增量；业务组关闭开关并改用 business-test- 请求键。等待主队列 Ready/Unacked 清空后再判定。
6. 同时保存任务终态及队列观察，结束后关闭故障开关并重启应用。

推荐命名：`编号-主题.jmx`、`results/编号-主题-活动ID-样本数.jtl`，多轮追加独立后缀。实验 08 业务有效轮次请求键含 r3，实际 JTL 文件名未带 r3，对应关系已记入实验文档。

RabbitMQ 主队列为 `coupon.async.claim.v2.queue`，DLX 为 `coupon.async.claim.dlx`，DLQ 为 `coupon.async.claim.dlq`。`maxAttempts(3)` 表示首次执行加 2 次重试，间隔 500 ms、1000 ms；这是消费者内部重试，并非每次失败都重新入队。

## 目录导航

```text
src/main/java/com/example/couponlab/
  controller/     活动、领取、任务查询及 RabbitMQ 测试接口
  dto/            请求与参数校验
  entity/         活动、领取记录、任务
  mapper/         数据访问
  service/        库存、事务、缓存、消息投递与消费恢复
  config/         RabbitMQ 拓扑、监听工厂与重试
  exception/      全局异常处理
src/main/resources/
  application.properties
  mapper/ActivityMapper.xml
src/test/         上下文加载测试与 H2 配置
*.jmx             JMeter 测试计划
results/          JTL 及已保存的汇总 CSV
EXPERIMENTS.md    实验路线、数据与验证范围
```

## 当前边界与后续方向

- 任务落库与消息发布不在同一可靠事务内，尚未实现 Outbox、发布确认及补偿扫描，存在任务与消息不一致窗口。
- Redis/MySQL 双写没有跨系统原子性；异常补偿不能覆盖所有进程崩溃窗口。Redis-only 库存丢失后从 MySQL 初始化也存在语义风险。
- 缓存验证覆盖常规领取后失效，未证明并发读写、缓存删除失败下的完整一致性。
- 领取完成与任务状态更新存在故障窗口；消费重复投递、并行消费、进程崩溃与恢复后的状态收敛待专项验证。
- 持续故障注入只验证耗尽路径，尚未验证真实数据库中断后恢复。恢复处理器若无法写数据库，不能保证 FAILED 状态落库。
- FAILED 任务直接重投会被跳过，DLQ 重放与人工补偿尚需设计。
- 当前 userId 来自请求，用于实验隔离；未实现登录鉴权、限流、监控与完整业务自动化测试。可继续补充多轮压测、端到端完成时间和服务端负载指标。
