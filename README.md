# Leen 智造 · 企业业务套件

一家零部件厂接了 100 件订单，报工 100 件，只检出 98 件合格品。仓库把这 98 件全发完了。欠客户的 2 件怎么办？货到没到，钱收齐了吗？

**v0.12.0** 用 21 个业务菜单、一个 Spring Boot 应用和一个 Vue 工作台演示从销售、备料、制造、检验、返工、补产到签收、收付款和订单成本核算的全过程。配有 70 段带中文字幕的无声浏览器实录。代码、文档和演示采用 [MIT 许可](LICENSE)。

**本版新增：[第十一课：组织、动态角色与数据权限](docs/access.md)**。用两个角色实现「只能维护自己的客户，可以查看本部门费用」。升级前先备份数据库，确认 [V12–V14 迁移与回退步骤](docs/operations.md)。原账号默认保留基础岗位。

[部门更名、冲突与归档恢复](docs/directory.md) · [MyBatis-Plus 插件与审计](docs/persistence.md)

[第九课：请求追踪与操作日志](docs/foundation.md) · [项目发展记录](CHANGELOG.md) · [数据库字典](docs/database.md)

**[第八课：客户档案与库存流水](docs/ledgers.md)**。同一客户跟进两次，合同额会不会算两遍？排产预留会不会提前扣库存？用一张订单核对从销售到发货的每个数量。

**开发入口：[模块开发指南](docs/modules.md) · [后端 11 个 Maven 模块](backend/) · [前端 8 个业务域](web/src/features/)**。打开根 `pom.xml` 即可导入全部工程。各业务域按职责拆分，仍然部署一个应用。

**实操入口：[第六课：组织与权限](docs/directory.md) · [源码阅读指南](docs/code-tour.md)**。两名销售能否互相修改商机？调岗后，原来的浏览器还能继续操作吗？跟着课程演练，再从界面追到后端校验和数据库。

[第五课：多级用料、订单成本和财务核对](docs/finance.md) · [第四课：物料需求计划（MRP）与返工实操](docs/materials.md) · [分支与版本维护](docs/branches.md)

[第一课：基础操作](docs/handbook.md) · [第二课：补产与扩展模块](docs/advanced.md) · [市场选型](docs/market.md) · [技术与部署](docs/operations.md) · [操作视频目录](docs/videos/) · [自动构建](.github/workflows/verify.yml)

![订单管理：100 件已经发货并签收](docs/oms.png)

这是单组织、小数据量的教学与业务验证版，支持基础岗位和自定义多角色两种授权模式。已有事务、岗位鉴权、操作审计和数据库迁移；未完成生产环境的容量、安全、容灾或业务合规验收。只使用虚构数据。ERP 是套件内的业务和收付款台账，不操作银行账户，也未连接外部 ERP。

## 本地启动

需要 JDK 21、Maven 3.6.3+（推荐 3.9）、Node.js 22.13+（22 系列） 和 npm。将 `JAVA_HOME` 指向 JDK 21。首次构建需联网下载依赖。

Windows PowerShell：在仓库根执行 `./demo.ps1 -Rebuild`，按提示设置本次演示密码（12–72 个 ASCII 字符，不回显）。后续未改代码时执行 `./demo.ps1`。密码至少 12 个字符、不能全为空白，按 UTF-8 编码最多 72 字节。输入不合规时会提示重输，无需重新构建。若提示 `Invalid LEEN_PASSWORD_...`，请修正对应的独立岗位密码或取消该变量后重试，独立岗位密码优先于演示密码。H2 数据在 `data/`，重启保留。**从 v0.1–v0.7 升级时先停服务、备份数据目录，再重新构建**，应用启动会自动执行增量迁移。

macOS / Linux，在 Bash 中执行：

```bash
npm --prefix web ci && npm --prefix web run build && mvn -B clean package
read -rs -p 'Local demo password (12-72 ASCII characters): ' LEEN_DEMO_PASSWORD
export LEEN_DEMO_PASSWORD
java -jar backend/leen-app/target/leen-suite-0.12.0.jar
```

