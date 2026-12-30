# 技术导读与运行手册

## 运行结构

单进程、单组织。浏览器访问 Vue 静态文件和同源 `/api`，Spring Security 通过会话识别账号。`SuiteApi` 把写请求交给 `Workflow` 鉴权并开启事务，`ActionRegistry` 调用各模块注册的处理方法。`MybatisLedger` 实现共享单据接口，`DashboardQuery` 独立组装只读快照。`document` 存单据及父单编号，`event_log` 记录操作者、动作、结果单号、备注和时间。状态变化、下游单据、审计共用一个事务；校验失败回滚。

以报工为例：`report` 先锁定生产中的工单行，再汇总已报数，检查本次数量，最后增加检验批。并发请求在同一工单上排队。部分发货同理。该机制防止超量，但对新建、部分发货等动作并未提供跨请求幂等键；网络超时后先核对单据再重试。

基础岗位模式下读操作按岗位过滤。管理员与经理可读全部；其他人只能见自己创建的人员、费用、采购、商机，订单客户与金额仅销售和管理岗位可见。其他生产、库存和维修记录在组织内共享。工作台业务记录仍使用浏览器分页，客户档案和库存流水使用服务端分页。经营指标基于当前可见单据与组织共享的实物余额；大数据量下还需优化单据读取与聚合。应用只展示最近 100 条可见日志，原始记录仍保存在数据库。

## v0.2 扩展与升级

先停机备份旧版 H2 `data/` 或 PostgreSQL 数据库。在测试副本上启动新版，Flyway 保留原 V1 表并应用 `V2__planning.sql`，新增定义锁、产线预留表和查询索引。升级不会自动生成历史签收、收付款或补产记录。核对旧订单、合格批、隔离品和发货数，再在副本上验证一次补产及签收。回退应同时恢复相同时间点的旧应用和数据库，不能只换 JAR。

- `Planning` 维护产品版本与排程，`Equipment` 维护产线和设备。`definition_lock` 为共享定义提供跨进程事务锁；排程先锁订单再锁产线定义，按当前预留选最早完工的产线。`reservation` 以工单为主键，记录产线、产品版本、开始和结束日期。不同产线的排程目前也会串行，适用于小规模演示。
- `Materials` 负责新版补产与返工，`Fulfillment` 在同一订单下处理多批次签收。`FinanceActions` 中的 `collect` 由经理或管理员登记，`pay` 由原采购经办或管理员登记。原单行锁和 `BigDecimal` 余额检查防止超额，但凭据编号不是银行交易号或强幂等键。销售能查看合同金额，不可查看收款凭据；采购经办仅可查看本人采购关联的付款。
- `Approvals` 在提交时读取生效规则并关联原规则编号。门槛只用于费用和采购，金额达到门槛时经理初审、管理员复核。规则变更不追溯已提交的申请。默认无双审门槛。
- HR 调岗和销售跟进作为子记录保留。员工的初始岗位不覆盖，最新调岗以关联记录为准。已发布知识全员可查，未发布知识限管理岗位；客服工单仅提交者、销售和管理岗位可读。采样、运单、产品和产线描述是组织内共享信息，不应包含个人资料。

## v0.3 物料计划与返工

停机备份后先在副本上启动，Flyway 在 V2 之后执行 `V3__materials.sql`。新表 `material_purchase` 保留采购单与用料的关联，不从已追加审批意见的文本中推断编码；`work_recipe` 记录有清单工单的版本与来源隔离单。旧采购、旧工单、纯文本产品说明不会自动转换成结构化数据，也不会自动扣料。升级后用一条新产品和一笔新订单验证，详见[物料实操](materials.md)。

`GET /api/state` 增加 `materials` 列表，按编码返回待排需求、在库、预留、可用和缺口。与生产记录一样在组织内共享，采购金额与供应商仍遵守原有可见性。`component` 只允许在草稿版本下增加用料，`buyMaterial` 引用已启用的用料行而不是产品编号；`arrive` 仅生成待收原料批，`receiveRaw` 收料后才能预留，`issue` 根据工单一次领用。新写入沿用 `POST /api/actions`、岗位会话及审计。

