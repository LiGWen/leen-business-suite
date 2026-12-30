package com.leen.suite.identity;

import com.leen.suite.kernel.ErrorCode;

enum IdentityError implements ErrorCode {
    IAM_LOGIN_FAILED(401),
    IAM_DEPARTMENT_CONFLICT(409),
    IAM_DEPARTMENT_EXISTS(400),
    IAM_DEPARTMENT_IN_USE(400),
    IAM_INVALID_ACCOUNT(400);

    private final int status;

    IdentityError(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