打开 [http://127.0.0.1:8080](http://127.0.0.1:8080)，首次可用 `admin` 浏览。下方每个步骤标出了推荐账号；8 个内置岗位账号在本机演示模式共用刚才设置的密码，个人账号有独立密码。换岗请先退出再登录，多人演练点击顶部刷新。左侧菜单可滚动，点击单号可追溯上游。PostgreSQL、独立岗位密码和模型配置见[部署说明](docs/operations.md)。

## 第一课：接单到发货

请按顺序使用全新演示库；步骤 6 和 8 都需要第 9 步审批。视频在 GitHub 上不能直接播放时，打开文件后点 **Download raw file**。

1. **客户关系 CRM** · `sales` [商机跟进与成交](docs/videos/crm.mp4) — 新建「云杉精工 / 精密传动轴」，100 件、26000 元，记录跟进后确认成交。
2. **制造执行 MES** · `factory` [生产执行](docs/videos/mes.mp4) — 对待排产订单点排产、开工、报工 100 件，生成检验批。
3. **质量管理 QMS** · `quality` [检验与处置](docs/videos/qms.mp4) — 合格数 98，原因「端面划痕」，将隔离的 2 件报废。
4. **仓储管理 WMS** · `warehouse` [入库与分批发货](docs/videos/wms.mp4) — 98 件入库，先发 60 再发 38，库存归零，但欠交 2 件。
5. **设备维护 EAM** · `factory` [报修与修复](docs/videos/eam.mp4) — 登记车床故障，再填写维修结果，核对待维修数。
6. **办公协同 OA** · `sales` [申请费用](docs/videos/oa.mp4) — 申请 320 元客户回访费用，等待他人审批。
7. **人力资源 HRM** · `office` [人员变动](docs/videos/hrm.mp4) — 登记虚构员工，追加调岗记录，再登记离职并保留档案。
8. **供应采购 SRM** · `office` [采购申请](docs/videos/srm.mp4) — 采购 10 件轴承，总额 1200 元。第 9 步后回到此页[确认到货](docs/videos/srm-arrival.mp4)。
9. **企业业务平台 BIP** · `manager` [集中审批](docs/videos/bip.mp4) — 审核费用和采购，填写意见，回看操作日志。禁止自审。
10. **商业智能 BI** · `manager` [核对履约](docs/videos/bi.mp4) — 点击发货单追溯，问「当前合格率是多少？」此时应为 98%。

## 第二课：补产、交付和结算

先回到生产执行，`factory` 从已报废的隔离单[发起补产并报工 2 件](docs/videos/mes-replace.mp4)，`quality` [重新检验](docs/videos/qms-replace.mp4)，`warehouse` [入库并补发](docs/videos/wms-replace.mp4)。这时累计报工 102 件，合格并发出 100 件，签收仍为 0。

11. **运输管理 TMS** · `warehouse` [派车与签收](docs/videos/tms.mp4) — 为 60、38、2 件的三张发货单分别登记承运商、运单号和签收回执。
12. **订单管理 OMS** · `sales` [确认结单](docs/videos/oms.mp4) — 核对同一订单的订购、已发、签收数量均为 100，确认结单。
13. **企业资源计划 ERP** · `office` [采购付款](docs/videos/erp-pay.mp4)，`manager` [分次回款](docs/videos/erp.mp4) — 到货采购登记 1200 元付款；已结订单登记 10000 和 16000 元两次收款。两张原单的未结余额都应为 0。

![资源与结算：按原单核对收付款](docs/erp.png)

## 第三课：排程、设备、审批与客服

14. **产品生命周期管理 PLM** · `factory` [发布产品版本](docs/videos/plm.mp4) — 为「精密传动轴」录入物料和工艺说明，发布 V1。同名新版发布后旧版归档。
15. **高级计划与排程 APS** · `sales` [追加一笔 80 件订单](docs/videos/crm-repeat.mp4)，先别手工排产。`factory` [配置并自动排程](docs/videos/aps.mp4) — 两条空闲产线日产能 20、40 件，系统选择后者并预留两天。
16. **工业物联网 IoT** · `factory` [测点采集与告警](docs/videos/iot.mp4) — 登记上限 75，分别上报 68、81。第二次触发报修，到设备维护处理。实录使用手动上报，未接真实设备。
17. **业务流程管理 BPM** · `admin` [设置双审门槛](docs/videos/bpm.mp4) 1000 元；`sales` [申请恰好 1000 元](docs/videos/oa-dual.mp4)，`manager` [初审](docs/videos/bip-first.mp4)，`admin` [复核](docs/videos/bip-final.mp4)。
18. **企业 AI 知识库与客服** · `manager` [发布知识并提问](docs/videos/ai.mp4)，核对来源编号。`office` [转人工](docs/videos/ai-ticket.mp4)，`sales` [答复工单](docs/videos/ai-reply.mp4)。默认本地文本检索，可单独启用 Spring AI 生成回答。

[扩展操作手册](docs/advanced.md) 包含每一步的前置条件、常见错误、验收题和实现原理。

## 第四课：备料、领料与返工

19. **物料需求计划 MRP** — 按单件用料计算订单需求，查看缺口、申请采购，并在排产时预留原料。

本课可以单独使用新库。前 29 段为 v0.2 课程实录，以下 12 段为 v0.3 新录制，旧版菜单或文字可能与当前版本略有不同。

1. `factory` [在产品草稿添加用料](docs/videos/plm-materials.mp4)：微型齿轮箱每台消耗 2 个 BR-02 轴承，发布后由 `sales` [接单 10 台](docs/videos/crm-materials.mp4)。
2. `office` [查看缺口并申请采购](docs/videos/mrp-materials.mp4)，`manager` [询问缺料并审批](docs/videos/bi-materials.mp4)。系统预填 20 件，请先检查已有采购。
3. `office` [确认到货](docs/videos/srm-materials.mp4)，`warehouse` [原料收料](docs/videos/wms-materials.mp4)。到货不代表入库。
4. `factory` [自动排程并预留](docs/videos/aps-materials.mp4)，`warehouse` [工单领料](docs/videos/wms-issue.mp4)，`factory` [开工报工](docs/videos/mes-materials.mp4)。
5. `quality` [检验后转返工](docs/videos/qms-rework.mp4)，`factory` [对原件返工](docs/videos/mes-rework.mp4)，`quality` [复检放行](docs/videos/qms-recheck.mp4)。本单报工 11 台次，合格 10 台，实际领料 20 件。

![物料需求与缺口](docs/mrp-materials.png)

## 第五课：多级物料清单、生产成本与财务核对

20. **成本与财务 FIN** — 给经理和管理员提供订单成本、业务分录、科目发生额、销售应收、采购应付和收付净额。以下 16 段为 v0.4 实录。推荐新库，详细步骤与核算规则见[第五课](docs/finance.md)。

1. `factory` [发布阀芯组件](docs/videos/plm-valve.mp4)，[在双联阀组中引用子件](docs/videos/plm-nested.mp4)。每台用 2 套阀芯，每套用 2 个密封圈，总装另用 1 个。`sales` [接单 4 台](docs/videos/crm-cost.mp4)，总价 1500 元。
2. `office` [合并需求并采购](docs/videos/mrp-cost.mp4)：需 20 个，买 25 个共 500 元。`manager` [审批](docs/videos/bip-cost.mp4)，`office` [确认到货、支付 300 元](docs/videos/srm-cost.mp4)，`warehouse` [原料入库](docs/videos/wms-cost.mp4)。
3. `factory` [排产预留](docs/videos/mes-cost.mp4)，`warehouse` [领用 20 个](docs/videos/wms-value.mp4)，`factory` [开工报工](docs/videos/mes-finish.mp4)。`manager` 在销售结单前[录入加工费 150 元](docs/videos/fin-cost.mp4)，核对领料 400 元、剩余库存 100 元。
4. `quality` [检验放行](docs/videos/qms-cost.mp4)，`warehouse` [成品入库、发货和签收](docs/videos/wms-deliver.mp4)，`sales` [核对结单](docs/videos/oms-cost.mp4)。`manager` [登记回款 900 元](docs/videos/erp-cost.mp4)，[核对毛利、借贷分录与科目发生额](docs/videos/fin-books.mp4)。

本单估算毛利 950 元，未收 600 元，采购未付 200 元，收付净额 600 元。加工费按应计未付处理，收付净额不是利润。

![财务分录与原单核对](docs/fin-books.png)

## 第六课：部门、个人账号与权限

21. **组织与权限 IAM** — 在同一岗位下区分不同经办人。下面 3 段为 v0.5 实录，更多练习见[第六课手册](docs/directory.md)。

1. `admin` 打开「组织与权限」，[建立华南销售部和个人账号](docs/videos/iam-directory.mp4)，给 `sales.demo` 分配销售岗位。人事入职不会自动开通账号。
2. 用隐私窗口登录 `sales.demo`，[新建 2 件、总价 300 元的商机](docs/videos/crm-personal.mp4)，确认经办人是个人账号而不是岗位名。另一个销售不能接管该商机。
3. `admin` [停用账号并核对管理日志](docs/videos/iam-access.mp4)。原窗口下次访问受保护接口时需重新登录；重新启用后历史单据保留。本课用基础岗位；按部门限制数据请继续[第十一课](docs/access.md)。
4. `admin` [用两个窗口更名、归档和恢复部门](docs/videos/iam-departments.mp4)。旧版本保存返回 409，空部门可归档，恢复后保留原编号。详见[操作步骤](docs/directory.md)。

![组织与权限：部门、个人账号和登录记录](docs/iam-directory.png)

## 第七课：独立调试模块

用 [IDEA 导入与调试指南](docs/modules.md) 单独运行 `leen-crm` 的测试，再跟一次成交请求，了解模块边界与跨域事务。

## 第八课：客户档案与库存流水

本课可单独用新库完成。详见[操作手册与分层代码导读](docs/ledgers.md)。

1. `sales` [同一客户建两笔商机](docs/videos/crm-customers.mp4)，跟进两次，只成交第一笔。客户档案应显示 1 张订单、合同额 800 元。
2. `factory` [排产、开工、报工 10 件](docs/videos/mes-ledger.mp4)，`quality` [检验放行](docs/videos/qms-ledger.mp4)。放行不等于入库。
3. `warehouse` [入库 10 件、发出 6 件](docs/videos/wms-movements.mp4)，按「定位销套」搜索库存流水。核对 +10、−6，点击发货单号追到订单。

![按品名查询实物收发](docs/wms-movements.png)

## 第九课：通过请求编号定位操作

`admin` 进入「组织与权限」，[新建部门并重复提交](docs/videos/iam-operations.mp4)。复制报错里的请求编号，在「操作日志」查询；再按 `department.create` 比较成功和失败。详见[框架讲解与调试步骤](docs/foundation.md)。

## 第十课：统一接口与 MapStruct 转换

[分辨业务拒绝与登录失效](docs/videos/iam-api.mp4)。工作台显示具体错误码和请求编号，旧客户端保留原有响应格式。见[接口教程](docs/api.md)。

## 第十一课：组织与动态权限

[按步骤练习](docs/access.md)。先用 `admin` 配置，再用独立隐私窗口登录个人账号，核对哪些记录能看、哪些按钮能用。

1. [建立部门树、任职与多角色授权](docs/videos/iam-roles.mp4)：在「组织与权限」给渠道顾问授予本人客户和本部门费用查询，调整客户菜单目录、显示名称和内部路径。
2. [核对客户备注和导出权限](docs/videos/crm-grants.mp4)：个人账号新增、修改、删除备注，导出当前页有权限的客户；验证不能成交或发起费用申请。
3. [维护字典、参数并核对撤权历史](docs/videos/iam-options.mp4)：增加报销事由、设置单笔费用上限、刷新缓存，撤销渠道业务并核对变更前后值。

## 技术栈和源码入口

首次看代码建议按[源码阅读指南](docs/code-tour.md)走一遍「报工 100 件」：从 Vue 按钮到 Java 事务、数据库行锁和自动化测试。

- **Java 21、Spring Boot 3.5、MyBatis-Plus 3.5.19**：[leen-app](backend/leen-app) 负责装配、事务和共享单据仓储。[leen-persistence](backend/leen-persistence) 统一审计字段和分页适配，启动层负责插件装配。普通单表操作使用 `BaseMapper`，多表查询与加锁使用模块内的 Mapper XML。[持久层设计与调试](docs/persistence.md)。[leen-kernel](backend/leen-kernel) 定义授权、业务命令和存取接口。[leen-identity](backend/leen-identity) 管理 Spring Security 会话和个人账号。Flyway 支持 H2 和 PostgreSQL。
- **业务处理**：[客户关系](backend/leen-crm) 管商机与成交，[制造](backend/leen-manufacturing) 管产品版本、原料、排程、生产、检验与仓储，[企业运营](backend/leen-operations) 管审批和人事，[履约](backend/leen-fulfillment) 管运输与结单，[财务](backend/leen-finance) 管收付款、移动加权成本与订单核算。
- **报表与 Spring AI 1.1**：[leen-reporting](backend/leen-reporting) 先过滤可见记录再汇总。[leen-ai](backend/leen-ai) 分开处理经营问数和知识客服。默认无需密钥，本地规则和检索均不等于模型推理。接入前先阅读[数据外发说明](docs/operations.md)。
- **Vue 3、TypeScript、Vite**：[app](web/src/app) 负责工作台装配，[features](web/src/features) 按业务域维护菜单、表单、按钮条件和专属面板，[shared](web/src/shared) 只放复用代码。生产构建由 Java 同源提供页面和接口。

验证：`npm --prefix web ci`、`npm --prefix web run build`、`mvn -B clean verify`。另装 Chrome 和录制工具后执行 `node tools/record.mjs --smoke` 可用隔离内存库重走全部实操。详见[运行手册](docs/operations.md)。第三方框架与工具遵循其各自许可，本仓库不含商业模型、真实企业数据或其他 ERP 仓库的代码。
