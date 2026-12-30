package com.leen.suite.app.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leen.suite.kernel.CommonError;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** Spring Security 在控制器之前终止请求，复用同一失败模型，不重定向或暴露认证细节。 */
@Component
record ApiAccessHandler(ObjectMapper json) implements AuthenticationEntryPoint, AccessDeniedHandler {
    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException ex
    ) throws IOException {
        write(request, response, CommonError.UNAUTHENTICATED, "登录已失效，请重新登录");
    }

    @Override
    public void handle(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException ex
    ) throws IOException {
        write(request, response, CommonError.FORBIDDEN, "当前账号无权执行此操作");
    }

    private void write(
        HttpServletRequest request,
        HttpServletResponse response,
        CommonError error,
        String message
    ) throws IOException {
        response.setStatus(error.status());
        response.addHeader("Vary", ApiResponses.HEADER);
        if (!"2".equals(request.getHeader(ApiResponses.HEADER))) return;
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), Result.failure(error, message));
    }
}
