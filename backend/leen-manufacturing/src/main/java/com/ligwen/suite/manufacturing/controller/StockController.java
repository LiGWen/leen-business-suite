package com.ligwen.suite.manufacturing.controller;

import com.ligwen.suite.kernel.AccessPolicy;
import com.ligwen.suite.kernel.LedgerPage;
import com.ligwen.suite.manufacturing.repository.StockLedger;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

/** 仓库与主管按来源单据追溯实物收发；不提供采购价格、客户和财务分录。 */
@RestController
@RequestMapping("/api/wms")
record StockController(StockLedger stock) {
    @GetMapping("/movements")
    LedgerPage<StockLedger.Movement> movements(
        Principal user,
        @RequestParam(defaultValue = "") String keyword,
        @RequestParam(defaultValue = "1") int page
    ) {
        AccessPolicy.requireLedger(user.getName(), "movements");
        return LedgerPage.search(keyword, page, stock::recent);
    }
}
