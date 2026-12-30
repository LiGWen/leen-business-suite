package com.leen.suite.kernel;

/** 由各模块的枚举实现。常量名即对外契约，不按中文文案或枚举序号判断错误。 */
public interface ErrorCode {
    String name();

    default int status() {
        return 400;
    }

    default BusinessException reject(String publicMessage) {
        return new BusinessException(this, publicMessage);
    }
}
