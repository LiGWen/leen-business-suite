package com.leen.suite.identity;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

/** HTTP 边界负责认证和管理端隔离，业务动作权限仍由工作流逐条判断。 */
@Configuration
class SessionSecurity {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager accounts(AccountLookup lookup, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(lookup);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityFilterChain security(
        HttpSecurity http,
        AccessResolver resolver,
        AuthenticationEntryPoint entryPoint,
        AccessDeniedHandler denied
    ) throws Exception {
        // 自定义头使跨域写请求触发预检。这里只接受同源调用，不开放跨域凭据。
        return http
            .csrf(c ->
                c.ignoringRequestMatchers(
                    r -> r.getRequestURI().startsWith("/api/") && "1".equals(r.getHeader("X-Leen"))
                )
            )
            .addFilterBefore(new SessionRevisionFilter(resolver), AnonymousAuthenticationFilter.class)
            .authorizeHttpRequests(a ->
                a
                    .requestMatchers("/api/login", "/actuator/health", "/error")
                    .permitAll()
                    .requestMatchers("/api/admin/**")
                    .hasRole("admin")
                    .requestMatchers("/api/**")
                    .authenticated()
                    .anyRequest()
                    .permitAll()
            )
            .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint).accessDeniedHandler(denied))
            .logout(l -> l.disable())
            .build();
    }
}
