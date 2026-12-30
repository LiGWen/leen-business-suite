package com.leen.suite.app.api;

import static com.leen.suite.kernel.CommonError.*;

import com.leen.suite.kernel.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** MVC 统一出口。保留 Spring 的 HTTP 状态和 Allow 等响应头，不返回输入原值、SQL 或异常堆栈。 */
@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Result<Void>> business(BusinessException ex) {
        return ResponseEntity.status(ex.code().status()).body(Result.failure(ex.code(), ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Result<Void>> denied() {
        return business(FORBIDDEN.reject("当前账号无权执行此操作"));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
        Exception ex,
        Object body,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request
    ) {
        // 客户端明确拒收 JSON 时保留 406，避免异常处理再次触发内容协商失败。
        if (status.value() == 406) return new ResponseEntity<>(null, headers, status);
        Result<Void> failure;
        if (ex instanceof MethodArgumentNotValidException invalid) {
            var field = invalid.getBindingResult().getFieldError();
            String message =
                field == null || field.isBindingFailure() ? "请检查请求字段及其格式" : field.getDefaultMessage();
            failure = Result.failure(VALIDATION, message);
        } else if (ex instanceof HttpMessageNotReadableException) {
            failure = Result.failure(INVALID_JSON, "请检查必填字段与数字格式，数量必须为整数");
        } else if (status.is5xxServerError()) {
            failure = internal(ex);
        } else {
            failure = switch (status.value()) {
                case 404 -> Result.failure(NOT_FOUND, "接口或资源不存在");
                case 405 -> Result.failure(METHOD_NOT_ALLOWED, "请求方法不支持");
                case 415 -> Result.failure(UNSUPPORTED_MEDIA_TYPE, "请使用 JSON 请求体");
                default -> Result.failure(VALIDATION, "请检查请求参数及其格式");
            };
        }
        return super.handleExceptionInternal(ex, failure, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Result<Void>> unexpected(Exception ex) {
        return ResponseEntity.internalServerError().body(internal(ex));
    }

    private Result<Void> internal(Exception ex) {
        LOG.error(
            "Unhandled failure type={} location={}",
            ex.getClass().getName(),
            java.util.Arrays.stream(ex.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith("com.leen."))
                .findFirst()
                .orElse(null)
        );
        return Result.failure(INTERNAL_ERROR, "服务处理失败，请凭请求编号联系管理员");
    }
}
