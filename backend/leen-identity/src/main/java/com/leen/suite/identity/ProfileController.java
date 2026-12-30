package com.leen.suite.identity;

import com.leen.suite.kernel.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
class ProfileController {

    private final ProfileService service;

    ProfileController(ProfileService service) {
        this.service = service;
    }

    record Profile(
        @NotBlank @Size(max = 60) String displayName,
        @NotNull @Size(max = 100) String contact,
        String positionCode,
        @Positive long version
    ) {}

    record Post(
        @NotBlank @Pattern(regexp = "[a-z][a-z0-9_]{1,31}") String code,
        @NotBlank @Size(max = 60) String label,
        @NotNull Boolean enabled
    ) {}

    record Reset(@NotBlank String password, @Positive long version) {
        @Override
        public String toString() {
            return "Reset[已隐藏]";
        }
    }

    @GetMapping("/profiles")
    ProfileService.State read() {
        return service.read();
    }

    @Operation("account.profile")
    @PutMapping("/users/{username}/profile")
    public DirectoryController.Acknowledgement profile(
        @PathVariable String username,
        @Valid @RequestBody Profile input
    ) {
        service.profile(username, input);
        return new DirectoryController.Acknowledgement(true);
    }

    @Operation("account.reset")
    @PutMapping("/users/{username}/password")
    public DirectoryController.Acknowledgement reset(@PathVariable String username, @Valid @RequestBody Reset input) {
        service.reset(username, input);
        return new DirectoryController.Acknowledgement(true);
    }

    @Operation("position.save")
    @PutMapping("/positions")
    public DirectoryController.Acknowledgement position(@Valid @RequestBody Post input) {
        service.position(input);
        return new DirectoryController.Acknowledgement(true);
    }
}
