package com.leen.suite.kernel;

/** 可预期的业务拒绝，触发事务回滚。消息会返回给调用者，不得传入底层异常或敏感数据。 */
public final class BusinessException extends RuntimeException {

    private final ErrorCode code;

    BusinessException(ErrorCode code, String publicMessage) {
        super(publicMessage);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
