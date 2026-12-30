# MyBatis-Plus 持久层：从首次建档到成交

## 用一笔商机看职责

从 [Sales](../backend/leen-crm/src/main/java/com/leen/suite/crm/application/Sales.java) 进入 [SalesRepository](../backend/leen-crm/src/main/java/com/leen/suite/crm/repository/SalesRepository.java)。前者校验经办权和业务状态，后者只声明业务需要的存取操作。到 [MybatisSalesRepository](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/MybatisSalesRepository.java) 才出现具体数据库实现。控制器不能直接调用 Mapper，领域对象也不需要知道表名。

1. 创建商机：按销售账号、客户全名用 `BaseMapper.selectOne` 查主键。未命中时，[CustomerMapper.xml](../backend/leen-crm/src/main/resources/mapper/crm/CustomerMapper.xml) 的 `insertIfAbsent` 用 `ON CONFLICT DO NOTHING` 让数据库按唯一键仲裁。成功时直接读取 [CustomerEntity](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/CustomerEntity.java) 回填的主键；若影响 0 行，在 `READ_COMMITTED` 事务中另发一次查询取已提交的客户编号。对应客户不存在则回滚，不盲目忽略其他冲突。数据库为 PostgreSQL 或开启 PostgreSQL 模式的 H2。
2. 创建单据头：[MybatisLedger](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/MybatisLedger.java) 分配单号；[OpportunityMapper](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/OpportunityMapper.java) 用同一个单号写入报价，`IdType.INPUT` 表示这里不能再生成主键。明细写完才能读取 `document_read` 视图。
3. 成交：在 [DocumentMapper.xml](../backend/leen-app/src/main/resources/mapper/app/DocumentMapper.xml) 中锁真实单据头，重新读取状态，之后[直接复制报价生成合同](../backend/leen-crm/src/main/resources/mapper/crm/OpportunityMapper.xml)。即使管理员代办，合同也不能取代办人的客户归属或前端传回的金额。
4. [Workflow](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 负责事务。客户、单据、报价和 `event_log` 使用同一个数据源和事务管理器。请求结束后的 `operation_log` 独立用于排查，回滚也可以留下失败请求记录。

## 新模块怎样落地

- [父工程](../pom.xml) 统一管理版本。使用共享审计或分页适配的存储层依赖 `leen-persistence`，其他 Mapper 模块按需声明 `mybatis-plus-core`，只有 `leen-app` 引入 Boot 3 starter 和分页解析插件；核心契约模块不依赖数据库框架。[扫描配置](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/PersistenceConfiguration.java) 只识别 `@Mapper`。配置见 [application.properties](../backend/leen-app/src/main/resources/application.properties)，关闭二级缓存，一级缓存限制为单条语句，避免加锁后复用过期读结果。
- 普通单表只定义实体、显式表名和主键策略，按需使用 `BaseMapper` 的 `insert`、`selectById`、`selectOne`、`exists`、`update`。更新明确限定键和字段；例：[账号改岗](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryRepository.java) 使用 `setIncrBy` 在同一条更新中递增会话版本。账号普通查询不取密码摘要。
- 行锁、视图投影、跨表聚合、需要固定顺序的回放和分页查询放在 `src/main/resources/mapper/<模块名>/*Mapper.xml`，命名空间用接口全名，参数用 `#{}` 绑定。查询列按返回记录构造器顺序显式列出，避免 `SELECT *`。不接受客户端 SQL 片段、动态列名或排序表达式。
- 保留每页 10 条、多取 1 条判断下一页的协议；偏移量按 10 而非 11 计算，不重复做总数查询。成本回放按事件编号顺序逐条处理，不复用工作台最近 100 条的截断列表。
- [数据库变更](database.md) 由 Flyway 管理。V10 后新增流水时间由数据库生成，历史时间未知的记录仍为空。测试 SQL 只用于独立准备旧库、清理及核对数据，不随生产包部署。

## 审计和并发：跟踪一次部门变更

1. [DepartmentEntity](../backend/leen-identity/src/main/java/com/leen/suite/identity/DepartmentEntity.java) 选择性继承 [AuditedEntity](../backend/leen-persistence/src/main/java/com/leen/suite/persistence/AuditedEntity.java)。[AuditFillHandler](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/AuditFillHandler.java) 从认证上下文取经办人，以 UTC 写入时间。创建列禁止更新，缺少身份拒绝写入。只有携带实体的写入能自动填充，不能指望纯 Wrapper 更新触发它。
2. 更名时，`updateById` 和 `@Version` 将页面看到的版本带入更新条件。影响行数为零就返回 409，不写成功事件。成功时同事务递增该部门账号的会话版本，防止旧会话继续显示旧部门名。
3. 只有部门启用 `@TableLogic`。普通查询自动排除已归档行，定制 XML 必须显式判断状态。[部门 Mapper](../backend/leen-identity/src/main/resources/mapper/identity/DepartmentMapper.xml) 归档和恢复时同时核对编号、原版本、原状态，更新审计字段并递增版本。归档和账号调入先锁同一条部门行；锁内检查全部账号，含停用账号。名称唯一约束始终保留。库存和财务事件不套用这套规则。
4. 启动层装配乐观锁、无条件更新/删除拦截和分页。全表拦截只保护经过插件的 Mapper 写操作，不能替代业务权限或检测全部错误条件。三处台账共享 [QueryWindow](../backend/leen-persistence/src/main/java/com/leen/suite/persistence/QueryWindow.java)：取 11 行、不做 COUNT，第 2 页从偏移 10 开始。控制器、核心契约和 CRM 查询接口都不暴露 MyBatis 类型。

操作见[部门实录](videos/iam-departments.mp4)。在 [DirectoryTest](../backend/leen-app/src/test/java/com/leen/suite/app/DirectoryTest.java) 检查过期版本、并发归档与建号；`FlowTest.rejectsUnconditionalMapperWrites` 在隔离库回滚事务中检查无条件写入。

## 如何验证

在仓库根执行 `node tools/check-sql.mjs`、`mvn -B clean verify`。在 [FlowTest](../backend/leen-app/src/test/java/com/leen/suite/app/FlowTest.java) 运行 `mapperWritesShareTheWorkflowTransaction` 验证主动回滚后客户、报价、单据和事件全部消失；运行 `parallelFirstQuotesReuseOneCustomer` 验证两个并发请求只创建一个客户。映射绑定测试使用 Spring 创建的真实会话工厂；架构测试防止业务代码退回直接 JDBC 或把持久层依赖带进核心契约。H2 便于本地复现，PostgreSQL 行锁和 Redis 会话另由[自动构建](../.github/workflows/verify.yml)验证。
