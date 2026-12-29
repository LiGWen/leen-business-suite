package com.ligwen.suite.identity;

import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** 仅内置管理员可访问，路由权限集中配置在 SessionSecurity。 */
@RestController
@RequestMapping("/api/admin")
class DirectoryController {

    private final DirectoryService directory;

    DirectoryController(DirectoryService directory) {
        this.directory = directory;
    }

    record NewDepartment(String name) {}

    record NewUser(String username, String password, String role, Long departmentId) {}

    record Assignment(String role, Long departmentId, Boolean enabled) {}

    @GetMapping("/directory")
    DirectoryService.Directory directory() {
        return directory.read();
    }

    @PostMapping("/departments")
    Map<String, Boolean> add(@RequestBody NewDepartment input) {
        directory.addDepartment(input.name());
        return Map.of("ok", true);
    }

    @PostMapping("/users")
    Map<String, Boolean> create(@RequestBody NewUser input) {
        directory.create(input.username(), input.password(), input.role(), input.departmentId());
        return Map.of("ok", true);
    }

    @PutMapping("/users/{username}")
    Map<String, Boolean> assign(@PathVariable String username, @RequestBody Assignment input) {
        directory.update(username, input.role(), input.departmentId(), input.enabled());
        return Map.of("ok", true);
    }
}
