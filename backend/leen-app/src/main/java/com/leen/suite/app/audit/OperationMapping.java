package com.leen.suite.app.audit;

import com.leen.suite.kernel.Operation;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;

/** 参数转换或校验失败时不会进入控制器切面，因此在解析请求体之前先保存操作类别。 */
@Configuration(proxyBeanMethods = false)
class OperationMapping implements WebMvcConfigurer, HandlerInterceptor {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            var marker = method.getMethodAnnotation(Operation.class);
            if (marker != null) request.setAttribute(RequestTrace.OPERATION, marker.value());
        }
        if (request.getUserPrincipal() != null) request.setAttribute(
            RequestTrace.ACTOR,
            request.getUserPrincipal().getName()
        );
        return true;
    }
}
