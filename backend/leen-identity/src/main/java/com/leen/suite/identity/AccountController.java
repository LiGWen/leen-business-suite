package com.leen.suite.identity;

import com.leen.suite.kernel.AccessPolicy;
import jakarta.servlet.http.*;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 认证响应只返回界面需要的身份与权限，绝不直接序列化 Spring Security 的认证对象。 */
@RestController
@RequestMapping("/api")
class AccountController {

    private final AuthenticationManager auth;
    private final IdentityAudit audit;

    AccountController(AuthenticationManager auth, IdentityAudit audit) {
        this.auth = auth;
        this.audit = audit;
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
        Set<String> ledgers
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
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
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
        var staff = (StaffIdentity) auth.getPrincipal();
        String role = staff.role();
        return new Account(
            staff.getUsername(),
            role,
            staff.department(),
            AccessPolicy.actions(role),
            AccessPolicy.modules(role),
            AccessPolicy.ledgers(role)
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
