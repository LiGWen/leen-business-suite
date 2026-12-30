package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
import jakarta.servlet.http.*;
import java.util.Map;
import java.util.Set;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;

/** 认证响应只返回界面需要的身份与权限，绝不直接序列化 Spring Security 的认证对象。 */
@RestController
@RequestMapping("/api")
class AccountController {

    private final AuthenticationManager auth;
    private final IdentityAudit audit;

    private final AccessResolver resolver;
    private final MenuMapper menus;

    private final AdminViews views;

    AccountController(
        AuthenticationManager auth,
        IdentityAudit audit,
        AccessResolver resolver,
        MenuMapper menus,
        AdminViews views
    ) {
        this.views = views;
        this.auth = auth;
        this.audit = audit;
        this.resolver = resolver;
        this.menus = menus;
    }

    record Login(@jakarta.validation.constraints.NotBlank(message = "请填写账号") String username, String password) {
        @Override
        public String toString() {
            return "Login[已隐藏]";
        }
    }

    record Account(
        String username,
        String role,
        String department,
        Set<String> actions,
        Set<String> modules,
        Set<String> ledgers,
        Set<String> roleCodes,
        boolean customAccess,
        java.util.List<AdminViews.Menu> navigation
    ) {}

    @com.leen.suite.kernel.Operation("session.login")
    @PostMapping("/login")
    public Account login(
        @jakarta.validation.Valid @RequestBody Login body,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Authentication identity;
        try {
            // 与建号时使用相同的字节上限，避免超长输入进入 BCrypt。
            if (!AccountLookup.validPassword(body.password())) throw new BadCredentialsException("账号或密码错误");
            identity = auth.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(body.username(), body.password())
            );
        } catch (AuthenticationException failure) {
            // 不把用户误填在账号框中的任意文本写入管理日志。
            audit.record("—", "登录失败");
            throw IdentityError.IAM_LOGIN_FAILED.reject("账号或密码错误");
        }
        audit.record(identity.getName(), "登录成功");
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(identity);
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
        return me(identity);
    }

    @GetMapping("/me")
    Account me(Authentication auth) {
        var session = (StaffIdentity) auth.getPrincipal();
        var staff = session.access() == null ? resolver.resolve(session) : session;
        if (staff == null) throw IdentityError.IAM_LOGIN_FAILED.reject("账号状态已变更，请重新登录");
        String role = staff.role();
        var custom = staff.access();
        var visible = custom == null ? AccessPolicy.modules(role) : custom.keys("menu:");
        return new Account(
            staff.getUsername(),
            role,
            staff.department(),
            custom == null ? AccessPolicy.actions(role) : custom.keys("action:"),
            visible,
            custom == null ? AccessPolicy.ledgers(role) : custom.keys("ledger:"),
            custom == null ? Set.of(role) : custom.roles(),
            custom != null,
            views.menus(
                menus
                    .selectList(null)
                    .stream()
                    .filter(m -> visible.contains(m.moduleKey()))
                    .toList()
            )
        );
    }

    @com.leen.suite.kernel.Operation("session.logout")
    @PostMapping("/logout")
    public Map<String, Boolean> logout(Authentication auth, HttpSession session) {
        session.invalidate();
        SecurityContextHolder.clearContext();
        audit.record(auth.getName(), "退出登录");
        return Map.of("ok", true);
    }
}
