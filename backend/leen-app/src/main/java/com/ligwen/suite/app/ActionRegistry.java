package com.ligwen.suite.app;

import com.ligwen.suite.kernel.ActionModule;
import com.ligwen.suite.kernel.Command;
import com.ligwen.suite.kernel.Row;
import java.util.*;
import org.springframework.stereotype.Component;

/** 启动时一次性收集动作，拒绝两个模块抢占同名业务。运行时只查不可变映射。 */
@Component
final class ActionRegistry {

    private final Map<String, ActionModule.Handler> handlers;

    ActionRegistry(List<ActionModule> modules) {
        var routes = new HashMap<String, ActionModule.Handler>();
        for (var module : modules) {
            module.register((name, handler) -> {
                if (routes.putIfAbsent(name, handler) != null) throw new IllegalStateException(
                    "重复注册业务动作：" + name
                );
            });
        }
        handlers = Map.copyOf(routes);
    }

    Row dispatch(Command command, String actor) {
        var handler = handlers.get(command.action());
        if (handler == null) throw Command.invalid("未知操作");
        return handler.handle(command, actor);
    }

    Set<String> names() {
        return handlers.keySet();
    }
}
