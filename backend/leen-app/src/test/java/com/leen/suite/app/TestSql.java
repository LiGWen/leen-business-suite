package com.leen.suite.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;

/** 只用于独立准备旧版本数据或核对物理表，不依赖被测 Mapper。 */
final class TestSql {

    private TestSql() {}

    static String sql(String key) {
        if (!key.matches("test/[a-z0-9-]+")) throw new IllegalArgumentException("非法测试资源键");
        try {
            return new ClassPathResource("sql/" + key + ".sql").getContentAsString(StandardCharsets.UTF_8).strip();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
