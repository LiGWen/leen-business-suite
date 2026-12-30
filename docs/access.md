# 第十一课：给渠道顾问分配两个角色

目标：让一名顾问只维护自己的客户，却能查本部门的费用。撤回客户权限后，原会话不能继续操作，新会话只剩费用查询。建议在独立演示库练习；改菜单、费用上限会影响同一库的其他人。启动方法见 [README](../README.md)。

## 1. 设置部门、岗位和账号

[实录一：建部门、关联岗位、授权与导航](videos/iam-roles.mp4)

1. `admin` 登录，进入「组织与权限 → 部门与账号」，新建「营销中心」「渠道组」两个部门。创建个人账号 `team.demo`，部门选渠道组，基础岗位选 `viewer`，设置独立随机密码（至少 12 字符、最多 72 个 UTF-8 字节）。视频已在临时库创建账号，界面建号见[第六课](directory.md)。
2. 「人员与岗位」选择渠道组，把上级设为营销中心。树中应缩进一层。反过来将营销中心挂到渠道组下会被拒绝。有在用下级或人员的部门不能直接归档。
3. 新建组织岗位 `consultant`，名称「渠道顾问」，保存。选择 `team.demo`，录入示例姓名、分机和岗位。岗位描述任职，不自动授权；停用岗位前必须解除人员关联。
4. 可用隐私窗口登录个人账号，再由管理员重置密码。旧窗口下次访问返回 401，旧密码不能再次登录。停用或恢复账号在「部门与账号」完成；内置账号使用部署变量，不能在这里重置。

## 2. 配置两个互不放大权限的角色

1. 「角色与按钮」新增 `channel`，名称「渠道业务」，选「仅本人」。勾选「客户关系 → 新建商机、客户档案」，再勾选新增、修改、删除备注和导出客户。不要勾选确认成交。保存角色。
2. 选择「＋ 新增角色」，新增 `team_oa`，名称「本部门费用查询」，范围选「本部门」，只勾选办公协同菜单，不勾选发起申请。
3. 「用户授权」选 `team.demo`，将模式从「基础岗位」切为「自定义角色」，勾选两个角色并保存。**自定义角色替换基础岗位权限**。若清空勾选但仍用自定义模式，则没有业务菜单；只有显式恢复基础岗位才会重新使用原有授权并清除绑定。
4. 「菜单与路由」选客户关系，将上级目录设为「渠道运营」，显示名称设为「渠道商机」，路径填 `/channel`，序号 10。刷新或重新登录后地址为 `#/channel`。配置只能指向已注册的业务页面，不能指定外部地址、任意组件或占用其他页面的默认路径。

## 3. 验证按钮和四档数据范围

[实录二：个人账号新增、修改、导出和删除备注](videos/crm-grants.mp4)

在**独立隐私窗口**登录 `team.demo`，应只有渠道商机和办公协同。新建「晨星仪器」商机：产品定位环，3 件，总额 1200 元。商机行没有「确认成交」。在客户档案新增「等待寄样」，修改为「已寄样，周五回访」，点「导出本页授权行」得到 CSV 文件。删除备注后，客户、商机和报价仍在。办公协同页面没有申请按钮。

扩展练习：用基础销售岗位创建三个同事账号，分别放在渠道组、渠道组的下级「一组」、与渠道组同级的「直营组」。四人各录一笔不同客户的商机。确保没有其他演示数据，逐次修改 `channel` 的范围，保存后重新登录：

- 仅本人 `SELF`：只能看自己的 1 个客户。
- 本部门 `DEPARTMENT`：可看自己和同组同事的 2 个客户。
- 本部门及下级 `TREE`：再包含一组同事，共 3 个客户。
- 全部 `ALL`：包含直营组，共 4 个客户。全部仅针对获授权的资源，不等于管理员。

可见范围依据经办账号**当前部门**计算，调动人员后历史单据也随之变化，不是按开单时部门冻结。内置岗位没有所属部门。多个角色按相同资源取并集；不同菜单共用同种单据时可见单据按类型合并。仅有排产权限时订单隐藏客户和合同金额。操作另按按钮范围校验，销售代办、人事变动、采购结算、禁止自审等原有约束仍然有效。导出只取当前页与导出权限的交集，最多 10 行；不能阻止有查看权限的用户另行复制数据。

## 4. 配字典、限额并撤权

