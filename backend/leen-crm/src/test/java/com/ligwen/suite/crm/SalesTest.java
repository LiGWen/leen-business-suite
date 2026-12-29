package com.ligwen.suite.crm;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Ledger;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** 只运行 CRM 和共享契约；无需 Spring 容器、数据库或制造模块。 */
class SalesTest {

    private final Ledger ledger = mock(Ledger.class);
    private final Sales sales = new Sales(ledger);
    private final Row lead = new Row(
        8,
        "lead",
        "示例工厂",
        "传动轴",
        20,
        BigDecimal.TEN,
        "跟进中",
        null,
        "sales",
        null
    );

    @Test
    void winningCopiesContractFromLockedLeadInsteadOfSubmittedFields() {
        when(ledger.lock(8L, "lead", "跟进中")).thenReturn(lead);
        var actions = new HashMap<String, ActionModule.Handler>();
        sales.register(actions::put);
        actions.get("win").handle(new Command("win", 8L, "其他客户", "其他产品", 1, BigDecimal.ONE), "sales");
        var sequence = inOrder(ledger);
        sequence.verify(ledger).move(lead, "已成交");
        sequence.verify(ledger).insert("order", "示例工厂", "传动轴", 20, BigDecimal.TEN, "待排产", 8L, "sales");
    }

    @Test
    void invalidProductDoesNotWriteALead() {
        var invalid = new Command("lead", null, "示例工厂", "轴".repeat(121), 20, BigDecimal.TEN);
        assertThatThrownBy(() -> sales.create(invalid, "sales")).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(ledger);
    }
}
