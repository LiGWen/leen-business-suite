package com.leen.suite.identity;

import com.leen.suite.kernel.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

/** 仅内置管理员能维护授权；所有写入均提交读取时的版本号。 */
@RestController
@RequestMapping("/api/admin/access")
class AccessController {

    private final AccessService service;

    AccessController(AccessService service) {
        this.service = service;
    }

    record RoleInput(
        @NotBlank @Pattern(regexp = "[a-z][a-z0-9_]{1,31}") String code,
        @NotBlank @Size(max = 60) String label,
        @NotNull @Pattern(regexp = "SELF|DEPARTMENT|TREE|ALL") String scopeKey,
        @NotNull Boolean enabled,
        @NotEmpty @Size(max = 100) Set<@NotBlank String> permissions,
        @NotNull @PositiveOrZero Long version
    ) {}

    record Assignment(
        @NotNull Boolean customAccess,
        @NotNull @Size(max = 64) Set<@NotBlank String> roles,
        @NotNull @Positive Long version
    ) {}

    record MenuInput(
        @NotBlank String moduleKey,
        @NotBlank @Size(max = 40) String label,
        @NotBlank @Size(max = 40) String category,
        @NotNull @Pattern(regexp = "/[a-z][a-z0-9-]{0,46}") String routePath,
        @NotNull @Min(0) @Max(9999) Integer positionNo,
        @NotNull @PositiveOrZero Long version
    ) {}

    @GetMapping
    AccessService.State read() {
        return service.read();
    }

    @Operation("access.role")
    @PutMapping("/roles")
    public Map<String, Boolean> role(@Valid @RequestBody RoleInput input) {
        service.save(input);
        return Map.of("ok", true);
    }

    @Operation("access.assign")
    @PutMapping("/users/{username}")
    public Map<String, Boolean> assign(@PathVariable String username, @Valid @RequestBody Assignment input) {
        service.assign(username, input);
        return Map.of("ok", true);
    }

    @Operation("access.menu")
    @PutMapping("/menus")
    public Map<String, Boolean> menu(@Valid @RequestBody MenuInput input) {
        service.menu(input);
        return Map.of("ok", true);
    }
}
