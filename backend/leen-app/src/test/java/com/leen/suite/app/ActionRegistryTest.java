package com.leen.suite.app;

import static org.assertj.core.api.Assertions.*;

import com.leen.suite.kernel.ActionModule;
import com.leen.suite.kernel.BusinessException;
import com.leen.suite.kernel.Command;
import java.util.List;
import org.junit.jupiter.api.Test;

class ActionRegistryTest {

    @Test
    void duplicateNamesFailAtAssemblyRatherThanDependingOnBeanOrder() {
        ActionModule sales = actions -> actions.bind("win", (command, actor) -> null);
        ActionModule conflict = actions -> actions.bind("win", (command, actor) -> null);
        assertThatThrownBy(() -> new ActionRegistry(List.of(sales, conflict)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("win");
    }

    @Test
    void readOnlyAssistantCannotBeDispatchedAsAWrite() {
        var registry = new ActionRegistry(List.of());
        var command = new Command("ask", null, null, null, null, null);
        assertThatThrownBy(() -> registry.dispatch(command, "admin"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("未知操作");
    }
}
