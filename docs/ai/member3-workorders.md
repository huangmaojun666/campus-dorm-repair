# 成员三 · M1 地点与工单后端 AI 使用记录

2026-12-24，韩昊苏（gloriousdream），关联 #58、#56。

使用 OpenAI Codex 对照 SRS、五人分工、OpenAPI 和详细设计草案，检查既有派发模块的事务边界，编写业务实现和 PostgreSQL 集成测试。沿用已有 API、DTO 与表结构。

- LocationController、RepairOptionsStore 按账号范围返回启用地点。repair.categories 默认提供水电、门窗、家具、空调、网络，始终追加「其他」。紧急指引沿用 EMERGENCY_CONTACT。
- WorkOrderController、WorkOrderCommands、RoundStore、RepairErrors 实现建单、代录、审核和关联。重试按初始审计内容核对，避免补交后误判。状态与主单号一起更新，退回通知仅发给本单报修人。
- WorkOrderQueries 按身份过滤列表、详情、历史及附件。沿用同一组读写接口补充 T15 超时筛选和 T27 复发前置校验。
- WorkOrderFlowTest 覆盖并发提交、跨楼代录、回滚、过期版本、共享字段、派发衔接、HTTP 校验、超时和复发。

## 验证与待复核项

在独立 PostgreSQL 17.12 测试库设置 REPAIR_TEST_JDBC_URL、POSTGRES_USER 和 POSTGRES_PASSWORD 后运行 `mvn -f backend/pom.xml clean verify`。JDK 25 以 release 21 编译。17 项通过，含新增 8 项，无失败或跳过。测试使用临时 schema 和测试身份，部分状态通过固定数据构造。

尚待组员人工评审。宿管须核实同一故障，后端拒绝地点或明确类别冲突。请确认默认类别及补交表单提交完整更新描述的约定。真实登录和 CSRF、前端操作、邮件投递、正式附件与验收联调待相关模块就绪后复验。非空 photoRefs 暂返回 501，不创建缺失照片的工单。
