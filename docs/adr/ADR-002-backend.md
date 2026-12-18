# ADR-002 使用 Java 21 与 Spring Boot 构建业务服务

**状态**　工程已采用，符合 SRS 的后端技术约束。

**记录日期**　2026-12-17　｜　**工程基线**　`5105150`　｜　[概要设计规约](../design/overview-design.md)

## 背景与约束

SRS 的 CON-02 指定 Java 21、Maven 3.9.x 和 Spring Boot 4.0.x。派单请求同时涉及角色限制、上门时段校验、当前轮次查询、工单锁和多表写入。后端需要把请求校验、业务判断与事务划分清楚，便于多人协作和单独测试。

## 方案比较

| 方案 | 适用点 | 本项目的取舍 |
| --- | --- | --- |
| Spring Boot 与 Spring MVC | 可在同一个请求中使用声明式事务、校验和方法级授权 | 与既定 Java 环境及现有同步数据库调用匹配 |
| Django 与 Django REST Framework | 提供模型、迁移和后台管理能力，适合快速搭建管理页面 | 需调整 CON-02，重建现有 Java 状态规则、DTO 和测试 |
| Node.js 与 Express | 前后端可统一使用 TypeScript，路由组合灵活 | 需重新选定事务、权限和校验组件，迁移既有 Java 代码 |

以上比较用于解释当前选择。后两项涉及需求约束变更，未进行性能对比实验。

## 决策与理由

采用 Java 21、Spring Boot 4.0.10 和 Maven。MVC 控制器接收 DTO，Bean Validation 负责参数结构，Spring Security 控制访问。业务服务负责事务边界和跨字段规则，状态转换集中在工单领域代码中。Actuator 提供健康检查。

数据访问沿用 MyBatis-Plus 与 Spring JDBC。通用实体映射可通过 Mapper 维护。派发过程需要限定操作者能访问的工单、加行锁、读取最新轮次并判断当前指派，因此现有实现使用 JdbcTemplate 显式表达 SQL。两类访问方式应共享同一数据源和服务事务。

## 影响与复核条件

业务代码需要协调 Java DTO、SQL 和契约三处定义。新增字段时同步核对空值、枚举和时间格式。状态规则用单元测试验证，涉及锁和唯一索引的路径使用独立 PostgreSQL 测试库。模拟身份通过的测试仍需补充真实登录联调。

若多处服务开始复制同一查询或状态写入逻辑，优先提取共享的数据访问或工单写入入口。只有实际负载表明请求线程或数据库调用成为瓶颈时，再评估改变执行模型。

## 依据

[构建配置](../../backend/pom.xml) · [工单 Mapper](../../backend/src/main/java/org/campusrepair/workorder/persistence/WorkOrderMapper.java) · [轮次数据访问](../../backend/src/main/java/org/campusrepair/repair/persistence/RoundStore.java) · [集成测试指南](../iterations/member4-backend.md)
