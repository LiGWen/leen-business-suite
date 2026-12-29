package com.ligwen.suite.app;

import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.reporting.Dashboard;
import com.ligwen.suite.reporting.DashboardQuery;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

/** 只从已认证会话取经办人；查询和写操作各有自己的事务边界。 */
@RestController
@RequestMapping("/api")
record SuiteApi(Workflow workflow, DashboardQuery query) {
    @GetMapping("/state")
    Dashboard state(Principal user) {
        return query.read(user.getName());
    }

    @PostMapping("/actions")
    Row action(Principal user, @RequestBody Command command) {
        return workflow.execute(user.getName(), command);
    }
}
