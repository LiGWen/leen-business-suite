# 第十课：从一次请求看懂接口、错误码和对象转换

[双标签页实录](videos/iam-api.mp4) · [第九课：用请求编号查日志](foundation.md) · [升级与回退](operations.md)

## 先操作，再看数据

1. 在演示库用 `admin` 打开「组织与权限」。打开浏览器开发者工具的网络面板，新建「接口验证组」（已有同名时换一个）。选中 `POST /api/admin/departments`，核对状态 200、`code` 为 `OK`、`data.ok` 为 `true`。在同一浏览器打开另一个标签页。
2. 在第一个标签页再次提交同名部门。页面出现 `IAM_DEPARTMENT_EXISTS` 和请求编号。此时 HTTP 为 400，不需要重新登录。用编号到操作日志查 `department.create`，应只有一条匹配该编号的失败记录；第一次创建用的是另一个编号。
3. 在第二个标签页退出，回第一个标签页点右上角「刷新数据」。接口返回 401 和 `UNAUTHENTICATED`，旧工作台消失。重新登录后先核对部门列表，不要重复提交。只分享请求编号，不分享 Cookie、密码或完整网络记录。
4. 另一个练习：按[部门课](directory.md)用两窗口制造版本冲突。409 `IAM_DEPARTMENT_CONFLICT` 需要刷新并重新确认；403 `FORBIDDEN` 表示当前操作未获授权，工作台保留会话。两者的处理方式都不同于 401。

## 如何调用

沿用 `/api/` 地址、原有 JSON 入参和会话。新增请求头 `X-Leen-Api: 2` 只选择响应格式，不能代替同源写请求的 `X-Leen: 1`、认证或授权。未选择新版时保留原成功对象，旧分页为 `records`、`more`；旧业务失败仍是 `BUSINESS_400` 等，旧安全拦截可能没有正文。`/actuator/health` 不包装。拒绝接收 JSON 的请求可能得到无正文的 406。

以管理员在操作日志搜索不存在的编号为例：`POST /api/admin/operations/search`，请求体 `{"keyword":"no-such-entry","page":1}`。新版返回示例：

```json
{"code":"OK","message":"成功","data":{"records":[],"more":false,"page":1,"size":10},"requestId":"示例编号"}
```

`requestId` 由服务端生成，与 `X-Request-Id` 响应头相同。失败时保留真实 HTTP 状态，`data` 为 `null`。应用按 `code` 判断，不匹配可变化的中文 `message`。客户、库存流水和操作日志共用 [PageResult](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/PageResult.java)。`size` 是页容量而非本次条数；多取第 11 行计算 `more`，下一页仍从偏移 10 开始。不返回未查询的总条数。

## 断点路线：一笔商机

- **DTO（请求传输对象）**：[SuiteApi](../backend/leen-app/src/main/java/com/leen/suite/app/SuiteApi.java) 用 `@Valid` 校验 `ActionRequest` 的字段长度和必填项，正文不能指定经办人。路径和身份另取。格式错误返回 `INVALID_JSON`，字段校验不通过返回 `VALIDATION`。
- **BO（业务对象）**：[ActionConverter](../backend/leen-app/src/main/java/com/leen/suite/app/ActionConverter.java) 将 DTO 转为 `Command`。`Workflow` 校验岗位，`Sales` 用客户、产品、数量和金额建立 `Opportunity`，报价规则不满足时拒绝为 `CRM_INVALID_QUOTE`。业务异常触发事务回滚，不在控制器中手动提交或回滚。
- **Entity（表实体）**：[客户仓储](../backend/leen-crm/src/main/java/com/leen/suite/crm/infrastructure/MybatisSalesRepository.java) 通过 `CustomerEntity` 和 MyBatis-Plus 写表，持久层字段不直接作为浏览器入参或返回值。
- **VO（展示对象）**：`Workflow` 返回已按岗位处理的单据快照，`ActionConverter` 转为 `ActionView`。[ApiResponses](../backend/leen-app/src/main/java/com/leen/suite/app/api/ApiResponses.java) 在 Spring MVC 写入 JSON 前按请求头选择原对象或 `Result<T>`。权限检查和脱敏不交给转换器。

再看[组织转换器](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryConverter.java)：部门实体自动映射审计字段，账号 `roleKey` 显式映射到 `role`，账号视图没有密码摘要和会话版本。更名与建号请求先转为 [Rename、Registration](../backend/leen-identity/src/main/java/com/leen/suite/identity/DirectoryCommands.java)，调岗时路径账号与正文合并为 `AssignmentChange`。MapStruct 负责编译期生成 Java 转换方法，MyBatis-Plus 负责数据库操作，两种 `@Mapper` 的包名不同。转换器用 Spring 注入，目标字段缺少映射会编译失败。查看 `target/generated-sources/annotations` 可定位实现，不手改或提交生成文件。简单只读专用投影无须再复制四套类。

## 增加业务错误与验证

在所属业务域实现 [ErrorCode](../backend/leen-kernel/src/main/java/com/leen/suite/kernel/ErrorCode.java) 枚举，使用唯一前缀，例如 `FIN_EXCEEDS_BALANCE`、`MES_INSUFFICIENT_STOCK`。枚举常量名是公开契约，不随提示文案重命名。用 `reject` 抛出安全可展示的说明，不传数据库错误、口令或第三方响应。报表只读查询共用权限与参数错误，不为没有独立拒绝规则的查询造错误码。

[ApiErrors](../backend/leen-app/src/main/java/com/leen/suite/app/api/ApiErrors.java) 处理控制器内异常；[ApiAccessHandler](../backend/leen-app/src/main/java/com/leen/suite/app/api/ApiAccessHandler.java) 处理控制器之前的认证与授权拦截。未知异常只向客户端返回通用提示和编号。前端 [api.ts](../web/src/shared/api.ts) 解包并生成 `ApiError`，业务组件不直接调用 `fetch`。网络中断不代表写入失败，不自动重试。

在根目录运行 `npm --prefix web run build`（含请求测试）、`mvn -B clean verify`（含双协议、权限、异常脱敏和架构测试），再执行 `node tools/record.mjs --smoke --api`。完整演练省略 `--api`。工具安装见[运行手册](operations.md)。