[实录三：字典、参数、缓存和授权历史](videos/iam-options.mp4)

1. 「字典与参数」可在「字典类型」创建 `channel_source`，再在该分组下新增 `web`（网站）。停用类型时，工作台不再收到其字典项，重新启用可恢复。自定义字典不会自动生成业务表单。
2. 在内置「报销事由」新增 `sample`（样品寄送）。用基础岗位 `sales` 打开费用申请，标题输入可选这个建议，也可手填。已提交单据保留原文字。工作流状态、角色和审批阶段不是可随意改写的字典。
3. 把「单笔费用上限」设为 `500`，保存并刷新缓存。用 `sales` 申请 501 元应被拒绝，500 元可按原审批规则提交。`0` 表示不限。也可编辑工作台标题和通知，其他账号刷新后看到新值。参数和字典对所有已登录账号可见，**不要存放凭据或内部资料**。
4. 管理员撤掉 `channel`，保留 `team_oa`，旧窗口刷新后须重新登录。检查「权限审计」中账号对应的前后角色、操作者与时间。再撤最后一个角色，重新登录应提示没有菜单。停用角色保留绑定，重新启用将恢复授权。
5. 练习结束将限额改回原值、停用示例字典项、恢复菜单显示名「客户关系」、目录「销售与制造」、路径 `/crm` 和排序 10，停用演示账号。保留审计记录。

## 5. 跟读代码和接口

- [AccessCatalog](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccessCatalog.java) 维护可配置页面、单据类型与动作。19 个业务页面可配置，组织管理和全账成本仍受保护。双审初审还需经理基础岗位，终审和策略管理不开放自定义授权。
- [AccessService](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccessService.java) 在同一事务里写角色、资源、绑定、版本与历史。管理表单读取 `version` 后提交，角色、菜单、参数新建用 0，冲突返回 409，先重新加载再决定是否重做。权限审计页展示最近 100 条，历史不等于不可篡改的合规存档。
- [AccessResolver](../backend/leen-identity/src/main/java/com/leen/suite/identity/AccessResolver.java) 在请求开始时校验个人会话并计算范围；撤权影响下一次请求，不中止已经执行的事务。部门成员列表不写进 Redis。`GET /api/me` 给出菜单、操作、台账和导航；前端 `X-Leen-Actor` 只核对标签页账号，不作为登录依据。
- [DashboardQuery](../backend/leen-reporting/src/main/java/com/leen/suite/reporting/DashboardQuery.java) 按可见单据计算指标；自定义角色不返回全账成本、全厂库存和物料余额。各环节可能对应不同经办人，局部汇总不能当作全厂进度。经营问数在本地统计，知识检索只使用问答范围内已发布的资料。
- [Workflow](../backend/leen-app/src/main/java/com/leen/suite/app/Workflow.java) 对写动作和目标单据分别检查。[CustomerQuery](../backend/leen-crm/src/main/java/com/leen/suite/crm/application/CustomerQuery.java) 对客户台账与按钮分别判定；`PUT /api/crm/customers/{id}/memo` 提交 `operation`、`text`、`version`，`POST /api/crm/customers/export` 提交 `keyword`、`page`，前端将响应转为 CSV。隐藏按钮不替代后端授权。
- [SettingsService](../backend/leen-identity/src/main/java/com/leen/suite/identity/SettingsService.java) 对公开参数使用白名单，读取时对比数据库版本和，变化时重建本机缓存。`GET /api/preferences` 需登录。`POST /api/admin/settings/refresh` 强制刷新当前实例。费用限额由服务端在写入前检查。
- 管理接口均以 `/api/admin` 开头：`GET /profiles`、`PUT /positions`、`PUT /users/{username}/profile` 和 `/password`（同一账号路径）、`PUT /departments/{id}/parent`；`GET /access`、`PUT /access/roles`、`PUT /access/users/{username}`、`PUT /access/menus`；`GET` 和 `PUT /settings`。写入头和错误码见[第十课](api.md)。
- [AccessTest](../backend/leen-app/src/test/java/com/leen/suite/app/AccessTest.java) 验证真实登录、并发编辑、跨部门读写、共享订单脱敏、权限撤销、配置和导出。完成构建后执行 `node tools/record.mjs --smoke --access`，只演练本课。环境和升级见[运行手册](operations.md)。
