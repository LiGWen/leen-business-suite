package com.leen.suite.crm.controller;

import com.leen.suite.crm.application.CustomerQuery;
import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.kernel.PageQuery;
import com.leen.suite.kernel.PageResult;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/crm")
record CustomerController(CustomerQuery customers) {
    @PostMapping("/customers/search")
    PageResult<CustomerSummary> search(Principal user, @Valid @RequestBody PageQuery query) {
        return customers.search(user.getName(), query);
    }

    /** 兼容 0.7 客户端，不给 GET 添加请求体。 */
    @GetMapping("/customers")
    PageResult<CustomerSummary> legacy(Principal user, @Valid @ModelAttribute PageQuery query) {
        return search(user, query);
    }
}
