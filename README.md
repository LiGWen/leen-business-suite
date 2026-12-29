# Leen 智造 · 企业业务套件

一个以离散制造订单为主线的开源项目。用同一套数据体验销售接单、工单执行、质量检验、成品入库、分批发货、企业审批和经营分析。**10 个业务模块，一个 Spring Boot 应用，一个 Vue 工作台。**

[逐步实操与自测](docs/handbook.md) · [市场选型](docs/market.md) · [架构与部署](docs/operations.md) · [全部中文实录](docs/videos/) · [MIT](LICENSE)

![经营分析与订单追溯](docs/bi.png)

当前版本 **0.1.0** 用于学习、演示与业务验证。提供数据库持久化、岗位鉴权、操作审计、事务和并发检查。采用固定岗位账号，面向单组织小数据量；尚未通过生产环境容量、安全、容灾或业务合规验收。请用虚构数据体验。

## 本地启动

需要 JDK 21、Maven 3.6.3+（推荐 3.9）、Node.js 22.12+ 和 npm。请先将 `JAVA_HOME` 指向 JDK 21。首次构建需要网络下载依赖。

Windows PowerShell，在仓库根目录执行 `./demo.ps1 -Rebuild`。根据提示为本次演示输入至少 12 个字符的密码，输入时不回显。以后无需重新构建时运行 `./demo.ps1`。脚本使用本地 H2 文件数据库，数据保存在 `data/`，重启仍在。

macOS / Linux，可在 Bash 下执行：

```bash
npm --prefix web ci && npm --prefix web run build && mvn -B clean package
read -rs -p 'Local demo password (12-72 ASCII characters): ' LEEN_DEMO_PASSWORD
export LEEN_DEMO_PASSWORD
java -jar target/leen-suite-0.1.0.jar
```

浏览器访问 [http://127.0.0.1:8080](http://127.0.0.1:8080)。输入 `admin` 和刚才的密码，审批他人的单据时可换 `manager`。演示模式下各岗位使用相同密码，仅限本机。需要 PostgreSQL 或独立岗位密码请看[部署说明](docs/operations.md)。

## 产品操作与视频介绍

以下为使用虚构数据的浏览器实录，中文屏幕字幕，无配音。若 GitHub 未内嵌播放，点击视频文件的 **Download raw file** 下载 MP4。建议按顺序完成，表单提交前核对数量；切换账号后可以用顶部刷新获取其他岗位的进度。

1. **客户关系 CRM** · `sales` [看视频](docs/videos/crm.mp4) — 新建商机：云杉精工、精密传动轴、100 件、总额 26000 元，确认成交生成订单。
2. **制造执行 MES** · `factory` [看视频](docs/videos/mes.mp4) — 对待排产订单依次点排产、开工、报工 100 件。工单完工后自动生成检验批。
3. **质量管理 QMS** · `quality` [看视频](docs/videos/qms.mp4) — 提交检验，填合格数 98、原因「端面划痕」。核对隔离 2 件后按示例报废。
4. **仓储管理 WMS** · `warehouse` [看视频](docs/videos/wms.mp4) — 合格批入库，先发 60 再发 38。成品库存应从 98 变成 38，最后为 0。
5. **设备维护 EAM** · `factory` [看视频](docs/videos/eam.mp4) — 设备报修，写故障现象，再录入维修结果，检查待维修数。
6. **办公协同 OA** · `sales` [看视频](docs/videos/oa.mp4) — 申请 320 元客户回访费用，等待他人审批。
7. **人力资源 HRM** · `office` [看视频](docs/videos/hrm.mp4) — 登记虚构员工、岗位，再登记离职，档案保留。
8. **供应采购 SRM** · `office` [采购申请](docs/videos/srm.mp4) — 新建采购单，采购 10 件轴承，总额 1200 元。审批后回到本页[确认到货](docs/videos/srm-arrival.mp4)。
9. **企业业务平台 BIP** · `manager` [看视频](docs/videos/bip.mp4) — 审核他人费用和采购，填审批意见，回看操作日志。自审被禁止。
10. **商业智能 BI** · `manager` [看视频](docs/videos/bi.mp4) — 核对累计履约，点击发货单编号追溯上游，点击经营问数询问「当前合格率是多少？」。

**验收题：库存归零，订单交齐了吗？** 没有。订单 100 件，合格且发货 98 件，报废 2 件。仓库已经没有可发成品，销售还要跟进 2 件缺口。当前版本没有自动补产或财务结算。

## 技术栈与开发入口

- Java 21 + Spring Boot 3.5：用 [Workflow](src/main/java/com/ligwen/suite/Workflow.java) 限制单据状态转换；[Ledger](src/main/java/com/ligwen/suite/Ledger.java) 使用 JDBC 参数化查询和父单行锁保护余量。Flyway 负责版本化建表。
- Spring Security：基于会话识别 8 个岗位账号，管理员也不能自审。界面导航只是便捷入口，写权限由后端检查。`viewer` 是业务只读账号。
- Vue 3 + TypeScript + Vite：[domain.ts](web/src/domain.ts) 定义模块、字段与岗位操作；[App.vue](web/src/App.vue) 负责数据加载、表单、列表、追溯与指标展示。构建产物随 Java 应用同源发布。
- Spring AI：[SuiteApi](src/main/java/com/ligwen/suite/SuiteApi.java) 使用 ChatClient 接入兼容 OpenAI 的聊天接口。默认本地统计，不需要密钥，**本地规则不等同于模型推理**。接入方法及外发数据见[部署说明](docs/operations.md)。

后端测试 `mvn test`；前端 `npm --prefix web run build`。已打包后运行 `npm --prefix tools ci`、`node tools/record.mjs --smoke` 做全流程浏览器验证。使用独立内存数据库，需本机 Chrome 和 Playwright 的 FFmpeg（录制步骤见部署说明）。

## 开源

本项目原创代码、文档与演示采用 [MIT License](LICENSE)。第三方框架与工具遵循其各自许可；未包含商业模型、实际企业数据或任何现有 ERP 仓库代码。
