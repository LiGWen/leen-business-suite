package com.ligwen.suite;

import java.math.BigDecimal;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;

class UpgradeTest {
    @Test void upgradePreservesOpenShortfallAndHistory() throws Exception {
        var source=new DriverManagerDataSource("jdbc:h2:mem:upgrade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE","sa","");
        // Keep the in-memory database alive across two distinct Flyway runs.
        try (var connection=source.getConnection()) {
            Flyway.configure().dataSource(source).target("1").load().migrate();
            var db=new JdbcTemplate(source);
            db.update("""
                insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
                  ('order','客户','传动轴',100,26000,'已排产',null,'sales'),
                  ('work','传动轴','订单 #1',100,0,'已完工',1,'factory'),
                  ('batch','传动轴','订单 #1',100,0,'已检',2,'factory'),
                  ('reject','传动轴','划痕',2,0,'已报废',3,'quality'),
                  ('lot','传动轴','订单 #1',98,0,'已发完',3,'quality'),
                  ('shipment','传动轴','订单 #1',98,0,'已发货',5,'warehouse')""");
            db.update("insert into event_log(actor,action,record_id,note) values('quality','scrap',4,'划痕')");
            Flyway.configure().dataSource(source).load().migrate();
            var ledger=new Ledger(db);
            var flow=new Workflow(ledger,new Planning(ledger,db),new Fulfillment(ledger,db),new Approvals(ledger),new Materials(ledger,db));
            var before=flow.dashboard("admin");
            assertThat(before.metrics()).containsEntry("shortfall",2L).containsEntry("signed",0L);
            assertThat(before.audit()).extracting(Event::action).containsExactly("scrap");
            var tx=new TransactionTemplate(new DataSourceTransactionManager(source));
            Row replacement=tx.execute(s->flow.execute("factory",new Command("replace",4L,null,null,null,null)));
            assertThat(replacement.parentId()).isEqualTo(1L);
            assertThat(replacement.qty()).isEqualTo(2);
            assertThat(ledger.find(1).amount()).isEqualByComparingTo(new BigDecimal("26000"));
            assertThat(flow.dashboard("admin").audit()).hasSize(2);
        }
    }
}
