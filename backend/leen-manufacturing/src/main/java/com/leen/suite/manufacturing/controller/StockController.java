package com.leen.suite.manufacturing.controller;

import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.kernel.PageQuery;
import com.leen.suite.kernel.PageResult;
import com.leen.suite.manufacturing.repository.StockLedger;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

/** 仓库与主管按来源单据追溯实物收发；不提供采购价格、客户和财务分录。 */
@RestController
@RequestMapping("/api/wms")
record StockController(StockLedger stock) {
    @PostMapping("/movements/search")
    PageResult<StockLedger.Movement> movements(Principal user, @Valid @RequestBody PageQuery query) {
        AccessPolicy.requireLedger(user.getName(), "movements");
        var custom = AccessPolicy.custom(user.getName());
        if (custom == null) return PageResult.search(query, stock::recent);
        return PageResult.search(query, (term, offset, limit) ->
            stock.recent(custom.owners("ledger:movements"), term, offset, limit)
        );
    }

    @GetMapping("/movements")
    PageResult<StockLedger.Movement> legacy(Principal user, @Valid @ModelAttribute PageQuery query) {
        return movements(user, query);
    }
}
