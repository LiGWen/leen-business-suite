package com.ligwen.suite.kernel;

/** 每个业务域只声明自己处理的写动作，不依赖启动工程或其他域的内部实现。 */
@FunctionalInterface
public interface ActionModule {
    void register(Registration registration);

    @FunctionalInterface
    interface Registration {
        void bind(String name, Handler handler);
    }

    /** 经办人由已认证会话提供，处理器和审计共用外层事务。 */
    @FunctionalInterface
    interface Handler {
        Row handle(Command command, String actor);
    }
}
