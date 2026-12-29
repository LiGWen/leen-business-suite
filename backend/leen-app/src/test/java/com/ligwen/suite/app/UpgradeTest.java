package com.ligwen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.PurchaseRequest;
import com.ligwen.suite.reporting.*;
import java.math.BigDecimal;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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
    void postgresUpgradeUsesSeparateTemporarySchema() {
        String url = System.getenv("TEST_DB_URL");
        String schema = "upgrade_" + java.util.UUID.randomUUID().toString().replace("-", "");
        var source = new DriverManagerDataSource(url, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"));
        var db = new JdbcTemplate(source);
        db.execute("create schema " + schema);
        try {
            var isolated = new DriverManagerDataSource(
                url + "?currentSchema=" + schema,
                source.getUsername(),
                source.getPassword()
            );
            verifyV5Upgrade(isolated);
        } finally {
            db.execute("drop schema " + schema + " cascade");
        }
    }

    private void verifyV5Upgrade(DriverManagerDataSource source) {
        Flyway.configure().dataSource(source).target("5").load().migrate();
        var db = new JdbcTemplate(source);
        db.update(
            """
            insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
              ('lead','南山','阀体',4,1200.05,'已成交',null,'sales'),
              ('contact','南山','确认图纸',0,0,'已跟进',1,'sales'),
              ('order','南山','阀体',4,1200.05,'已排产',1,'admin'),
              ('work','阀体','订单 #3',4,0,'已完工',3,'factory'),
              ('lead','南山','阀芯',3,70,'跟进中',null,'sales'),
              ('lead','南山','阀芯',3,70,'跟进中',null,'admin'),
              ('batch','阀体','订单 #3',4,0,'已检',4,'factory'),
              ('lot','阀体','订单 #3',4,0,'已入库',7,'quality'),
              ('shipment','阀体','订单 #3',3,0,'已派车',8,'warehouse'),
              ('raw','A','收料',9,0,'已收料',null,'office'),
              ('allocation','A','领料',2,0,'已领用',4,'factory'),
              ('allocation','A','预留',1,0,'已预留',4,'factory'),
              ('raw','A','在途',5,0,'待收料',null,'office')"""
        );
        db.update(
            """
            insert into event_log(actor,action,record_id,note) values
                ('warehouse','issue',4,''),('warehouse','ship',9,''),('warehouse','receiveRaw',10,'')"""
        );
        var flyway = Flyway.configure().dataSource(source).load();
        flyway.migrate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(db.queryForObject("select count(*) from crm_customer", Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("select count(*) from crm_opportunity", Integer.class)).isEqualTo(3);
        assertThat(
            db.queryForObject(
                "select count(*) from (select * from document except select * from document_read) diff",
                Integer.class
            )
        ).isZero();
        assertThat(
            db.queryForObject(
                "select account_owner from sales_order s join crm_customer c on s.customer_id=c.id where document_id=3",
                String.class
            )
        ).isEqualTo("sales");
        assertThat(db.queryForObject("select order_id from mes_work_order where document_id=4", Long.class)).isEqualTo(
            3L
        );
        assertThat(
            db.queryForList("select units_delta from inventory_movement order by source_id", Integer.class)
        ).containsExactly(4, -3, 9, -2);
        assertThat(
            db.queryForObject("select operator_name from inventory_movement where source_id=11", String.class)
        ).isEqualTo("warehouse");
        assertThat(
            db.queryForObject("select operator_name from inventory_movement where source_id=8", String.class)
        ).isNull();
        assertThat(new com.ligwen.suite.manufacturing.repository.StockLedger(db).availableRaw("A")).isEqualTo(6L);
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
            db.update(
                """
                insert into document(kind,title,detail,qty,amount,status,owner)
                values ('employee','示例员工','销售',0,0,'在职','office')
                """
            );
            Flyway.configure().dataSource(source).load().migrate();
            assertThat(db.queryForObject("select count(*) from staff_account", Integer.class)).isZero();
            var query = new DashboardQuery(db);
            assertThat(query.read("office").records()).extracting(Row::owner).containsExactly("office");
            assertThat(query.read("sales").records()).isEmpty();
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
            db.update(
                """
                insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
                  ('order','客户','箱体',2,100,'已排产',null,'sales'),
                  ('purchase','供应商','A',5,80,'已到货',null,'office'),
                  ('raw','A','收料',5,0,'已收料',2,'office'),
                  ('work','箱体','生产',2,0,'生产中',1,'factory'),
                  ('allocation','A','领料',2,0,'已领用',4,'factory')"""
            );
            db.update(
                """
                insert into event_log(actor,action,record_id,note) values
                  ('office','arrive',2,''),('warehouse','receiveRaw',3,''),('warehouse','issue',4,'')"""
            );
            for (int i = 0; i < 101; i++) db.update(
                "insert into event_log(actor,action,record_id,note) values('factory','sample',4,'')"
            );
            Flyway.configure().dataSource(source).load().migrate();
            var state = new DashboardQuery(db).read("manager");
            assertThat(state.audit()).hasSize(100);
            assertThat(state.finance().payable()).isEqualByComparingTo("80");
            assertThat(state.finance().rawValue()).isEqualByComparingTo("48");
            assertThat(state.finance().orders().getFirst().material()).isEqualByComparingTo("32");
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
            db.update(
                """
                insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
                  ('order','客户','传动轴',100,26000,'已排产',null,'sales'),
                  ('work','传动轴','订单 #1',100,0,'已完工',1,'factory'),
                  ('batch','传动轴','订单 #1',100,0,'已检',2,'factory'),
                  ('reject','传动轴','划痕',2,0,'已报废',3,'quality'),
                  ('lot','传动轴','订单 #1',98,0,'已发完',3,'quality'),
                  ('shipment','传动轴','订单 #1',98,0,'已发货',5,'warehouse')"""
            );
            db.update("insert into event_log(actor,action,record_id,note) values('quality','scrap',4,'划痕')");
            Flyway.configure().dataSource(source).load().migrate();
            // 只装配升级后补产所需的制造域。此用例不应触发新的采购申请。
            try (var context = new AnnotationConfigApplicationContext()) {
                context.registerBean(JdbcTemplate.class, () -> db);
                context.registerBean(JdbcLedger.class);
                context.registerBean(PurchaseRequest.class, () -> (command, actor) -> {
                    throw new AssertionError("补产不能自动采购");
                });
                context.scan("com.ligwen.suite.manufacturing");
                context.register(Workflow.class, ActionRegistry.class, DashboardQuery.class);
                context.refresh();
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
