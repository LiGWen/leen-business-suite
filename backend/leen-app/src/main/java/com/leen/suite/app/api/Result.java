package com.leen.suite.app.api;

import com.leen.suite.kernel.ErrorCode;
import org.slf4j.MDC;

/** 仅在 HTTP 出口使用。请求编号与响应头、操作记录共用 RequestTrace 生成的值。 */
public record Result<T>(String code, String message, T data, String requestId) {
    static <T> Result<T> success(T data) {
        return new Result<>("OK", "成功", data, MDC.get("requestId"));
    }

    static Result<Void> failure(ErrorCode error, String message) {
        return new Result<>(error.name(), message, null, MDC.get("requestId"));
    }
}
