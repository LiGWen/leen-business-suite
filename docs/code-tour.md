# 源码阅读指南：从一次报工开始

这是一套模块化单体应用，所有模块在一个 Spring Boot 进程内运行，使用同一数据库。先运行[第一课](handbook.md)到「生产执行 → 开工」，在 IDE 里按下面的顺序下断点。在 IntelliJ IDEA 打开仓库根 `pom.xml` 并重新加载 Maven，选择 JDK 21。Java 根包为 `com.leen.suite`，在 [backend](../backend) 展开各模块的 `src/main/java`。以仓库根为运行目录，启动类为 [Application](../backend/leen-app/src/main/java/com/leen/suite/Application.java)。项目边界、单模块测试与加功能练习见[模块开发指南](modules.md)。

## 1. 为什么「生产中」才有报工按钮？

1. 打开 [制造域的 feature.ts](../web/src/features/manufacturing/feature.ts)，查 `key: 'mes'`。这里定义模块名称、单据类型、指标卡和空列表提示。生产执行展示订单、工单、检验批和隔离单。
2. 在 [同一文件的 actions](../web/src/features/manufacturing/feature.ts) 找 `report`：它只匹配生产执行里的「生产中」工单，输入字段是本次报工数量 `qty`。[rowActions](../web/src/app/catalog.ts) 从服务器返回的动作列表开始筛选，不能给自己增加权限。
3. [RecordTable.vue](../web/src/app/RecordTable.vue) 先筛选、分页，再算当前页每张单的按钮。点击「报工」后，[ActionDialog.vue](../web/src/app/ActionDialog.vue) 从 [records.ts](../web/src/shared/records.ts) 的索引读取剩余数。100 件工单已经报了 60 件，输入上限就是 40，不是 100。
4. [useWorkbench.ts](../web/src/app/useWorkbench.ts) 的 `save` 调用 [api.ts](../web/src/shared/api.ts) 发送动作名、工单编号和数量。账号、岗位从会话获取，不由表单填写。成功后重新加载整份工作台快照，更新检验批和累计报工数。

## 2. 两人同时提交最后 40 件怎么办？

在 [SuiteApi.action](../backend/leen-app/src/main/java/com/leen/suite/app/SuiteApi.java) 看 HTTP 入口，在 [Workflow.execute](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 看事务边界。一次请求按以下顺序执行：

1. [ActionRequest](../backend/leen-app/src/main/java/com/leen/suite/app/ActionConverter.java) 在 HTTP 入口校验字段，MapStruct 转为 [Command](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/Command.java) 规范化输入并按动作检查业务值，[AccessPolicy](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/AccessPolicy.java) 判断当前账号能否报工。基础销售岗位没有 `report` 权限。个人账号若切换为自定义角色，[AccessResolver](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccessResolver.java) 按本次请求读取角色和部门，工作流同时检查动作与工单经办人范围，见[权限课](access.md)。
2. [ActionRegistry](../backend/leen-app/src/main/java/com/leen/suite/app/ActionRegistry.java) 在启动时收集各域的动作。这里把 `report` 交给 [Production.report](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/Production.java)。[MybatisLedger.lock](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/MybatisLedger.java) 用 `SELECT … FOR UPDATE` 锁定原工单，并检查单据类型和当前状态。
3. `Production.split` 在拿到锁后重新计算可报数。先完成的一笔把工单改成「已完工」并创建 40 件待检批，另一个请求拿到锁时发现状态不再是「生产中」，返回冲突。若第一笔只报了 30 件，第二笔会按剩余 10 件重新校验。
4. `MybatisLedger.audit` 保存真实经办账号、动作和结果单号，`Row.mask` 处理返回值。任一步抛出运行时异常，整笔事务回滚。行锁防超量，不会自动识别所有重复请求，网络超时后应先刷新核对。

练习：分别报工 60、40，点检验批编号向上看来源。然后在 [FlowTest](../backend/leen-app/src/test/java/com/leen/suite/app/FlowTest.java) 搜索 `report`，对照正常、超量和并发场景。调试时不要连接业务库。

## 3. 换岗位后为何要重新登录？

- [AccountLookup](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccountLookup.java) 区分内置账号和个人账号。[AccountController](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccountController.java) 登录后只返回界面所需字段。`role` 决定动作，`username` 标识经办人，`department` 只作归属展示。
- [DirectoryPanel.vue](../web/src/features/identity/DirectoryPanel.vue) 提交个人账号变更，[DirectoryService](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryService.java) 用一条更新同时修改岗位、部门、状态和账号版本。旧会话持有旧版本，[SessionRevisionFilter](../backend/leen-identity/src/main/java/com/leen/suite/identity/SessionRevisionFilter.java) 在下次请求授权前使其失效。重新启用时版本也不会倒退。
- [Sales](../backend/leen-crm/src/main/java/com/leen/suite/crm/application/Sales.java) 查原商机经办权，[Approvals](../backend/leen-operations/src/main/java/com/leen/suite/operations/Approvals.java) 按真实账号禁止自审。[DashboardQuery](../backend/leen-reporting/src/main/java/com/leen/suite/reporting/DashboardQuery.java) 对可见数据再做岗位与经办人过滤。对应测试见 [DirectoryTest](../backend/leen-app/src/test/java/com/leen/suite/app/DirectoryTest.java)。

## 4. 追一笔领料成本

沿用[第五课](finance.md)，4 台双联阀组共消耗 20 个密封圈。按以下顺序阅读：

- [BillOfMaterials](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/BillOfMaterials.java) 固定子件版本并展开同编码原料。[Planning](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/Planning.java) 建工单，[Materials.reserve](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/Materials.java) 预留整套原料。此时可用量减少，在库还没减少。
- 仓库实际领用后，[CostBooks](../backend/leen-finance/src/main/java/com/leen/suite/finance/CostBooks.java) 按全部审计事件回放收料和领料。25 个共 500 元，领走 20 个计 400 元，余 100 元。关注 `Stock.take`：最后领完时取走剩余账面价值，避免几次取整后库存数量为零却仍有金额。
- [Finance](../backend/leen-finance/src/main/java/com/leen/suite/finance/Finance.java) 汇总借贷发生额和余额，[FinancePanel.vue](../web/src/features/finance/FinancePanel.vue) 负责展示。不按页面最近 100 条审计计算历史成本，相关回归测试见 [UpgradeTest](../backend/leen-app/src/test/java/com/leen/suite/app/UpgradeTest.java)。

## 5. 给维护者的约定

- 新动作先定义可操作岗位、单据状态、原单归属、数量或金额上限，再写处理逻辑。在业务类实现 [ActionModule](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/ActionModule.java) 并注册处理方法，集中授权仍由 `AccessPolicy` 维护，不把 SQL 写进控制器或 Vue 模板。
- 新增业务表使用下一个 Flyway 迁移编号。已发布的迁移不可原地修改。共享类型放 `web/src/shared`，菜单与表单字段放对应业务域的 `feature.ts`。独立交互用独立组件。
- 类注释说明职责；在锁顺序、金额舍入、权限例外、返工复用等位置解释原因。不要用注释重复变量赋值。规则改变时同时更新测试与课程。
- 在根目录运行 `npm --prefix tools ci`，再执行 `npm --prefix tools run format:check`。需要统一格式时运行 `npm --prefix tools run format`。完整构建、课程回归和可选的 PostgreSQL 测试见[运行手册](operations.md)。
