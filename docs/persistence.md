# MyBatis-Plus 持久层：从首次建档到成交

## 用一笔商机看职责

从 [Sales](../backend/leen-crm/src/main/java/com/leen/suite/crm/application/Sales.java) 进入 [SalesRepository](../backend/leen-crm/src/main/java/com/leen/suite/crm/repository/SalesRepository.java)。前者校验经办权和业务状态，后者只声明业务需要的存取操作。到 [MybatisSalesRepository](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/MybatisSalesRepository.java) 才出现具体数据库实现。控制器不能直接调用 Mapper，领域对象也不需要知道表名。

1. 创建商机：按销售账号、客户全名查主键。未命中时才锁 `crm_customer` 定义行，重查后再决定是否新增。[CustomerEntity](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/CustomerEntity.java) 使用数据库生成的主键，`insert` 后直接取得客户编号。唯一约束仍是最终保护。
2. 创建单据头：[MybatisLedger](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/MybatisLedger.java) 分配单号；[OpportunityMapper](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/OpportunityMapper.java) 用同一个单号写入报价，`IdType.INPUT` 表示这里不能再生成主键。明细写完才能读取 `document_read` 视图。
3. 成交：在 [DocumentMapper.xml](../backend/leen-app/src/main/resources/mapper/app/DocumentMapper.xml) 中锁真实单据头，重新读取状态，之后[直接复制报价生成合同](../backend/leen-crm/src/main/resources/mapper/crm/OpportunityMapper.xml)。即使管理员代办，合同也不能取代办人的客户归属或前端传回的金额。
4. [Workflow](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 负责事务。客户、单据、报价和 `event_log` 使用同一个数据源和事务管理器。请求结束后的 `operation_log` 独立用于排查，回滚也可以留下失败请求记录。

## 新模块怎样落地

- [父工程](../pom.xml) 统一管理版本。需要映射的模块声明 `mybatis-plus-core`，只有 `leen-app` 引入 Boot 3 starter；核心契约模块不依赖数据库框架。[扫描配置](../backend/leen-app/src/main/java/com/leen/suite/app/persistence/PersistenceConfiguration.java) 只识别 `@Mapper`。配置见 [application.properties](../backend/leen-app/src/main/resources/application.properties)，关闭二级缓存，一级缓存限制为单条语句，避免加锁后复用过期读结果。
- 普通单表只定义实体、显式表名和主键策略，按需使用 `BaseMapper` 的 `insert`、`selectById`、`selectOne`、`exists`、`update`。更新明确限定键和字段；例：[账号改岗](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryRepository.java) 使用 `setIncrBy` 在同一条更新中递增会话版本。账号普通查询不取密码摘要。
- 行锁、视图投影、跨表聚合、需要固定顺序的回放和分页查询放在 `src/main/resources/mapper/<模块名>/*Mapper.xml`，命名空间用接口全名，参数用 `#{}` 绑定。查询列按返回记录构造器顺序显式列出，避免 `SELECT *`。不接受客户端 SQL 片段、动态列名或排序表达式。
- 保留每页 10 条、多取 1 条判断下一页的协议；偏移量按 10 而非 11 计算，不重复做总数查询。成本回放按事件编号顺序逐条处理，不复用工作台最近 100 条的截断列表。
- [数据库变更](database.md) 由 Flyway 管理。V10 后新增流水时间由数据库生成，历史时间未知的记录仍为空。测试 SQL 只用于独立准备旧库、清理及核对数据，不随生产包部署。

## 如何验证

在仓库根执行 `node tools/check-sql.mjs`、`mvn -B clean verify`。在 [FlowTest](../backend/leen-app/src/test/java/com/leen/suite/app/FlowTest.java) 运行 `mapperWritesShareTheWorkflowTransaction` 验证主动回滚后客户、报价、单据和事件全部消失；运行 `parallelFirstQuotesReuseOneCustomer` 验证两个并发请求只创建一个客户。映射绑定测试使用 Spring 创建的真实会话工厂；架构测试防止业务代码退回直接 JDBC 或把持久层依赖带进核心契约。H2 便于本地复现，PostgreSQL 行锁和 Redis 会话另由[自动构建](../.github/workflows/verify.yml)验证。
