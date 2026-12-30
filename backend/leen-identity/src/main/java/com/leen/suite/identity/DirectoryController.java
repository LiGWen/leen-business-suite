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
    private final DirectoryConverter converter;

    DirectoryController(DirectoryService directory, DirectoryConverter converter) {
        this.directory = directory;
        this.converter = converter;
    }

    record Acknowledgement(boolean ok) {}

    @GetMapping("/directory")
    DirectoryView directory() {
        return directory.read();
    }

    @Operation("department.create")
    @PostMapping("/departments")
    public Acknowledgement add(@Valid @RequestBody NewDepartment input) {
        directory.addDepartment(input.name());
        return new Acknowledgement(true);
    }

    @Operation("department.rename")
    @PutMapping("/departments/{id}")
    public Acknowledgement rename(@PathVariable long id, @Valid @RequestBody RenameDepartment input) {
        directory.rename(converter.rename(id, input));
        return new Acknowledgement(true);
    }

    record Parent(Long parentId, @jakarta.validation.constraints.Positive long version) {}

    @Operation("department.move")
    @PutMapping("/departments/{id}/parent")
    public Acknowledgement move(@PathVariable long id, @Valid @RequestBody Parent input) {
        directory.move(id, input.version(), input.parentId());
        return new Acknowledgement(true);
    }

    @Operation("department.archive")
    @PostMapping("/departments/{id}/archive")
    public Acknowledgement archive(@PathVariable long id, @Valid @RequestBody DepartmentVersion input) {
        directory.archive(id, input.version());
        return new Acknowledgement(true);
    }

    @Operation("department.restore")
    @PostMapping("/departments/{id}/restore")
    public Acknowledgement restore(@PathVariable long id, @Valid @RequestBody DepartmentVersion input) {
        directory.restore(id, input.version());
        return new Acknowledgement(true);
    }

    @Operation("account.create")
    @PostMapping("/users")
    public Acknowledgement create(@Valid @RequestBody NewUser input) {
        directory.create(converter.registration(input));
        return new Acknowledgement(true);
    }

    @Operation("account.assign")
    @PutMapping("/users/{username}")
    public Acknowledgement assign(@PathVariable String username, @Valid @RequestBody Assignment input) {
        directory.update(converter.assignment(username, input));
        return new Acknowledgement(true);
    }
}
