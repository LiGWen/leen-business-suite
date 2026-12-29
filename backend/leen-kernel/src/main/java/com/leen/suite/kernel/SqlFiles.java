package com.leen.suite.kernel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.core.io.ClassPathResource;

/** 只加载随模块打包的静态 SQL。资源键必须是源码中的常量，不接收请求内容。参数由 JDBC 绑定。 */
public final class SqlFiles {

    private static final ConcurrentMap<String, String> STATEMENTS = new ConcurrentHashMap<>();

    private SqlFiles() {}

    public static String sql(String key) {
        return STATEMENTS.computeIfAbsent(key, SqlFiles::load);
    }

    private static String load(String key) {
        if (!key.matches("[a-z-]+/[a-z0-9-]+")) throw new IllegalArgumentException("非法 SQL 资源键");
        var resource = new ClassPathResource("sql/" + key + ".sql");
        try {
            String statement = resource.getContentAsString(StandardCharsets.UTF_8).strip();
            if (statement.isEmpty()) throw new IllegalStateException("SQL 文件为空：" + key);
            return statement;
        } catch (IOException e) {
            throw new IllegalStateException("无法加载 SQL 资源：" + key, e);
        }
    }
}
