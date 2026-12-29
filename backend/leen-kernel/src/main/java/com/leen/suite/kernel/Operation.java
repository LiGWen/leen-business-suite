package com.leen.suite.kernel;

import java.lang.annotation.*;

/** 声明可审计的稳定操作名。只记录此标识，不序列化请求参数或返回值。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Operation {
    String value();
}