`plan` 和 `schedule` 在同一事务内锁定订单、读取发布版本、创建工单并预留原料。库存写入通过 `definition_lock` 的 `materials` 行串行化；某一项不足时整笔事务回滚，包括已预留的其他物料和产线日历。已领与已预留明细都占用可用量，只有已领明细扣减在库。当前共享锁和按单据聚合的做法面向小规模教学，不是高并发库存服务。对外接入前应评估按仓库和物料加锁、单位换算、批次追溯、重复请求、冲销、盘点和负库存预警。

## v0.4 子件与管理核算

停机、备份并在副本上运行 `V4__assembly_cost.sql`。该迁移只新增子件引用表和事件查询索引。已有单层清单仍有效。`UpgradeTest` 验证从 V3 升级后，早于最近 100 条操作的收料与领料也能计价。对照历史原料在库、采购到货、结单及收付款记录验证金额。升级不会补登记历史加工费；从未走过标准动作或被清理过审计事件的库需要先核对、恢复历史，不能据此认定账实相符。

- `factory` 在草稿上提交 `{"action":"assembly","id":12,"title":"7","qty":2}`，12 是父版本编号，字符串 7 是已发布子版本编号。版本冻结在添加时。`bom_link` 保存关系，清单最多 8 层，同编码展开后每件最多 100 万，工单单项预留不得超过 Java 正整数上限。
- `manager` 或 `admin` 在完工后且结单前提交 `{"action":"processing","id":18,"amount":150,"detail":"工时单 JG-04"}`，18 为工单号。按工单和订单加锁，每工单限一次。`GET /api/state` 的 `finance` 仅向这两个岗位返回，其他岗位为 `null` 且不返回加工费单。
- `FinanceQuery.read` 从完整审计记录推导分录。保留全部业务事件及其顺序；当前读操作会重算历史，大数据量需引入持久化凭证、期间快照与归档核对。财务问数中命中应收、应付、毛利、成本、收付净额、加工费或财务的提问走本地累计摘要，不向模型附加财务数据。其他问法仍按普通经营问数处理，禁止在问题中输入敏感信息。

## v0.5 组织、账号和会话

先停机并备份，在副本上启动 v0.5。`V5__directory.sql` 新增部门 `department`、个人账号 `staff_account` 和身份日志 `identity_event`，不改历史业务表和经办人，不从人事档案创建登录账号。核对旧内置账号可登录、历史单据仍归原账号，再按[第六课](directory.md)演练新账号。恢复旧版须同时恢复备份数据库。备份包括密码摘要，须限制访问。

`GET /api/me` 和登录成功响应包含 `username`、`role`、`department`、`actions` 和 `modules`。只有内置 `admin` 可调用以下管理接口；POST 和 PUT 也必须携带同源会话、JSON 和 `X-Leen: 1`。管理写入成功后重新查询目录。

- `GET /api/admin/directory`：返回部门、个人账号和最近 100 条身份事件，不含密码摘要。
- `POST /api/admin/departments`：提交 `name`，去掉首尾空格后 1–80 字，部门名不重复。
- `POST /api/admin/users`：提交 `username`、`password`、`role`、`departmentId`。一个已有部门和一个非管理员岗位；账号创建后不可改名。
- `PUT /api/admin/users/{username}`：提交 `role`、`departmentId`、`enabled`。每次保存增加账号版本，旧会话下次请求时失效；重新启用不会恢复旧会话。基础岗位模式保留原有共享规则；自定义角色可按当前部门及下级限定范围。

## v0.6 模块化升级

从 v0.5 升级只改变工程和打包路径，V1–V5 脚本原样迁入 [leen-app](../backend/leen-app/src/main/resources/db/migration)，无新表。先停服务备份数据库，仍从仓库根启动，确认 data/ 指向原演示目录。部署时替换为下方新路径的可执行 JAR，不要把子模块的普通 JAR 单独部署。IDE 导入根 pom.xml，重新加载 Maven，主类为 com.leen.suite.Application。详见[模块开发指南](modules.md)。

