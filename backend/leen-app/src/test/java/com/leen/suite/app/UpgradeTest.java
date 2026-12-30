package com.leen.suite.app;

import static com.leen.suite.app.TestSql.sql;
import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.leen.suite.app.persistence.MybatisLedger;
import com.leen.suite.app.persistence.PersistenceConfiguration;
import com.leen.suite.finance.FinanceQuery;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.PurchaseRequest;
import com.leen.suite.manufacturing.repository.StockLedger;
import com.leen.suite.reporting.*;
import java.math.BigDecimal;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.transaction.support.TransactionTemplate;

class UpgradeTest {

    @Test
    void upgradeFromV5PreservesCustomersContractsAndPhysicalMovements() throws Exception {
        var source = new DriverManagerDataSource(
            "jdbc:h2:mem:v5upgrade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            "sa",
            ""
        );
        try (var connection = source.getConnection()) {
            verifyV5Upgrade(source);
        }
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://.+/leen_ci_test"
    )
    void postgresUpgradeUsesSeparateTemporarySchema() throws java.sql.SQLException {
        String url = System.getenv("TEST_DB_URL");
        String schema = "upgrade_" + java.util.UUID.randomUUID().toString().replace("-", "");
        var source = new DriverManagerDataSource(url, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"));
        var db = new JdbcTemplate(source);
        db.execute(sql("test/create-schema").formatted(schema));
        try {
            var isolated = new DriverManagerDataSource(
                url + "?currentSchema=" + schema,
                source.getUsername(),
                source.getPassword()
            );
            verifyV5Upgrade(isolated);
            SchemaCommentsTest.check(isolated);
        } finally {
            db.execute(sql("test/drop-schema").formatted(schema));
        }
    }

    private void verifyV5Upgrade(DriverManagerDataSource source) {
        Flyway.configure().dataSource(source).target("5").load().migrate();
        var db = new JdbcTemplate(source);
        db.update(sql("test/v5-department"));
        db.update(sql("test/v5-documents"));
        db.update(sql("test/v5-events"));
        // 在 V11 存量库插入个人账号，验证新增列的默认值不会改变旧岗权限或重置会话版本。
        Flyway.configure().dataSource(source).target("11").load().migrate();
        db.update(sql("test/v11-member"));
        var flyway = Flyway.configure().dataSource(source).load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(3);
        assertThat(db.queryForObject(sql("test/v14-member"), Integer.class)).isOne();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(db.queryForObject(sql("test/legacy-department-count"), Integer.class)).isOne();
        assertThat(db.queryForObject(sql("test/customer-count"), Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject(sql("test/opportunity-count"), Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject(sql("test/compare-documents"), Integer.class)).isZero();
        assertThat(db.queryForObject(sql("test/contract-owner"), String.class)).isEqualTo("sales");
        assertThat(db.queryForObject(sql("test/linked-order"), Long.class)).isEqualTo(3L);
        assertThat(db.queryForList(sql("test/movement-deltas"), Integer.class)).containsExactly(4, -3, 9, -2);
        assertThat(db.queryForObject(sql("test/issue-operator"), String.class)).isEqualTo("warehouse");
        assertThat(db.queryForObject(sql("test/receipt-operator"), String.class)).isNull();
        try (var context = repositories(source)) {
            var stock = context.getBean(StockLedger.class);
            assertThat(stock.availableRaw("A")).isEqualTo(6L);
            assertThat(stock.recent("阀体", 0, 10)).anyMatch(
                m -> m.sourceId() == 8 && m.at() == null && m.actor() == null
            );
        }
    }

    /** 用与正式应用相同的 Mapper 和 XML 读取迁移后的隔离库，旧数据仍由独立 JDBC 夹具准备。 */
    private AnnotationConfigApplicationContext repositories(DataSource source) {
        var context = new AnnotationConfigApplicationContext();
        TestPropertySourceUtils.addPropertiesFilesToEnvironment(context, "classpath:application.properties");
        context.registerBean(DataSource.class, () -> source);
        context.register(
            PersistenceConfiguration.class,
            MybatisPlusAutoConfiguration.class,
            MybatisLedger.class,
            Workflow.class,
            ActionRegistry.class,
            DashboardQuery.class,
            FinanceQuery.class
        );
        context.registerBean(PurchaseRequest.class, () -> (command, actor) -> {
            throw new AssertionError("补产不能自动采购");
        });
        context.scan("com.leen.suite.manufacturing");
        context.refresh();
        return context;
    }

    @Test
    void upgradingV4KeepsBuiltInOwnersAndDoesNotGrantLoginsToEmployees() throws Exception {
        var source = new DriverManagerDataSource(
            "jdbc:h2:mem:v4upgrade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            "sa",
            ""
        );
        try (var connection = source.getConnection()) {
            Flyway.configure().dataSource(source).target("4").load().migrate();
            var db = new JdbcTemplate(source);
            db.update(sql("test/v4-employee"));
            Flyway.configure().dataSource(source).load().migrate();
            assertThat(db.queryForObject(sql("test/account-count"), Integer.class)).isZero();
            try (var context = repositories(source)) {
                var query = context.getBean(DashboardQuery.class);
                assertThat(query.read("office").records()).extracting(Row::owner).containsExactly("office");
                assertThat(query.read("sales").records()).isEmpty();
            }
        }
    }

    @Test
    void upgradeReplaysV3ReceiptsAndIssuesBeyondRecentAuditWindow() throws Exception {
        var source = new DriverManagerDataSource(
            "jdbc:h2:mem:v3upgrade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            "sa",
            ""
        );
        try (var connection = source.getConnection()) {
            Flyway.configure().dataSource(source).target("3").load().migrate();
            var db = new JdbcTemplate(source);
            db.update(sql("test/v3-documents"));
            db.update(sql("test/v3-events"));
            for (int i = 0; i < 101; i++) db.update(sql("test/v3-sample"));
            Flyway.configure().dataSource(source).load().migrate();
            try (var context = repositories(source)) {
                var state = context.getBean(DashboardQuery.class).read("manager");
                assertThat(state.audit()).hasSize(100);
                assertThat(state.finance().payable()).isEqualByComparingTo("80");
                assertThat(state.finance().rawValue()).isEqualByComparingTo("48");
                assertThat(state.finance().orders().getFirst().material()).isEqualByComparingTo("32");
            }
        }
    }

    @Test
    void upgradePreservesOpenShortfallAndHistory() throws Exception {
        var source = new DriverManagerDataSource(
            "jdbc:h2:mem:upgrade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            "sa",
            ""
        );
        // 保持一个连接，避免 H2 内存库在两轮迁移之间被关闭。
        try (var connection = source.getConnection()) {
            Flyway.configure().dataSource(source).target("1").load().migrate();
            var db = new JdbcTemplate(source);
            db.update(sql("test/v1-documents"));
            db.update(sql("test/v1-event"));
            Flyway.configure().dataSource(source).load().migrate();
            // 只装配升级后补产所需的制造域。此用例不应触发新的采购申请。
            try (var context = repositories(source)) {
                var flow = context.getBean(Workflow.class);
                var ledger = context.getBean(Ledger.class);
                var query = context.getBean(DashboardQuery.class);
                var before = query.read("admin");
                assertThat(before.metrics()).containsEntry("shortfall", 2L).containsEntry("signed", 0L);
                assertThat(before.audit()).extracting(Event::action).containsExactly("scrap");
                var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
                Row replacement = tx.execute(s ->
                    flow.execute("factory", new Command("replace", 4L, null, null, null, null))
                );
                assertThat(replacement.parentId()).isEqualTo(1L);
                assertThat(replacement.qty()).isEqualTo(2);
                assertThat(ledger.find(1).amount()).isEqualByComparingTo(new BigDecimal("26000"));
                assertThat(query.read("admin").audit()).hasSize(2);
            }
        }
    }
}
