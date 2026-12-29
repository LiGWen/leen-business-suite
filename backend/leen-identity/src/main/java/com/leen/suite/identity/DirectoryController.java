package com.leen.suite.identity;

import com.leen.suite.identity.DirectoryRequests.*;
import com.leen.suite.kernel.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** 仅内置管理员可访问，路由权限集中配置在 SessionSecurity。 */
@RestController
@RequestMapping("/api/admin")
class DirectoryController {

    private final DirectoryService directory;

    DirectoryController(DirectoryService directory) {
        this.directory = directory;
    }

    record Result(boolean ok) {}

    @GetMapping("/directory")
    DirectoryView directory() {
        return directory.read();
    }

    @Operation("department.create")
    @PostMapping("/departments")
    public Result add(@Valid @RequestBody NewDepartment input) {
        directory.addDepartment(input);
        return new Result(true);
    }

    @Operation("department.rename")
    @PutMapping("/departments/{id}")
    public Result rename(@PathVariable long id, @Valid @RequestBody RenameDepartment input) {
        directory.rename(id, input);
        return new Result(true);
    }

    @Operation("department.archive")
    @PostMapping("/departments/{id}/archive")
    public Result archive(@PathVariable long id, @Valid @RequestBody DepartmentVersion input) {
        directory.archive(id, input.version());
        return new Result(true);
    }

    @Operation("department.restore")
    @PostMapping("/departments/{id}/restore")
    public Result restore(@PathVariable long id, @Valid @RequestBody DepartmentVersion input) {
        directory.restore(id, input.version());
        return new Result(true);
    }

    @Operation("account.create")
    @PostMapping("/users")
    public Result create(@Valid @RequestBody NewUser input) {
        directory.create(input);
        return new Result(true);
    }

    @Operation("account.assign")
    @PutMapping("/users/{username}")
    public Result assign(@PathVariable String username, @Valid @RequestBody Assignment input) {
        directory.update(username, input);
        return new Result(true);
    }
}
