# 第九课：请求追踪、操作日志与框架约定

[操作实录](videos/iam-operations.mp4) · [数据字典](database.md) · [版本沿革](../CHANGELOG.md) · [部署和回退](operations.md)

## 先做一次可复现的排查

1. 按 [README](../README.md) 启动，以 `admin` 进入「组织与权限」。第一次新增「装配验证部」应成功，第二次提交相同名称应提示部门已存在。已有同名部门时请换一个名称。
2. 复制第二次报错里的请求编号，在「操作日志」输入编号，点击查询。核对经办账号、时间、`department.create`、状态 400 和耗时。换成 `department.create`，可以同时看到之前成功的 200。失败没有新增第二个部门。
3. 在浏览器开发者工具的网络面板选中该请求，核对响应头 `X-Request-Id`、错误响应 `requestId` 和后台日志中的编号一致。不要分享 Cookie、登录请求或整个网络导出文件。退出后以 `sales` 登录，管理菜单不可见，后端也拒绝非管理员查询。
4. 在仓库根运行 `node tools/record.mjs --smoke --foundation` 自动复现。它会启动独立内存库，要求先构建 JAR、安装工具依赖和 Chrome。

## 一次请求怎样通过框架

- [RequestTrace](../backend/leen-app/src/main/java/com/leen/suite/app/audit/RequestTrace.java) 在安全过滤器之前生成请求编号，放进响应头和线程日志上下文，结束时清理。运行日志只记录方法、操作类别、状态与耗时，不输出查询串及请求体。
- Spring Security 通过同源会话认证；管理路由要求管理员。`OperationMapping` 在读取正文前取注解和可信身份，这样格式错误及参数校验失败也能记录。安全层直接拦截的 401/403 记为 `access.denied`，未取得可信身份时记为 `anonymous`。
- [DirectoryRequests](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryRequests.java) 以不可变对象表达部门、建号、改岗。`@RequestBody` 接收 JSON，`@Valid` 触发 Jakarta Bean Validation。非空、长度和范围放在请求对象；岗位权限、部门存在、密码字节数、状态和余额由业务逻辑判定。身份和路径中的目标账号不从正文绑定。`Ledger.Header` 与 `Ledger.Content` 分开表示内部单据状态、归属和内容，不暴露给浏览器。
- [@Operation](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/Operation.java) 声明稳定名称。Spring AOP（面向切面编程）在 [OperationAspect](../backend/leen-app/src/main/java/com/leen/suite/app/OperationAspect.java) 中补充登录后身份和已注册的具体动作，例如 `business.report`。不保存入参对象、Cookie、密码、问题或模型回答。新增操作使用可代理的非 final 类和公开方法，避免同类自调用绕过切面。
- `Workflow` 的事务把单据与业务事件一并提交。`ApiErrors` 处理业务、校验和解析错误，`ApiAccessHandler` 处理认证与授权拦截。新版由 [统一响应](api.md) 给出 `code`、`message`、`data` 和 `requestId`；旧版过滤器拒绝仍只保证状态码和请求编号响应头。接口结束后写 `operation_log`；写失败只增加监控计数并报错，不把已成功业务伪装成失败。它是排障记录，不是保证不丢失的合规审计。

## 查询与 SQL

客户端向 `/api/crm/customers/search`、`/api/wms/movements/search` 或 `/api/admin/operations/search` 发送 POST，正文示例 `{"keyword":"department.create","page":1}`。携带同源会话、`Content-Type: application/json` 与 `X-Leen: 1`。省略关键词默认全部，页码默认 1，最多 1000000，关键词最多 120 字。每页 10 条。旧响应为 `records` 与 `more`，新版传 `X-Leen-Api: 2`，在 `data` 中另含 `page` 和 `size`。客户和库存保留 0.7 版 GET，沿用同一权限。日志按账号、动作或编号匹配，查询日志本身不生成新的成功操作记录。

[MyBatis-Plus](persistence.md) 生成单表读写，复杂查询、视图投影与行锁在各模块的 Mapper XML 中声明。以[操作记录](../backend/leen-app/src/main/java/com/leen/suite/app/audit/OperationMapper.java)为例，新增使用 `BaseMapper.insert`，管理员检索使用[分页查询映射](../backend/leen-app/src/main/resources/mapper/app/OperationMapper.xml)。Flyway 管结构。`node tools/check-sql.mjs` 检查常见内联语句、映射归属与测试资源；Spring 集成测试验证真实绑定和执行。

## 为什么只引入这些基础服务

PostgreSQL 17 是共享业务数据源，H2 保持零外部依赖演示；默认由 Servlet 容器管理会话。需要多实例共享登录时再启用 Redis 7.4 + Spring Session；业务库存、合同与金额仍在数据库事务中计算。Actuator 只对外提供健康状态，Micrometer 记录操作日志写失败。前端由 Vue 3、TypeScript 与 Vite 构建，后端用 Maven 和 Spring Boot 插件打包。ArchUnit 与前端依赖检查保护模块边界，Prettier 检查格式，Playwright 验证界面。当前没有异步消费、分布式事务或独立搜索集群需求，未引入消息队列和搜索服务。

## 交付检查

先运行 `node tools/check-sql.mjs`、`npm --prefix tools run format:check`、`npm --prefix web run build`、`mvn -B clean verify`、`node tools/record.mjs --smoke` 和 `node tools/check-guides.mjs --decode`。提交后运行 `node tools/archive.mjs` 生成 `target/change-record.json`，默认与上一附注版本比较；自动构建优先使用推送或合并请求基线。清单只收录 Git 提交、文件状态、版本和迁移名，不打包本机配置。历史记录保存在 Git 和 CHANGELOG，构建附件保留 30 天。详见[归档规范](../CHANGELOG.md)。