## v0.7 客户、工单与库存升级

1. 从 v0.6 升级前停机备份。先在隔离副本上启动新 JAR，确认 Flyway 依次执行 [V6](../backend/leen-app/src/main/resources/db/migration/V6__domain_records.sql) 和 [V7](../backend/leen-app/src/main/resources/db/migration/V7__inventory_movements.sql)。只在确认迁移完成后开放写入。不要同时运行两个版本。
2. 旧单号、状态、父单和账号不变。抽查同名不同销售的客户、旧报价及工单数量；用[第八课](ledgers.md)的核对方法检查收发流水和原料预留。外部报表若直接查 `document`，需切到 `document_read`；新商机、跟进、订单和工单不再双写旧业务字段。回退时用升级前备份配套旧 JAR，先处理切换后产生的新数据。
3. 客户档案与库存流水采用服务端分页，其他工作台记录仍在浏览器分页。`GET /api/me` 的 `ledgers` 表示可查询的台账。`GET /api/crm/customers?keyword=海岚&page=1` 按客户名搜索；`GET /api/wms/movements?keyword=SEAL&page=1` 按物料编码或品名搜索。每页最多 10 行，返回 `records` 和是否还有下一页 `more`。关键词最多 120 字，页码 1–1000000，按字面子串匹配，不区分英文大小写。接口独立检查会话权限。

## v0.12 组织与授权升级

1. 在 v0.11.1 停写后备份应用和数据库，先用隔离副本演练 V12–V14，再整体切换。新增[表和默认值](database.md)，无需新增环境变量。旧部门成为根节点，旧个人账号继续使用原有基础岗位，不会自动限制到本部门。不要混跑旧版节点，旧版不识别自定义授权。使用 Redis 时换用新的会话命名空间，要求重新登录。
2. 反向代理保留 `X-Leen-Actor`（前端当前账号，一致性检查，不是认证凭证）及原有请求头。核对老账号、客户、库存与历史审批后，按[第十一课](access.md)给测试账号分配两个角色，检查菜单、本人导出、改权失效、零授权、刷新参数与权限审计。切换后不沿用旧前端缓存。
3. 回退先停写并保存升级后的变更，特别核对新增授权和撤权；成对恢复旧数据库与旧应用并废弃当前会话。恢复后按旧岗位重新评估权限，切勿用旧版直接读取 V14 库。字典、历史及备注需另行处理。

## v0.11 接口升级

从 v0.10 升级不增加数据库迁移或环境变量，沿用 V11。前端使用 Node 22.13+（22 系列），构建会运行原生 TypeScript 请求测试。后端编译时使用 MapStruct 1.6.3。部署前先备份并在副本验证；先升级后端再发布前端，反向代理需透传 `X-Leen-Api`、`X-Leen`、`X-Request-Id` 和 `Vary`，不要缓存登录态响应。内嵌前端的 JAR 整包替换即可。回退时先撤新版前端或一起恢复旧包，再刷新浏览器。跨更早版本仍需按原流程恢复匹配的数据库备份。

下文接口按原始业务数据描述。带 `X-Leen-Api: 2` 时从 `data` 读取，失败看 HTTP 状态、`code`、`message` 和 `requestId`；默认保留旧格式。详见[新旧接口对照](api.md)。

## v0.10 部门升级

从 v0.9 升级：停写并备份应用和数据库，用副本启动新包，确认 Flyway 完成 V11。核对原部门编号、名称和账号归属；原部门版本为 1、在用、未知审计信息为空。用测试部门按[双窗口练习](directory.md)验证更名、归档、恢复，再验证原账号登录与台账翻页。建议清理旧会话并刷新前端。回退前核对并导出新写入，成对恢复旧应用和旧库；旧代码无法识别归档状态，不能直接接入已升级的库。

