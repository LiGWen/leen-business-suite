package com.leen.suite.app.api;

import com.leen.suite.kernel.PageResult;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.*;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 只在业务 JSON 出口协商版本；不包装健康探针、静态文件或 Spring 自带的错误页。 */
@RestControllerAdvice(basePackages = "com.leen.suite")
class ApiResponses implements ResponseBodyAdvice<Object> {

    static final String HEADER = "X-Leen-Api";

    private record LegacyPage(List<?> records, boolean more) {}

    private record LegacyError(String code, String message, String requestId) {}

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return MappingJackson2HttpMessageConverter.class.isAssignableFrom(converter);
    }

    @Override
    public Object beforeBodyWrite(
        Object body,
        MethodParameter method,
        MediaType type,
        Class<? extends HttpMessageConverter<?>> converter,
        ServerHttpRequest request,
        ServerHttpResponse response
    ) {
        response.getHeaders().add("Vary", HEADER);
        if ("2".equals(request.getHeaders().getFirst(HEADER))) {
            return body instanceof Result<?> ? body : Result.success(body);
        }
        if (body instanceof PageResult<?> page) return new LegacyPage(page.records(), page.more());
        if (body instanceof Result<?> result) {
            if ("OK".equals(result.code())) return result.data();
            int status = ((ServletServerHttpResponse) response).getServletResponse().getStatus();
            String code = switch (result.code()) {
                case "INVALID_JSON", "VALIDATION", "INTERNAL_ERROR" -> result.code();
                default -> "BUSINESS_" + status;
            };
            return new LegacyError(code, result.message(), result.requestId());
        }
        return body;
    }
}
