# 第七课：从一个商机看懂模块化工程

工程按职责分成 11 个 Maven 子模块。21 个业务菜单对应 8 个业务域，另有共享契约 `leen-kernel`、持久层支持 `leen-persistence` 和启动工程 `leen-app`。菜单服务于岗位，模块服务于代码维护；一个业务域可以有多个菜单。仍然启动一个 Spring Boot 进程、连接一个数据库。

## 1. 在 IntelliJ IDEA 导入和运行

1. 选择 **File → Open**，打开仓库根的 [pom.xml](../pom.xml)，选择作为项目打开。在 Project Structure 中选择 JDK 21，Maven 的导入和运行也使用 JDK 21。
2. 如果已经打开旧工程，在 Maven 窗口点 **Reload All Maven Projects**，切到 Project 视图展开 `backend`。旧根 `src/main/java` 不再用作源码根；不要把整个 `backend` 标记为 Sources Root。
3. 仓库根运行 `npm --prefix web ci`、`npm --prefix web run build`。在 [Application.java](../backend/leen-app/src/main/java/com/leen/suite/Application.java) 运行配置中选择 `leen-app` 的类路径，工作目录设为仓库根，配置本机演示用 `LEEN_DEMO_PASSWORD`，不要提交运行配置。也可直接在 Windows 根目录用 `./demo.ps1 -Rebuild` 启动。
4. 打开本机 8080 端口。若单独调试 Vue，在另一个终端运行 `npm --prefix web run dev`，使用 Vite 输出的地址访问。**切换运行目录会改变默认 H2 数据路径**，遇到空库应先确认工作目录，不要重复录入业务数据。

## 2. 做一次独立构建

在仓库根运行 `mvn -B -ntp -pl :leen-crm -am test`。`-pl` 指定客户关系模块，`-am` 同时构建其工程内依赖。观察 Maven 最后的 Reactor Summary：只出现父工程、`leen-kernel`、`leen-persistence` 和 `leen-crm`。这次不启动其他业务域，不连接业务数据库。

打开 [SalesTest](../backend/leen-crm/src/test/java/com/leen/suite/crm/application/SalesTest.java)，调试成交用例。测试用模拟的 [SalesRepository](../backend/leen-crm/src/main/java/com/leen/suite/crm/repository/SalesRepository.java) 检查调用顺序：先锁定原商机，再标记成交，最后只用商机编号和实际经办人生成订单。实际报价复制、行锁、数据库事务与跨域协作用完整构建验证。

## 3. 从界面跟到业务方法