管理员的 `GET /api/admin/directory` 返回在用 `departments` 和 `archivedDepartments`。`PUT /api/admin/departments/{id}` 提交 `name`、`version`，`POST /api/admin/departments/{id}/archive` 与 `/restore` 只提交 `version`。冲突时重新读取再确认，不要自动重放。沿用同源会话和 `X-Leen: 1`，无新增部署变量。

## v0.9 持久层升级

从 v0.8 升级时先停写、备份，在副本启动新包。检查 Flyway 完成 V10，验证新收发流水有时间、旧缺失时间仍为空，核对并发建档、库存、收付款及改岗后旧会话失效。业务接口和部署变量不变，无需单独部署 MyBatis 服务。回退时先核对新写入，再恢复升级前应用和数据库备份。详见[持久层设计](persistence.md)。

## v0.8 框架与会话升级

停机并备份，使用副本升级，核对 V8 表字段注释及 V9 操作日志。主类为 `com.leen.suite.Application`，Maven 组为 `com.leen`；IDE 重新加载项目并清理旧构建。旧部署配置的主类名应一并更新。切换会话存储时安排用户重新登录。回退必须配套旧应用及升级前的备份，并先核对新增数据。详情见[第九课](foundation.md)及[数据字典](database.md)。

- 默认本地会话，不要求 Redis。开发机用 `docker compose -f compose.yaml -f compose.redis.yaml up --build -d` 启动 PostgreSQL、内部 Redis 和应用。该覆盖文件只用于隔离联调，未配置 Redis 密码，也不映射 Redis 端口。停止时同样指定这两个文件并使用 `down`，不删数据卷。
- 外部服务设置 `SPRING_PROFILES_ACTIVE=redis`，注入 `SPRING_DATA_REDIS_HOST`、`SPRING_DATA_REDIS_PORT`、`SPRING_DATA_REDIS_USERNAME`、`SPRING_DATA_REDIS_PASSWORD` 和按环境设置的 `SPRING_DATA_REDIS_SSL_ENABLED`。仅允许应用访问专用 Redis，限制网络与写权限。使用 Spring Session 默认 Java 序列化，禁止其他应用写入其命名空间。默认前缀 `leen:sessions:v1`，环境用 `SPRING_SESSION_REDIS_NAMESPACE` 分隔；会话闲置 30 分钟过期。连接及命令超时各 2 秒。服务不可用时不静默切回本机会话。跨版本修改身份结构时换前缀、重新登录，旧前缀自然过期。多实例还须共享 PostgreSQL、相同岗位配置和 HTTPS 设置。
- 访问 `/actuator/health` 检查状态，默认不公开明细。日志默认输出到控制台；生产须配置受控采集、轮转、保留和告警。`leen.operation.write.failures` 记录操作日志写失败次数，不默认公开指标端点。日志记录不等于幂等保证。

## 开发与测试

- 代码导读及变更示例见[源码阅读指南](code-tour.md)。执行 `npm --prefix tools ci` 后，可用 `npm --prefix tools run format` 格式化 Java、Vue、TypeScript 和 CSS，`npm --prefix tools run format:check` 只检查不修改。

