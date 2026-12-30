# 分支与版本维护

在本地运行 `git branch -a`、`git tag -n` 查看分支与标签。自动验证见[构建流程](../.github/workflows/verify.yml)。

- `main`：稳定入口，适合直接演练最新课程。`develop`：下一版本的集成分支。两者在版本刚发布时可以指向同一个提交。
- `feature/0.12-access`：组织、动态角色、数据范围、按钮、字典参数和权限历史；维护分支 `release/0.12`，标签 `v0.12.0`。见[第十一课](access.md)。
- `feature/0.11-api-contracts`：统一接口响应、业务错误码和 MapStruct 分层转换，`v0.11.0` 保留最初实现。[第十课](api.md)介绍接口使用。`fix/0.11-customer-concurrency` 修复并发建档；`release/0.11` 更新到 `v0.11.1`。
- `feature/0.10-persistence-guards`：部门变更、审计和分页插件，`release/0.10` 对应 `v0.10.0`。
- `feature/0.9-mybatis-plus`（`release/0.9`、`v0.9.0`）：将所有业务模块的运行时数据库访问切换到 MyBatis-Plus，参见[持久层规范](persistence.md)。
- `feature/0.8-foundation` 负责框架、数据库注释、请求对象、操作日志及可选 Redis 会话；`release/0.8` 对应 `v0.8.0`。每次变更请同步维护[发展记录](../CHANGELOG.md)，升级与回退见[运行手册](operations.md)。
- `feature/0.7-domain-model`：客户关系分层、业务专表、库存流水与升级验证。`feature/0.6-modular-monolith`： Maven 多模块、Vue 业务域拆分与架构测试。`feature/0.5-organization-access` 保留部门、个人账号和权限的开发历史。`feature/0.4-finance-bom` 保留多级物料清单与财务开发历史。后续功能从 `develop` 新建独立的 `feature/主题`，避免在维护分支混入其他版本的新功能。
- `release/0.1` 对应 10 个基础模块；`release/0.2` 扩展到 18 个；`release/0.3` 加入物料需求计划和返工；`release/0.4` 加入多级清单与成本核算；`release/0.5` 加入部门、个人账号、岗位授权与源码阅读指南；`release/0.6` 引入模块化工程与依赖检查；`release/0.7` 加入客户档案、销售订单与工单专表、库存流水。维护分支可接收对应版本修复，不代表承诺长期支持。
- `v0.1.0`、`v0.2.0`、`v0.3.0`、`v0.4.0`、`v0.5.0`、`v0.6.0`、`v0.7.0`：带注释的发布标签，用于复现发布当时的源码、手册和实录。修复后新增补丁标签，例如 `v0.3.1`，不移动原有标签。

## 使用示例

首次获取稳定版：在仓库页面点击 Code 复制 HTTPS 地址，执行 `git clone <仓库地址>`。在仓库内执行 `git fetch origin --tags` 更新远端引用，然后按目的选择：

1. 复现 v0.3.0 课程：`git switch --detach v0.3.0`。这是只看历史版本的方式。
2. 修复 0.3 系列问题：`git switch -c fix/0.3-issue origin/release/0.3`，验证后合入 `release/0.3`，按需把修复带回当前开发线。
3. 新增功能：`git switch -c feature/my-change origin/develop`。提交前运行前端构建、后端验证和对应的浏览器课程。建议通过合并请求评审后进入集成分支；本文不表示 GitHub 已启用强制审批或分支保护。

**切换代码不等于切换数据库。** 各版本应使用不同的演示库；可用 `git worktree add --detach ../leen-v03 v0.3.0` 在单独目录复现历史代码。不要让旧版程序连接已升级的库。启动、备份、恢复见[运行手册](operations.md)。
