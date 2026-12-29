# 技术导读与运行手册

## 运行结构

单进程、单组织。浏览器访问 Vue 静态文件和同源 `/api`，Spring Security 通过会话识别账号。`SuiteApi` 接收请求，`Workflow` 按角色、单据类型和状态分派，`Ledger` 负责数据库读写。`document` 存单据及父单编号，`event_log` 记录操作者、动作、结果单号、备注和时间。状态变化、下游单据、审计共用一个事务；校验失败回滚。

以报工为例：`report` 先锁定生产中的工单行，再汇总已报数，检查本次数量，最后增加检验批。并发请求在同一工单上排队。部分发货同理。该机制防止超量，但对新建、部分发货等动作并未提供跨请求幂等键；网络超时后先核对单据再重试。

读操作按角色过滤。管理员与经理可读全部；其他人只能见自己创建的人员、费用、采购、商机，订单客户与金额仅销售和管理岗位可见。其他生产、库存和维修记录在组织内共享。当前按全量可见记录计算累计指标，分页在浏览器端；大量数据需要改为数据库聚合和服务端分页。应用只展示最近 100 条可见日志，原始记录仍保存在数据库。

## 开发与测试

- 将 `JAVA_HOME` 指向 JDK 21，并让 `java -version` 与 `mvn -v` 使用同一版本。开发态先配置 `LEEN_DEMO_PASSWORD` 再 `mvn spring-boot:run`。另一终端 `npm --prefix web ci`、`npm --prefix web run dev`。Vite 将 `/api` 代理到本机 8080。
- 正式打包顺序：前端 `npm --prefix web run build`，根目录 `mvn clean verify`。构建输出 `target/leen-suite-0.1.0.jar`。健康探针 `GET /actuator/health`。默认端口 8080，`PORT` 可改。
- 测试默认用独立 H2 内存库。CI 另建 PostgreSQL 17 容器并设置 `TEST_DB_URL`、`TEST_DB_USER`、`TEST_DB_PASSWORD`。仅可使用专门的临时库 `leen_ci_test`，测试会清空其中的业务表。**禁止配置业务库作测试库。**
- 测试覆盖登录、权限拦截、超量报工与出库、并发余额、质检回滚、自审拒绝、档案过滤和模型请求。模型测试使用本机兼容接口替身，验证请求与响应，不评价真实模型质量。
- 自动演练用本机 Chrome 和 Node 22。先 `npm --prefix tools ci`，在 `tools` 目录执行 `npx playwright install ffmpeg`，再在根目录 `node tools/record.mjs --smoke`。移除 `--smoke` 可重录 `docs/videos` 和截图，会覆盖同名演示文件。要求 18937 端口空闲；脚本自己启动临时 Java 应用，随机生成演示密码，使用内存库，测试结束关闭应用。仅使用虚构数据。

## 服务端接口

GET `/api/me` 取身份，GET `/api/state` 取可见记录、指标与审计。POST 使用同源请求、JSON 和 `X-Leen: 1`；保留会话 Cookie。不允许跨域携带凭据。不要为任意来源开启跨域访问。`/api/login` 接收 username、password，`/api/logout` 接收空对象。会话闲置 30 分钟过期。

`POST /api/actions` 的动作与字段见 `web/src/domain.ts`；例如新建商机传 `{"action":"lead","title":"云杉精工","detail":"精密传动轴","qty":100,"amount":26000}`，成交传 `{"action":"win","id":1}`（使用实际返回的商机编号）。成功返回目标单据，400 表示参数问题，401 要求登录，403 表示权限不足或请求头缺失，409 表示状态冲突。写入后重新拉取 `/api/state`，获得关联单据和最新统计。

## Spring AI

默认 `LEEN_CHAT=none`，本地规则回答库存、合格率或返回汇总。要启用模型，使用部署环境注入以下变量，再重启：

- `LEEN_CHAT=openai`，`SPRING_AI_OPENAI_API_KEY` 从部署平台的秘密管理服务提供，切勿放入代码、截图、前端或提交历史。
- `LEEN_AI_URL` 为兼容服务根地址，默认 `https://api.openai.com`，由客户端追加 `/v1/chat/completions`。`LEEN_MODEL` 默认 `gpt-4o-mini`，可改为供应商支持的模型代号。
- 点击「经营问数」才发起请求。后端将提问原文与当前用户可见的汇总数字发送给配置的模型服务，可能产生费用。无需传送员工档案、客户名或单据正文。用户自行输入的内容也会外发，不应包含秘密或个人信息。模型不可执行 SQL，不做审批和库存操作。响应标明 `spring-ai` 或 `local`，模型请求失败时回到统计摘要。模型回答需对照原单核实。

## PostgreSQL 和容器

安装 Docker Compose v2，使用安全方式设置 `DB_PASSWORD` 和岗位密码，执行 `docker compose up --build -d`。服务仅映射在宿主机 127.0.0.1:8080，数据库不映射宿主端口。`docker compose logs suite` 看启动状态；`docker compose down` 停止并保留卷。不要对需保留的数据库使用 `down -v`。

非容器部署可指定 `DB_URL=jdbc:postgresql://主机:5432/leen`、`DB_USER`、`DB_PASSWORD`。Flyway 启动时执行版本化迁移；已执行的迁移不可回改。生产建议分离迁移与运行数据库账户。

`LEEN_DEMO_PASSWORD` 仅限隔离的本地演示。其他环境移除它，为 `LEEN_PASSWORD_ADMIN`、`LEEN_PASSWORD_MANAGER`、`LEEN_PASSWORD_OFFICE`、`LEEN_PASSWORD_SALES`、`LEEN_PASSWORD_FACTORY`、`LEEN_PASSWORD_QUALITY`、`LEEN_PASSWORD_WAREHOUSE`、`LEEN_PASSWORD_VIEWER` 分别设置不同的高强度密码，长度至少 12 个字符、最多 72 个 UTF-8 字节。每个角色现只有一个账号，不能按个人追责；真实运营应先接入企业身份源，改成个人账号授权。

## 生产准入清单（尚需在目标环境完成）

1. 明确订单缺口、补产、返工、撤销、金额精度、审批层级和数据留存规则，由业务负责人验收。不把当前采购到货当作原料入库或付款凭证。
2. 接入个人身份、登录限流、多因素认证和部门数据隔离，评审对外 AI 数据策略及日志脱敏。反向代理终止 TLS，设置 `LEEN_HTTPS=true` 并限制服务监听和请求体积。
3. PostgreSQL 定期备份并加密异地保存。在新库执行恢复演练，核对订单、批次和库存，再切换流量。升级前保留上一版制品和数据快照；不要只回退代码而忽略迁移兼容性。
4. 为并发报工、超时重试、批量查询做压测，补充幂等令牌、告警、审计归档与故障演练。多实例需处理共享会话。按环境核验 CI、镜像和数据库版本后再上线。
