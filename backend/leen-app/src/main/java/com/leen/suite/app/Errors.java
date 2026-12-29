package com.leen.suite.app;

import org.slf4j.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 保留旧客户端使用的 message，补上可定位请求的编号。拒绝回显原始字段值。 */
@RestControllerAdvice
class Errors {

    private static final Logger LOG = LoggerFactory.getLogger(Errors.class);

    record ErrorBody(String code, String message, String requestId) {}

    private ResponseEntity<ErrorBody> error(HttpStatusCode status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorBody(code, message, MDC.get("requestId")));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> known(ResponseStatusException ex) {
        return error(ex.getStatusCode(), "BUSINESS_" + ex.getStatusCode().value(), ex.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid(MethodArgumentNotValidException ex) {
        var field = ex.getBindingResult().getFieldError();
        String message =
            field == null || field.isBindingFailure() ? "请检查请求字段及其格式" : field.getDefaultMessage();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformed() {
        return error(HttpStatus.BAD_REQUEST, "INVALID_JSON", "请检查必填字段与数字格式，数量必须为整数");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<?> unexpected(RuntimeException ex) {
        LOG.error(
            "Unhandled failure type={} location={}",
            ex.getClass().getName(),
            java.util.Arrays.stream(ex.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith("com.leen."))
                .findFirst()
                .orElse(null)
        );
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务处理失败，请凭请求编号联系管理员");
    }
}
