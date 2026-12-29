package com.leen.suite.app.audit;

import com.leen.suite.kernel.LedgerPage;
import com.leen.suite.kernel.PageQuery;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** 受 /api/admin/** 路由权限保护。查询本身不写操作表，避免翻页时产生新行。 */
@RestController
@RequestMapping("/api/admin/operations")
record OperationController(OperationLog log) {
    @PostMapping("/search")
    LedgerPage<OperationLog.Entry> search(@Valid @RequestBody PageQuery query) {
        return log.search(query);
    }
}
