package com.leen.suite.app;

import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Operation;
import com.leen.suite.kernel.Row;
import com.leen.suite.reporting.Dashboard;
import com.leen.suite.reporting.DashboardQuery;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

/** 只从已认证会话取经办人；查询和写操作各有自己的事务边界。 */
@RestController
@RequestMapping("/api")
class SuiteApi {

    private final Workflow workflow;
    private final DashboardQuery query;

    SuiteApi(Workflow workflow, DashboardQuery query) {
        this.workflow = workflow;
        this.query = query;
    }

    @GetMapping("/state")
    Dashboard state(Principal user) {
        return query.read(user.getName());
    }

    @Operation("business.action")
    @PostMapping("/actions")
    public Row action(Principal user, @Valid @RequestBody Command command) {
        return workflow.execute(user.getName(), command);
    }
}
