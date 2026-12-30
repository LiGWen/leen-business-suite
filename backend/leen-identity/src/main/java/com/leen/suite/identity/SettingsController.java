package com.leen.suite.identity;

import com.leen.suite.kernel.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class SettingsController {

    private final SettingsService settings;

    private final AdminViews views;

    SettingsController(SettingsService settings, AdminViews views) {
        this.views = views;
        this.settings = settings;
    }

    record Update(
        @NotNull @Pattern(regexp = "[a-z][a-z0-9_]{1,31}") String groupKey,
        @NotNull @Pattern(regexp = "[a-z][a-zA-Z0-9_]{1,31}") String code,
        @NotNull @Size(max = 120) String label,
        @NotNull Boolean enabled,
        @Min(0) @Max(9999) int positionNo,
        @NotNull @PositiveOrZero Long version
    ) {}

    @GetMapping("/preferences")
    SettingsService.Preferences preferences() {
        return settings.preferences();
    }

    @GetMapping("/admin/settings")
    List<AdminViews.Option> read() {
        return views.options(settings.read());
    }

    @Operation("settings.save")
    @PutMapping("/admin/settings")
    public Map<String, Boolean> save(@Valid @RequestBody Update input) {
        settings.save(input);
        return Map.of("ok", true);
    }

    @Operation("settings.refresh")
    @PostMapping("/admin/settings/refresh")
    public SettingsService.Preferences refresh() {
        return settings.refresh();
    }
}