- 将 `JAVA_HOME` 指向 JDK 21，并让 `java -version` 与 `mvn -v` 使用同一版本。开发态先配置 `LEEN_DEMO_PASSWORD`，在根目录 `mvn -B clean package` 后执行 `java -jar backend/leen-app/target/leen-suite-0.12.0.jar`，也可直接在 IDE 启动 `Application`。另一终端 `npm --prefix web ci`、`npm --prefix web run dev`。Vite 将 `/api` 代理到本机 8080。
- 正式打包顺序：前端 `npm --prefix web run build`，根目录 `mvn clean verify`。构建输出 `backend/leen-app/target/leen-suite-0.12.0.jar`。健康探针 `GET /actuator/health`。默认端口 8080，`PORT` 可改。
- 测试默认用独立 H2 内存库。CI 另建 PostgreSQL 17 容器并设置 `TEST_DB_URL`、`TEST_DB_USER`、`TEST_DB_PASSWORD`。仅可使用专门的临时库 `leen_ci_test`，测试会清空其中的业务表。**禁止配置业务库作测试库。**
- `UpgradeTest` 先建 V1 内存库并写入一笔欠交 2 件的订单及审计记录，再执行 V2 至 V14，核对已有金额、历史、未发数量和新补产工单。另用 V3 历史收发数据验证升级后的成本，用 V4 人事档案验证升级不会自动开通账号。V5 用例从含有跟进、代办成交和部分发货的数据开始，在 H2 与持续集成的 PostgreSQL 临时模式中核对视图、档案归属、数量和重复启动。此测试不接触本地 `data/`。
- 测试覆盖登录、权限拦截、超量报工与出库、并发余额、质检回滚、自审拒绝、档案过滤、补产与签收、并发排程、收付款、双审、超限和知识检索。模型测试使用本机兼容接口替身，验证请求与响应，不评价真实模型质量。
- `node tools/check-guides.mjs` 检查文档相对链接和视频索引。安装 tools 依赖后，加 `--decode` 可用 FFmpeg 逐个完整解码视频。
- 自动演练用本机 Chrome 和 Node 22。先 `npm --prefix tools ci`，在 `tools` 目录执行 `npx playwright install ffmpeg`，再在根目录 `node tools/record.mjs --smoke`。加 `--materials`、`--finance`、`--directory`、`--ledgers` 或 `--foundation` 可分别只演练第四、五、六、八、九课，`--departments` 单独演练双窗口冲突和部门归档，`--api` 演练第十课的业务拒绝和会话失效，`--access` 演练第十一课的多角色授权、客户备注与导出、配置和权限变更记录。移除 `--smoke` 可重录 `docs/videos` 和截图，会覆盖同名演示文件。要求 18937 端口空闲；脚本自己启动临时 Java 应用，随机生成演示密码，使用内存库，测试结束关闭应用。仅使用虚构数据。

## 服务端接口

GET `/api/me` 取身份，GET `/api/state` 取可见记录、指标与审计。POST 使用同源请求、JSON 和 `X-Leen: 1`；保留会话 Cookie。不允许跨域携带凭据。不要为任意来源开启跨域访问。`/api/login` 接收 username、password，`/api/logout` 接收空对象。会话闲置 30 分钟过期。

`POST /api/actions` 的动作与字段见 `web/src/features/各业务域/feature.ts` 中的 `actions`，例如 [CRM](../web/src/features/crm/feature.ts)；例如新建商机传 `{"action":"lead","title":"云杉精工","detail":"精密传动轴","qty":100,"amount":26000}`，成交传 `{"action":"win","id":1}`（使用实际返回的商机编号）。成功返回目标单据，400 表示参数问题，401 要求登录，403 表示权限不足或请求头缺失，409 表示状态冲突。写入后重新拉取 `/api/state`，获得关联单据和最新统计。

### 扩展接口示例

所有业务写入仍走 `POST /api/actions`，须登录、携带会话和 `X-Leen: 1`。以下编号仅为占位，替换为本次操作得到的单号。

- `factory` 用 `{"action":"device","title":"主轴测点","detail":"温度（℃）","qty":75}` 登记测点，再用 `{"action":"sample","id":42,"qty":81}` 上报测点 42。值严格大于上限时，采样和报修同事务生成。这个接口适合本地模拟，真实网关需要独立设备身份与去重机制，不要把员工密码部署到设备。
- `factory` 用 `{"action":"replace","id":18}` 对已报废隔离单发起补产，不能传任意补产数量。`schedule` 的 `id` 是待排产订单号，产能和版本从系统读取。
- `manager` 用 `{"action":"collect","id":2,"amount":10000,"detail":"SK-001"}` 对已结订单登记回款。`office` 用 `pay` 和原采购单号登记付款。币种为人民币，金额为元，最多两位小数。
- `POST /api/ask` 和 `POST /api/support` 均接收 `{"question":"问题正文"}`，返回 `answer` 和 `mode`。前者用于经营指标，后者用于知识库；询问不会自动创建客服工单。

## Spring AI

