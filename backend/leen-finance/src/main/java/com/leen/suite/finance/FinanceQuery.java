package com.leen.suite.finance;

import com.leen.suite.kernel.Row;
import java.util.List;
import org.springframework.stereotype.Service;

/** 按事件发生顺序逐行回放，不截断为最近 100 条，也不在内存中复制完整事件表。 */
@Service
public class FinanceQuery {

    private final FinanceMapper finance;

    FinanceQuery(FinanceMapper finance) {
        this.finance = finance;
    }

    public Finance read(List<Row> rows) {
        var books = new CostBooks(rows);
        finance.replay(context -> {
            var event = context.getResultObject();
            books.post(event.action(), event.recordId());
        });
        return books.snapshot();
    }
}
