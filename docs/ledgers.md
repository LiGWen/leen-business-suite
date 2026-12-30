# 第八课：客户档案、工单与库存流水

目标：给一家客户报两次价，成交一笔，再交付其中一部分。最后能解释三件事：合同额为什么不是 950 元？为什么检验合格时仓库仍可能没货？为什么领料后可用数不再减少一次？

先按 [README](../README.md) 启动 v0.7。建议用全新演示库或从未使用过的客户和产品名。每次切换岗位先退出再登录。旧库先按[升级步骤](operations.md)备份，勿直接删 `data/`。

## 1. 同一客户的两笔报价

用 `sales` 打开「客户关系」，跟着[客户档案实录](videos/crm-customers.mp4)操作：

1. 新建商机「海岚机械（示例） / 定位销套」，数量 10，合同总额 800 元。总额是整单金额，不是单价。
2. 在这笔商机上点两次「记录跟进」，分别填写「图纸已确认」「首批发 6 件，余下 4 件待通知」。点「确认成交」。
3. 再用**完全相同的客户名称**新建一笔「止推垫片」，数量 5、总额 150 元。这次先不点成交。
4. 在上方「客户档案」中搜索「海岚」并查询。应只有一行：商机 2、跟进中 1、跟进次数 2、订单 1、合同总额 800。第二次报价还没成交，两条跟进也不会把第一张合同算两次。这里看的是合同，不是已收金额。

![客户档案实录结果](crm-customers.png)

档案由首次商机自动创建。客户名去掉首尾空格后，按**归属账号和完整名称**区分；名称不同或账号不同就不合并。这个规则适用于演示，并不能识别同一法人的别名。销售只查本人档案，经理和管理员查全部。管理员代办成交不改变客户归属。下方「业务记录」和上方档案各自搜索：已成交订单用于跨岗履约，其他销售仍可看订单上的客户和金额，不能据此查询别人的客户档案和完整跟进历史。

## 2. 把合同变成工单，再看收发

1. `factory` 打开「生产执行」，对定位销套订单[排产、开工、报工](videos/mes-ledger.mp4) 10 件。工单有独立单号，来源是销售订单。止推垫片没有订单，不会排产。
2. `quality` 打开「质量管理」，[检验合格 10 件](videos/qms-ledger.mp4)。此时合格批为「待入库」，尚无正流水。若有不合格品，按[第一课](handbook.md)处理，不要把不合格品计入可发数。
3. `warehouse` 打开「仓储管理」，在业务记录中[入库 10 件、发货 6 件](videos/wms-movements.mp4)。在「库存流水」输入「定位销套」查询。最新一行是发货 −6，上一笔是入库 +10，本次净增加 4 件。点击 −6 左边的来源单号，依次核对订单、工单、检验批、合格批、发货单。仓库看到的是客户代号。
4. 再发余下的 4 件，应该有两条负流水，净变动归零。**发完不是签收**。如果想继续结单，按[第二课](advanced.md)给两张发货单分别派车、签收。

![库存流水与分批发货](wms-movements.png)

仓库、经理和管理员可查流水。列表按时间及来源编号倒序，每页 10 条。搜索按名称子串匹配，可能同时命中不同品名；对账要核对准确名称、收发类型和所有分页。明细与工作台是两次请求，多人同时操作时可点顶部刷新。来源单据的制单人与收发经办人可以不同；旧数据缺少对应审计事件时，显示「未记录」，不推测人名和时间。

## 3. 原料预留算不算出库？

用[第五课](finance.md)的 `SEAL-04` 练习：采购到货还没收料时没有流水；仓库收料 25，实物在库 25。排产预留 20 后仍在库 25，可用 5。实际领料写入 −20，同时取消这 20 个预留，结果在库 5、预留 0、可用仍为 5。**可用量 = 原料收发净额 − 尚未领用的预留量**。成品与原料即使同名也分开算。

