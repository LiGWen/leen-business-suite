package com.leen.suite.crm.controller;

import com.leen.suite.crm.application.CustomerQuery;
import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.kernel.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/crm")
class CustomerController {

    private final CustomerQuery customers;

    CustomerController(CustomerQuery customers) {
        this.customers = customers;
    }

    record Memo(@NotNull CustomerQuery.Edit operation, @NotNull @Size(max = 160) String text, @Positive long version) {}

    record CustomerView(
        @com.fasterxml.jackson.annotation.JsonUnwrapped CustomerSummary customer,
        Set<String> buttons
    ) {}

    @PostMapping("/customers/search")
    PageResult<CustomerView> search(Principal user, @Valid @RequestBody PageQuery query) {
        var page = customers.search(user.getName(), query);
        var rows = page
            .records()
            .stream()
            .map(row -> new CustomerView(row, customers.buttons(user.getName(), row.owner())))
            .toList();
        return new PageResult<>(rows, page.more(), page.page(), page.size());
    }

    @Operation("crm.memo")
    @PutMapping("/customers/{id}/memo")
    public Map<String, Boolean> memo(Principal user, @PathVariable long id, @Valid @RequestBody Memo input) {
        customers.change(user.getName(), id, input.version(), input.operation(), input.text());
        return Map.of("ok", true);
    }

    @Operation("crm.export")
    @PostMapping("/customers/export")
    public List<CustomerSummary> export(Principal user, @Valid @RequestBody PageQuery query) {
        return customers.export(user.getName(), query);
    }

    /** 兼容 0.7 客户端，不给 GET 添加请求体。 */
    @GetMapping("/customers")
    PageResult<CustomerView> legacy(Principal user, @Valid @ModelAttribute PageQuery query) {
        return search(user, query);
    }
}
