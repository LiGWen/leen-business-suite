package com.ligwen.suite.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** 在授权之前核对个人账号版本。改岗时不把已有会话直接升级为新的权限。 */
final class SessionRevisionFilter extends OncePerRequestFilter {

    private final AccountLookup accounts;

    SessionRevisionFilter(AccountLookup accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException
    {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof StaffIdentity staff && !accounts.isCurrent(staff)) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) session.invalidate();
            // 前端静态资源和重新登录仍可访问；受保护接口由后续授权过滤器统一返回 401。
        }
        chain.doFilter(request, response);
    }
}
