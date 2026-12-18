# ADR-004 使用 PostgreSQL 17 存储业务数据并用 Flyway 管理迁移

**状态**　工程已采用，SRS 的 CON-02 差异待评审。

**记录日期**　2026-12-17　｜　**工程基线**　`5105150`　｜　[概要设计规约](../design/overview-design.md)

## 背景与约束

同一轮维修可能经历多次改派，既要保留之前的人员和时段，又只能有一条当前有效记录。两名宿管同时操作时，应用还需防止重复派发。与此同时，建单重试、验收结论和邮件任务都有各自的唯一性要求。

[SRS v1.0](../requirements/srs-v1.0.md) 指定 MySQL 8.4。当前 Compose 镜像、JDBC 驱动、Flyway 迁移和派发集成测试均以 PostgreSQL 为基础。此记录说明工程现状和技术取舍，需求基线仍需按变更流程确认。

## 方案比较

| 方案 | 满足业务约束的方式 | 代价 |
| --- | --- | --- |
| PostgreSQL 17 | 在派发历史表上用部分唯一索引限定当前记录，以行锁和版本检查协调写入 | 依赖现有 PostgreSQL SQL 语法，需解决与 CON-02 的差异 |
| MySQL 8.4 | 可将当前派发单独建表，以轮次为主键，历史表保留历次安排 | 符合原需求约束，需要重写迁移、调整 SQL 和连接配置，重新验证并发行为 |

## 决策与理由

工程继续以 PostgreSQL 17 为当前开发和验证环境。下列索引直接表达了每轮至多一条当前派发的规则，失效的历史记录不受该唯一性限制。

```sql
CREATE UNIQUE INDEX dispatch_one_current_per_round_idx
    ON dispatch_record (round_id) WHERE is_current;
```

服务端在事务中锁定工单并比较版本，数据库再通过唯一索引拦截冲突。报修人与提交标识联合唯一，验收表对轮次唯一，通知表对事件键与收件人联合唯一。通知任务写入还使用 `ON CONFLICT` 处理重复登记。Flyway 在启动时应用版本化迁移，保证开发库和测试库能从相同脚本建立结构。

## 影响与复核条件

已共享的迁移保持不变，后续结构调整新增版本脚本。验证时同时检查空库初始化、已有数据升级和并发派单。改派完成后应能查询旧记录，且当前记录只有一条。

若评审接受 PostgreSQL，按 SRS 第 7 节更新 CON-02 及验收环境。若要求保留 MySQL，需调整驱动、容器、UUID 与时间字段、部分索引、锁定查询及冲突处理，并重跑建单幂等、跨路径派发、单轮验收和通知去重测试。仅替换数据库连接地址无法完成迁移。

## 依据

[项目技术说明](../../README.md) · [数据库迁移](../../backend/src/main/resources/db/migration/V1__create_repair_schema.sql) · [轮次与通知写入](../../backend/src/main/java/org/campusrepair/repair/persistence/RoundStore.java) · [派发集成测试](../../backend/src/test/java/org/campusrepair/repair/RepairFlowTest.java)
