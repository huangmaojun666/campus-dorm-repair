# 平台联调与回归

覆盖 T01、T02、T32、T33、T35、T36、T38、T39，对应 US-01、03、05、10、14、18 和 NFR-01、02、03、05。

## 准备环境

以下 PowerShell 命令在仓库根目录运行，使用独立的本地 Compose 项目。请勿在生产库导入测试数据。需要 Python 3 和 requests。示例使用默认端口和数据库，若已占用可在当前终端设置环境变量 FRONTEND_PORT、BACKEND_PORT 和 POSTGRES_PORT。脚本读取 FRONTEND_PORT。

```powershell
$env:COMPOSE_PROJECT_NAME = 'repair-demo'
docker compose --env-file .env.example up --build --wait
curl.exe -f http://localhost:5173/actuator/health
Get-Content scripts/demo.sql | docker compose --env-file .env.example exec -T db psql -v ON_ERROR_STOP=1 -U repair -d dorm_repair
python -B scripts/regression.py
```

打开 [登录页](http://localhost:5173/login)。学生 student、other，宿管 admin、admin2 和维修人员 worker、worker2 共用开发密码 `RepairDemo27!`。disabled 为停用学生。admin 仅管 A 栋，admin2 仅管 B 栋，各楼均有 101 室和公共区域。重复导入保留已有记录。回归脚本每次生成新工单，保留已关闭、待返修和已转交或已安排样本，并打印工单号及审计。独立 Vite 开发默认使用 Mock，设置 `$env:VITE_USE_MOCK='false'` 后重启 Vite 可调用真实接口。

## 身份、照片与通知

- 会话使用 HttpOnly Cookie。先 GET `/api/v1/auth/csrf`，写请求携带返回的头名和令牌。登录后会话 ID 更新。停用账号或修改角色后旧会话失效。测试账号用 BCrypt 摘要。
- JPG、PNG 每张最多 5 MiB，预上传引用有效期 24 小时，按账号和用途一次性消费。每 10 分钟清理至多 500 个过期引用和文件。上传目录应与数据库一起持久化。新照片默认 PRIVATE，主单本人和辖区宿管可见。当前维修人员可见本人上传或 SHARED 照片，关联报修人仅可见共享的主单照片。
- 默认不向外发送邮件。使用本地模拟服务时，在 .env 设置 MAIL_HOST、MAIL_PORT、MAIL_FROM、MAIL_SMTP_AUTH、MAIL_STARTTLS，按需填写认证信息和浏览器可达的 LOGIN_URL。用 `docker compose up -d` 更新配置。演示邮箱使用 example.invalid。每 2 秒扫描到期任务，单批最多 25 条。失败后从 10 秒开始指数退避，最长 2560 秒。SMTP 接收后记为 ACKNOWLEDGED。SMTP 已接收但数据库尚未提交时若进程崩溃，重试仍可能重复投递。
- 查看通知和审计可执行以下查询。

```sql
select r.order_no,t.event_type,t.send_status,t.attempts,t.failure_reason,
       t.acknowledged_at-t.created_at as elapsed
from notification_task t join repair_round r on r.id=t.round_id order by t.created_at desc;
select r.order_no,r.round_no,h.operation_type,h.previous_status,h.next_status,h.recorded_at
from handling_record h join repair_round r on r.id=h.round_id order by h.recorded_at;
```

## 压测复现

另开一个空项目，避免混入回归工单。先停止占用默认端口的演示项目或换端口。仅在独立测试环境执行。

```powershell
$env:COMPOSE_PROJECT_NAME = 'repair-load'
docker compose --env-file .env.example -f compose.yaml -f scripts/limits.yaml up --build --wait
Get-Content scripts/demo.sql,scripts/load.sql | docker compose --env-file .env.example exec -T db psql -v ON_ERROR_STOP=1 -U repair -d dorm_repair
python -B scripts/load.py
docker compose --env-file .env.example stop
```

30 个学生账号各自持有独立会话，同时循环请求列表首页和本人详情。每页 20 条，预热 60 秒后采样 300 秒。各接口独立按最近秩计算 P95，HTTP 错误、超时、无效 JSON、列表条数或工单号错误均计失败。任一接口 P95 超过 2 秒或失败率达到 1% 时脚本以非零状态退出。
