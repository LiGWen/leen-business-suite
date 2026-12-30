# 数据库字典与迁移规范

迁移唯一入口为 [leen-app 的 Flyway 目录](../backend/leen-app/src/main/resources/db/migration/)。默认 H2 使用 PostgreSQL 兼容模式；持续集成另用 PostgreSQL 17。v0.12 包含 24 张应用表和 2 个查询视图，不含 Flyway 自管历史表。完整逐列中文定义见 [V8](../backend/leen-app/src/main/resources/db/migration/V8__schema_comments.sql)、[V9](../backend/leen-app/src/main/resources/db/migration/V9__operation_log.sql) 和 [V11](../backend/leen-app/src/main/resources/db/migration/V11__department_audit.sql)，类型、外键及约束见每一版原始建表脚本。

## 如何找表

- V1 `document` 公共单据：`id` 是全局单号，`parent_id` 串起上下游。`event_log.record_id` 引用业务单据，记录真实经办人、动作和业务说明。成本重算依赖完整历史，禁止当作普通运行日志清理。
- V2 `definition_lock` 提供共享定义锁；`reservation` 关联工单、产线、产品版本和排程日期。它是产能预留，不是库存预留。
- V3 `material_purchase` 将采购单与物料清单行关联；`work_recipe` 保留工单采用的版本和来源不良单。V4 `bom_link` 把装配行固定到下级版本，不按最新名称回查。
- V5 `department`、`staff_account`、`identity_event` 分别保存部门、个人账号及身份事件。账号版本用于撤销旧会话；账号表含密码摘要，禁止直接对外提供。
- V6 `crm_customer` 的业务键为销售账号和客户全名。`crm_opportunity` 存报价，`crm_follow_up` 存跟进，`sales_order` 存成交快照，`mes_work_order` 存工单。各明细的 `document_id` 关联公共头。`document_read` 视图统一读取新旧单据，不直接更新视图。
- V7 `inventory_movement` 以来源单号防止重复计入；原料和成品分开，入库为正、出库为负。`raw_balance` 视图按编码计算在库、预留和可用量。历史缺经办人或时间时保留空值。
- V8 只补原有 16 张表与 69 个字段的数据库注释。V9 新建 `operation_log`，按请求编号唯一、时间和编号倒序。只有管理员可以查询。它用于排查接口问题，不替代业务事件账，不应据此计算成本。
- [V10](../backend/leen-app/src/main/resources/db/migration/V10__movement_timestamp.sql) 为 `inventory_movement.moved_at` 增加数据库当前时间默认值，替代旧插入语句中的时间表达式。历史空时间不变。
- [V11](../backend/leen-app/src/main/resources/db/migration/V11__department_audit.sql) 增加部门创建及修改账号与时间、`version`、`archived`。旧部门按第 1 版在用记录升级；原始创建信息保持空值，首次修改后才记录修改人和时间。归档不释放唯一名称。
- [V12](../backend/leen-app/src/main/resources/db/migration/V12__organization.sql) 为 `department` 增加自引用上级，`staff_position` 记录组织岗位。个人账号可关联一个岗位并维护姓名、联系方式。旧部门全部为根节点。调动与归档共用 `directory_tree` 定义锁。
- [V13](../backend/leen-app/src/main/resources/db/migration/V13__settings.sql) 新增 `system_option`。`param:` 存工作台公开参数，`type:` 存字典类型，其他按类型分组。仅新增、更新或停用，版本和用于判定缓存是否失效；禁止写入凭据。
- [V14](../backend/leen-app/src/main/resources/db/migration/V14__access.sql) 新增 `access_role`、`access_permission`、`staff_role`、`access_menu`、`access_change`。角色授权、绑定及变更历史同事务写入。`staff_account.custom_access` 默认关闭，`edit_version` 与内部会话版本分开；`crm_customer.memo` 和 `memo_version` 用于备注并发控制，不影响客户唯一键。见[实操](access.md)。

## 改动流程

1. 新增顺序版本迁移，在同一脚本内对新表、新列写 `COMMENT ON`。不修改已发布文件，不用清库或自动修复校验和绕过历史。先做兼容性和回填评估，明确回退备份点。
2. 普通操作使用 `BaseMapper` 和 Lambda 条件；定制查询放在 `src/main/resources/mapper/<域>/*Mapper.xml`，使用 `#{}` 绑定参数。例：[客户搜索](../backend/leen-crm/src/main/resources/mapper/crm/CustomerMapper.xml) 先按客户聚合各类记录，避免跟进与订单相乘。测试数据与断言放在 [测试 SQL](../backend/leen-app/src/test/resources/sql/test/)，不进入生产包。
3. [SchemaCommentsTest](../backend/leen-app/src/test/java/com/leen/suite/app/SchemaCommentsTest.java) 模拟从 V7 升级并再次执行，遍历数据库真实元数据逐项检查。PostgreSQL 通过 [UpgradeTest](../backend/leen-app/src/test/java/com/leen/suite/app/UpgradeTest.java) 在独立临时模式里检查。运行 `mvn -B clean verify`；测试库和升级说明见[运行手册](operations.md)。
4. 在数据库客户端刷新元数据，查看表及列的备注。以 `operation_log.request_id` 为例，备注应明确对应响应头 `X-Request-Id`。核对历史订单、工单、库存和操作页，再更新[变更记录](../CHANGELOG.md)。
