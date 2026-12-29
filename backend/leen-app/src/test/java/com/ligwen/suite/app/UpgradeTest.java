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
