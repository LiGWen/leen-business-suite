package com.leen.suite.kernel;

/** 适用于工作流入口的可配置业务约束。校验失败抛出业务异常，不改写请求。 */
public interface CommandGuard {
    void check(Command command);
}
