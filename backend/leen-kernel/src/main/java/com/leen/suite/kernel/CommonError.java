package com.leen.suite.kernel;

/** 只放跨模块通用错误，领域规则由各业务模块定义。 */
public enum CommonError implements ErrorCode {
    VALIDATION(400),
    INVALID_JSON(400),
    INVALID_COMMAND(400),
    UNAUTHENTICATED(401),
    FORBIDDEN(403),
    NOT_FOUND(404),
    METHOD_NOT_ALLOWED(405),
    DOCUMENT_CONFLICT(409),
    UNSUPPORTED_MEDIA_TYPE(415),
    INTERNAL_ERROR(500);

    private final int status;

    CommonError(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
