package com.leen.suite.crm.controller;

import com.leen.suite.crm.application.CustomerQuery;
import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.kernel.LedgerPage;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/crm")
record CustomerController(CustomerQuery customers) {
    @GetMapping("/customers")
    LedgerPage<CustomerSummary> search(
        Principal user,
        @RequestParam(defaultValue = "") String keyword,
        @RequestParam(defaultValue = "1") int page
    ) {
        return customers.search(user.getName(), keyword, page);
    }
}
