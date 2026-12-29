package com.ligwen.suite;

import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Configuration
class Sessions {
    static final List<String> ROLES = List.of("admin", "sales", "factory", "quality", "warehouse", "office", "manager", "viewer");

    @Bean
    AuthenticationManager accounts(Environment env) {
        var store = new InMemoryUserDetailsManager();
        var encoder = new BCryptPasswordEncoder();
        String shared = env.getProperty("LEEN_DEMO_PASSWORD");
        for (String role : ROLES) {
            String password = env.getProperty("LEEN_PASSWORD_" + role.toUpperCase(Locale.ROOT), shared);
            if (password == null || password.isBlank() || password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
                throw new IllegalStateException("Set LEEN_PASSWORD_" + role.toUpperCase(Locale.ROOT) + " (12+ characters, <=72 bytes), or LEEN_DEMO_PASSWORD for a local demo");
            store.createUser(User.withUsername(role).password(encoder.encode(password)).roles(role).build());
        }
        var provider = new DaoAuthenticationProvider(store);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        // Same-origin only. A custom header requires preflight across origins; no CORS origins are enabled.
        return http.csrf(c -> c.ignoringRequestMatchers(r -> r.getRequestURI().startsWith("/api/") && "1".equals(r.getHeader("X-Leen"))))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/login", "/actuator/health", "/error").permitAll()
                .requestMatchers("/api/**").authenticated().anyRequest().permitAll())
            .exceptionHandling(e -> e.authenticationEntryPoint((r,s,t) -> s.setStatus(401)))
            .logout(l -> l.disable()).build();
    }
}

@RestController
@RequestMapping("/api")
class AccountController {
    private final AuthenticationManager auth;
    AccountController(AuthenticationManager auth) { this.auth = auth; }
    record Login(String username, String password) {}
    record Account(String username, String role) {}

    @PostMapping("/login")
    Account login(@RequestBody Login body, HttpServletRequest req, HttpServletResponse res) {
        try {
            var identity = auth.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(body.username(),body.password()));
            if (req.getSession(false) != null) req.getSession().invalidate();
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(identity);
            SecurityContextHolder.setContext(context);
            new HttpSessionSecurityContextRepository().saveContext(context, req, res);
            return me(identity);
        } catch (AuthenticationException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }
    }

    @GetMapping("/me") Account me(Authentication a) { return new Account(a.getName(), a.getName()); }
    @PostMapping("/logout") Map<String,Boolean> logout(HttpSession session) {
        session.invalidate();
        SecurityContextHolder.clearContext();
        return Map.of("ok",true);
    }
}