这里的库存是单组织的数量账，不包含多仓调拨、库位、退货、盘点调整或独立半成品库存。流水以原料批、领料行、合格批或发货单为唯一来源；两次有效分批发货会有两个来源编号，并不等于请求具备自动去重能力。

## 4. 在 IDEA 跟一次请求

先读[第七课](modules.md)了解项目导入方式。以下路径都位于 [CRM 源码包](../backend/leen-crm/src/main/java/com/leen/suite/crm) 下：

- 查档案：从 [CustomerPanel.vue](../web/src/features/crm/CustomerPanel.vue) 到 `controller/CustomerController`，再到 `application/CustomerQuery`。控制器处理 HTTP 参数，应用服务检查权限，`repository/CustomerDirectory` 定义查询能力。`infrastructure/CustomerMapper` 直接实现查询接口，[客户搜索映射](../backend/leen-crm/src/main/resources/mapper/crm/CustomerMapper.xml) 分开汇总跟进与合同再关联客户，避免两张明细表直接连接造成金额重复。
- 建商机：`application/Sales.create` 构造 `domain/Opportunity`，校验产品、数量和金额。`repository/SalesRepository` 是写入接口；`infrastructure/MybatisSalesRepository` 负责查找或创建客户。首次并发录入由销售账号和客户全名的唯一约束仲裁，冲突时复查客户编号，两笔商机分别保存。见[并发建档说明](persistence.md)。
- 点成交：在 `Sales.update` 和 `MybatisSalesRepository.convert` 下断点。先锁原商机并验证经办权；生成订单只使用原商机编号和实际经办人，数量和金额从数据库报价复制。状态、合同和审计在 [Workflow](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 同一事务提交。
- 查工单：[WorkOrders](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/repository/WorkOrders.java) 统一创建手工排产、自动排程、返工和补产工单。[StockLedger](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/repository/StockLedger.java) 追加库存流水；[MovementType](../backend/leen-manufacturing/src/main/java/com/leen/suite/manufacturing/domain/MovementType.java) 校验来源和正负号。

[架构测试](../backend/leen-app/src/test/java/com/leen/suite/app/ModuleBoundariesTest.java) 同时验证 Maven 模块间和 CRM 包内的依赖方向。比如控制器不能绕过应用服务直接引用持久化实现，CRM 中的 MyBatis-Plus 依赖只能放到 `infrastructure`。其他业务域按实际复杂度逐步分层，不要求每个菜单都建五个空目录。

## 5. 升级时核对什么？

[数据库迁移目录](../backend/leen-app/src/main/resources/db/migration) 里的 V6 将旧商机、跟进、订单和工单回填到 `crm_opportunity`、`crm_follow_up`、`sales_order`、`mes_work_order`，并生成 `crm_customer`。公共 `document` 继续保存单号、状态、经办人、父单与创建时间。新单据的专属业务字段以专表为准，旧查询应改读 `document_read` 视图。没有商机的旧独立订单仍保留。V7 从实际收发单据补建 `inventory_movement`，`raw_balance` 为排产和需求看板提供同一套余额。

只在隔离副本中执行以下只读核对。第一条结果应与升级前按类型汇总的数量和金额一致；第二条核对原料可用量；第三条按品名计算成品净库存。原始业务测试和校验数据见 [UpgradeTest](../backend/leen-app/src/test/java/com/leen/suite/app/UpgradeTest.java)。

```sql
SELECT kind, COUNT(*), SUM(qty), SUM(amount) FROM document_read
WHERE kind IN ('lead','contact','order','work') GROUP BY kind;
SELECT item_name, on_hand, reserved, available FROM raw_balance ORDER BY item_name;
SELECT item_name, SUM(units_delta) FROM inventory_movement
WHERE movement_type IN ('FINISHED_IN','FINISHED_OUT') GROUP BY item_name;
```

用 `node tools/record.mjs --smoke --ledgers` 可在独立内存库重走本课，前置构建和依赖见[运行手册](operations.md)。