1. 用 `sales` 创建一笔商机，产品「传动轴」、20 件、总额 500 元。打开 [CRM 的 feature.ts](../web/src/features/crm/feature.ts) 找 `win`，确认按钮只出现在「跟进中」的商机。工作台在 [catalog.ts](../web/src/app/catalog.ts) 组装各域并筛选当前岗位的操作。
2. 在 [Workflow.execute](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 和 [Sales.update](../backend/leen-crm/src/main/java/com/leen/suite/crm/application/Sales.java) 设断点，点「确认成交」。前者负责授权、事务、审计和脱敏；后者锁定商机、检查经办人并生成待排产订单。动作与方法的对应关系在 `Sales.register`，启动时由 [ActionRegistry](../backend/leen-app/src/main/java/com/leen/suite/app/ActionRegistry.java) 收集。
3. 换 `factory` 打开生产执行。销售模块不直接调用制造模块，而是留下「待排产」订单。手工排产进入 [Planning.schedule](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/Planning.java)。开工后报 12 件、再报 8 件，观察 [Production](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/Production.java) 如何按工单余额拆成两个检验批。两个请求并发时的判定见[源码阅读指南](code-tour.md)。
4. 从 [DashboardQuery](../backend/leen-reporting/src/main/java/com/leen/suite/reporting/DashboardQuery.java) 看刷新后的工作台。先过滤可见记录，再计算经营指标、用料和管理核算。只读快照和写事务分开，模型调用不会占用这次读事务。

## 4. 改功能应该去哪？

- [第十课](api.md) 说明 HTTP 请求与视图、业务对象、数据库实体的边界。`leen-app` 和 `leen-identity` 中的 MapStruct 代码在编译时生成，不提交 `target`。导入 IDE 后如果找不到实现类，重新加载 Maven，打开注解处理或委托 Maven 编译。
- [leen-kernel](../backend/leen-kernel) 维护 `Command`、`Row`、`Ledger`、`ActionModule` 和统一岗位策略。它不依赖具体业务实现。数据库适配器 [MybatisLedger](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/MybatisLedger.java) 位于启动工程。
- [leen-persistence](../backend/leen-persistence) 只放审计基类、分页适配等通用存储能力，不依赖其他工程模块。插件装配留在 `leen-app`，业务实体和 Mapper 留在各业务域。
- [leen-identity](../backend/leen-identity) 管账号、部门、会话；[leen-crm](../backend/leen-crm) 管商机、跟进和转单；[leen-operations](../backend/leen-operations) 管人事、费用、采购申请与审批。
- [leen-manufacturing](../backend/leen-manufacturing) 包含产品版本、排程、原料、工单、检验、仓储和设备。采购到货与原料批生成在 `Materials.arrive`；采购申请则通过 [PurchaseRequest](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/PurchaseRequest.java) 交由运营域审核。[PurchaseConfiguration](../backend/leen-app/src/main/java/com/leen/suite/app/PurchaseConfiguration.java) 在启动时连接两端，制造域不引用 `Approvals`，关联写入失败时采购单一起回滚。
- [leen-fulfillment](../backend/leen-fulfillment) 管运输与结单；[leen-finance](../backend/leen-finance) 管收付款、加工费、成本回放与余额。发货不是签收，结单也不是收款。
- [leen-reporting](../backend/leen-reporting) 汇聚跨域数据；[leen-ai](../backend/leen-ai) 分开处理经营问数、知识检索与人工工单；[leen-app](../backend/leen-app) 装配应用、管理数据库迁移和跨域测试。它是唯一的可执行模块。
- Vue 的 [features](../web/src/features) 与 8 个业务域同名。在 `feature.ts` 中定义菜单、表单和操作条件；复杂交互以组件同目录存放。[app](../web/src/app) 协调页面和请求，[shared](../web/src/shared) 放数据契约、通用请求及索引。各域不直接导入其他业务域的组件。

## 5. 练习：增加一个写动作时改哪些地方？

以给商机增加「暂缓跟进」为练习，当前演示未提供这个动作。先约定哪些岗位能办、是否必须本人、允许从什么状态进入、如何恢复以及重复提交的结果。先写测试，再在 CRM 域注册动作和实现状态变化；在 `AccessPolicy` 配置授权，在 [AccessCatalog](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccessCatalog.java) 的 CRM 页面登记允许配置的按钮，在 CRM 前端定义按钮和表单。用[第十一课](access.md)验证只有菜单权限时无法写入。无需改全局分发逻辑。若新增表或字段，在 `leen-app` 新建下一份 Flyway 脚本，不改已有 V1–V14。单表操作优先使用 `BaseMapper`，跨表聚合和锁查询使用[模块内 Mapper XML](persistence.md)，请求入参、操作审计与变更归档见[第九课](foundation.md)。跟着[第八课](ledgers.md)看如何把客户、商机和跟进拆成独立表，并约束 CRM 模块内部的依赖方向。

提交前运行 `npm --prefix web run build`、`mvn -B clean verify`，再按[运行手册](operations.md)做浏览器回归。

- [ModuleBoundariesTest](../backend/leen-app/src/test/java/com/leen/suite/app/ModuleBoundariesTest.java) 用 ArchUnit 检查编译后的 Java 类依赖。例如 CRM 直接引用制造实现，即使添加了 Maven 依赖，测试也会失败。
- [ActionRegistryTest](../backend/leen-app/src/test/java/com/leen/suite/app/ActionRegistryTest.java) 防止重名和未知动作；[FlowTest](../backend/leen-app/src/test/java/com/leen/suite/app/FlowTest.java) 核对所有岗位可写动作与注册列表完全一致。只读问答不在写列表内。
- 前端构建运行[依赖检查](../web/scripts/check-boundaries.mjs)，检查 `shared` 和各 `features` 中的相对源码引用，包括静态类型引用。

**边界说明**：这些检查约束代码依赖，不隔离数据库。各域仍共用 `document`、`event_log`、单据类型、状态字符串和部分跨表查询。变更单据语义时仍要回归上下游；这不是可独立部署、各有数据库的微服务，也不代表已经通过生产验收。
