package com.leen.suite.manufacturing;

import com.leen.suite.kernel.ErrorCode;

enum ManufacturingError implements ErrorCode {
    MES_MATERIAL_RULE,
    MES_INSUFFICIENT_STOCK,
    MES_INVALID_BOM,
    MES_PLAN_REJECTED,
    MES_DUPLICATE_NAME,
}
