package com.leen.suite.app;

import com.leen.suite.app.ActionConverter.ActionRequest;
import com.leen.suite.app.audit.RequestTrace;
import com.leen.suite.kernel.Operation;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.*;

/** 只从注册表取动作名，拒绝把任意输入、口令、问答正文或返回值抄进审计表。 */
@Aspect
@Component
class OperationAspect {

    private final ActionRegistry actions;

    OperationAspect(ActionRegistry actions) {
        this.actions = actions;
    }

    @Around("@annotation(marker)")
    public Object describe(ProceedingJoinPoint call, Operation marker) throws Throwable {
        if (
            !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes context)
        ) return call.proceed();
        var request = context.getRequest();
        String key = marker.value();
        for (Object arg : call.getArgs()) {
            if (arg instanceof ActionRequest command && actions.names().contains(command.action())) {
                key = "business." + command.action();
            }
        }
        request.setAttribute(RequestTrace.OPERATION, key);
        Object result = call.proceed();
        // 登录方法返回后才有可信身份；退出时沿用请求开始时的账号。
        if (request.getUserPrincipal() != null) request.setAttribute(
            RequestTrace.ACTOR,
            request.getUserPrincipal().getName()
        );
        return result;
    }
}