默认 `LEEN_CHAT=none`，本地规则回答库存、合格率或返回汇总。要启用模型，使用部署环境注入以下变量，再重启：

- `LEEN_CHAT=openai`，`SPRING_AI_OPENAI_API_KEY` 从部署平台的秘密管理服务提供，切勿放入代码、截图、前端或提交历史。
- `LEEN_AI_URL` 为兼容服务根地址，默认 `https://api.openai.com`，由客户端追加 `/v1/chat/completions`。`LEEN_MODEL` 默认 `gpt-4o-mini`，可改为供应商支持的模型代号。
- **经营问数**：启用聊天模型后，点击「经营问数」会将提问原文与当前用户可见的汇总数字发送给配置的模型服务。不会附带员工档案、客户名或单据正文。缺料种数、待收批数、待领单数、累计返工数属于汇总数字；物料编码和缺口明细由服务端在收到回答后本地追加，最多十项，不由系统附加到模型请求。若用户自行在问题中写入编码，仍会随问题发送。模型失败时回到本地指标摘要。
- **知识问答**：即使已开启经营问数，客服仍默认本地检索。只有同时开启聊天模型并设置 `LEEN_SUPPORT_AI=true`，命中时才外发问题以及最相关的一条已发布知识的标题、正文，不附加草稿、客服工单或其他业务记录。无匹配不调用模型，调用失败回到本地原文。仅发布适合全员阅读且允许按此策略处理的内容。
- 模型调用可能产生费用。问题原文也会外发，不得包含个人资料或秘密。模型不执行 SQL、审批或库存操作，回答需人工核对。响应标明 `spring-ai` 或 `local`。自动化测试用本机模拟服务验证发送内容，演示录制关闭模型。

## PostgreSQL 和容器

安装 Docker Compose v2，使用安全方式设置 `DB_PASSWORD` 和岗位密码，执行 `docker compose up --build -d`。服务仅映射在宿主机 127.0.0.1:8080，数据库不映射宿主端口。`docker compose logs suite` 看启动状态；`docker compose down` 停止并保留卷。不要对需保留的数据库使用 `down -v`。

非容器部署可指定 `DB_URL=jdbc:postgresql://主机:5432/leen`、`DB_USER`、`DB_PASSWORD`。Flyway 启动时执行版本化迁移；已执行的迁移不可回改。生产建议分离迁移与运行数据库账户。

`LEEN_DEMO_PASSWORD` 仅限隔离的本地演示。其他环境移除它，为 `LEEN_PASSWORD_ADMIN`、`LEEN_PASSWORD_MANAGER`、`LEEN_PASSWORD_OFFICE`、`LEEN_PASSWORD_SALES`、`LEEN_PASSWORD_FACTORY`、`LEEN_PASSWORD_QUALITY`、`LEEN_PASSWORD_WAREHOUSE`、`LEEN_PASSWORD_VIEWER` 分别设置不同的高强度密码，长度至少 12 个字符、最多 72 个 UTF-8 字节。每个内置岗位仍有一个部署账号。个人经办请由管理员在「组织与权限」中另行建号，避免多人共用账号；真实运营还要完善身份校验、凭据轮换和离职交接。

## 生产准入清单（尚需在目标环境完成）

1. 明确订单缺口、补产、返工、撤销、金额精度、审批层级和数据留存规则，由业务负责人验收。不把当前采购到货当作原料入库或付款凭证。
2. 完善企业身份源接入、登录限流、多因素认证和跨组织隔离验证，评审对外 AI 数据策略及日志脱敏。反向代理终止 TLS，设置 `LEEN_HTTPS=true` 并限制服务监听和请求体积。
3. PostgreSQL 定期备份并加密异地保存。在新库执行恢复演练，核对订单、批次和库存，再切换流量。升级前保留上一版制品和数据快照；不要只回退代码而忽略迁移兼容性。
4. 为并发报工、超时重试、批量查询做压测，补充幂等令牌、告警、审计归档与故障演练。多实例需处理共享会话。按环境核验 CI、镜像和数据库版本后再上线。
