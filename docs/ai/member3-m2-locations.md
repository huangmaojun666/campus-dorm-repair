# 成员三 M2 地点维护与工单回归

韩昊苏（gloriousdream），2026-12-24，关联 #60。使用 OpenAI Codex 核对 SRS 的 US-20、US-19、US-16 与现有接口，编写实现和回归测试。

- T05 在 LocationController、LocationStore 和 RepairOptionsStore 实现地点维护，共用地点映射。事务中检查并锁定宿管管理关系，按楼栋和地点双重定位。编号去掉首尾空白后由数据库唯一约束判重。维护列表包含停用项，报修选项仅返回启用项，历史单继续读取快照。
- T15、T27 沿用 #59 查询与建单实现。扩展 WorkOrderFlowTest，覆盖 C14 的阈值前一秒与等于阈值、分页总数、越权与旧轮次，以及 C10 的复发权限、原单引用、重试和两轮历史。
- 测试使用 PostgreSQL 17.12 独立 schema，配置 REPAIR_TEST_JDBC_URL、POSTGRES_USER、POSTGRES_PASSWORD 后执行 `mvn -f backend/pom.xml clean verify`。仅在专用测试库运行。
- M2 单独构建时，验收服务尚未合入，跨模块测试按条件跳过。在临时目录叠加 #57（8e1cc6d）相对主分支变动的后端文件，再运行同一套测试，验证超时后仍可返修和确认，复发新单不改原单历史。

待组员人工评审。测试使用模拟登录身份，部分测试使用真实 Spring Security 过滤器。楼栋列表属于 T02，地点维护页面属于 T06，仍需接入真实登录后进行界面联调。
