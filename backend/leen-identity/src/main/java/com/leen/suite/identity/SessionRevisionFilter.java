package com.leen.suite.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** 版本校验和授权取自同一数据库快照。替换当前请求上下文，不修改同一会话中并行请求的身份。 */
final class SessionRevisionFilter extends OncePerRequestFilter {

    private final AccessResolver resolver;

    SessionRevisionFilter(AccessResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException
    {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof StaffIdentity staff) {
            // 同一浏览器另一标签页换号后，旧页面不能以新账号读写。该头只作一致性检查，绝不授予身份。
            String expected = request.getHeader("X-Leen-Actor");
            if (expected != null && !staff.getUsername().equals(expected)) {
                SecurityContextHolder.clearContext();
                chain.doFilter(request, response);
                return;
            }
            var resolved = resolver.resolve(staff);
            if (resolved == null) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) session.invalidate();
            } else if (resolved != staff) {
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(resolved, null, resolved.getAuthorities())
                );
                SecurityContextHolder.setContext(context);
            }
        }
        chain.doFilter(request, response);
    }
}
