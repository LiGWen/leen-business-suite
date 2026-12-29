package com.ligwen.suite.crm.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ligwen.suite.crm.domain.Opportunity;
import com.ligwen.suite.crm.repository.SalesRepository;
import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Row;
import java.math.BigDecimal;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** 独立验证用例的授权、参数与调用顺序，无需 Spring 容器或真实数据库。 */
class SalesTest {

    private final SalesRepository repository = mock(SalesRepository.class);
    private final Sales sales = new Sales(repository);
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
    void winningUsesOnlyTheLockedOpportunityId() {
        when(repository.lockOpen(8L)).thenReturn(lead);
        var actions = new HashMap<String, ActionModule.Handler>();
        sales.register(actions::put);
        actions.get("win").handle(new Command("win", 8L, "其他客户", "其他产品", 1, BigDecimal.ONE), "sales");
        var sequence = inOrder(repository);
        sequence.verify(repository).lockOpen(8L);
        sequence.verify(repository).close(lead, Opportunity.Stage.WON);
        sequence.verify(repository).convert(8L, "sales");
    }

    @Test
    void invalidProductDoesNotWriteALead() {
        var invalid = new Command("lead", null, "示例工厂", "轴".repeat(121), 20, BigDecimal.TEN);
        assertThatThrownBy(() -> sales.create(invalid, "sales")).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void domainRejectsFractionalCents() {
        assertThatThrownBy(() -> new Opportunity("客户", "轴", 2, new BigDecimal("12.345"))).isInstanceOf(
            IllegalArgumentException.class
        );
    }
}
