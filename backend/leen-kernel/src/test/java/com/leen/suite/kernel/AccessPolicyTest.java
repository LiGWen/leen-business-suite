package com.leen.suite.kernel;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AccessPolicyTest {

    @Test
    void unauthenticatedWorkCannotDefaultToAnAdministratorForAudit() {
        assertThatThrownBy(AccessPolicy::currentActor).isInstanceOf(
            org.springframework.web.server.ResponseStatusException.class
        );
    }

    @Test
    void initialAndFinalApprovalRemainSeparate() {
        assertThat(AccessPolicy.actions("manager"))
            .contains("firstPass", "firstDeny")
            .doesNotContain("finalPass", "finalDeny");
        assertThat(AccessPolicy.actions("admin"))
            .contains("finalPass", "finalDeny")
            .doesNotContain("firstPass", "firstDeny");
    }

    @Test
    void maskingDoesNotChangeTheOriginalOrder() {
        var order = new Row(7, "order", "示例工厂", "传动轴", 12, BigDecimal.TEN, "待排产", 3L, "sales", null);
        var masked = order.mask("factory");
        assertThat(masked.title()).isEqualTo("客户 #7");
        assertThat(masked.amount()).isZero();
        assertThat(order.mask("sales").amount()).isEqualByComparingTo("10");
        assertThat(order.mask("manager").title()).isEqualTo("示例工厂");
    }
}
