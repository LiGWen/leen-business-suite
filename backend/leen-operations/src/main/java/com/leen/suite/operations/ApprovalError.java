package com.leen.suite.operations;

import com.leen.suite.kernel.ErrorCode;

enum ApprovalError implements ErrorCode {
    OA_APPROVAL_DENIED,
    OA_INVALID_APPROVAL;

    @Override
    public int status() {
        return this == OA_APPROVAL_DENIED ? 403 : 400;
    }
}
