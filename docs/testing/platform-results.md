# 平台联调验证记录

2026-12-31，分支 feat/platform-integration。复现命令见[平台联调指南](../iterations/member5-platform.md)。

使用独立 PostgreSQL 测试模式运行 Maven verify，31 项通过，0 失败，0 跳过。

## T36 与 T38

从 .env.example 构建，独立 Compose 项目 repair-t36-hmj 使用 16573、18089、16432 端口。前端类型检查与打包成功，Flyway 应用 V1–V3，三个服务均健康，经 Nginx 查询健康接口返回 200 和 UP。HTTP 回归通过真实会话和同源代理执行，未逐页操作浏览器。

| 场景与实际工单 | 预期 | 实际与审计 |
| --- | --- | --- |
| 站内 WO-1f953955-5489-47ed-a6e6-b7bc50516254 | 补交后受理，改派后新人员完工，学生确认关闭 | CLOSED，9 条，CREATE → REQUEST_SUPPLEMENT → SUPPLEMENT → ACCEPT_INTAKE → DISPATCH → REASSIGN → CLAIM → COMPLETE → CONFIRM_FIXED |
| 代录 WO-8c804bb7-727f-4da2-b82b-fe707e6b6ae2 | 外部完工，未修好进入第二轮 | PENDING_REWORK，第 2 轮，7 条，RECORD → ACCEPT_INTAKE → TRANSFER → SCHEDULE_EXTERNAL → START_EXTERNAL → COMPLETE → REPORT_NOT_FIXED |
| 复发 WO-63dcbed2-5802-4aeb-a334-4f2d275bc1a8 | 新单待受理，受理后并发派单和转交仅一次成功 | TRANSFERRED，201 和 409，3 条，CREATE → ACCEPT_INTAKE → TRANSFER |

- 登录缺 CSRF、已登录写请求无令牌、停用账号、错误凭据、退出后旧会话、跨楼栋读写、改派后旧人员读写均按预期拒绝。
- 学生故障照片和维修完工照片可按权限取回相同字节。重复引用、跨账号引用及再次绑定已使用引用失败。失败后原工单可继续操作。其他学生、辖区外宿管和无私有查看权限的维修人员无法直接下载。
- 关闭 SMTP 配置后，站内 3 条、外部 2 条通知均进入 FAILED 并已尝试至少两次，工单仍可查询。模拟 MailSender 测试覆盖失败后提前置为到期、重试确认、正文事件、工单号和登录入口，以及确认后不再发送。未验证外部 SMTP 实际时延。

## T39 列表和详情压测

Windows 主机通过 Docker Desktop 运行 Nginx、Java 21 和 PostgreSQL 17，容器合计限额 4 vCPU、8 GiB，Docker 引擎报告可用内存约 7.57 GiB。负载端在宿主机运行。限额分配见 scripts/limits.yaml。压测时复用本地运行时镜像，挂载通过 Maven 验证的 40e970a 阶段 JAR，使用同源 HTTP。随后改动涉及图片解码和过期清理，列表、详情和鉴权代码未变。最终版另用标准 Compose 构建并跑回归。

独立库中有 10,000 张待受理工单，每单一轮，无附件和历史处理记录。30 名已登录学生各查本人列表首页 20 条和一张固定详情，交替发起请求。预热 60 秒，正式采样 300 秒。按请求开始时间计入窗口，边界处两类请求相差 1 次。

| 接口 | 请求数 | P95 | 失败数 | 失败率 |
| --- | ---: | ---: | ---: | ---: |
| 列表首页 | 43,483 | 299.70 ms | 0 | 0% |
| 详情 | 43,484 | 290.99 ms | 0 | 0% |

两类均达到 P95 ≤ 2 秒、失败率 < 1% 的送审阈值。数据仅反映该学生查询负载，未覆盖宿管大范围检索、长审计历史或图片传输。
