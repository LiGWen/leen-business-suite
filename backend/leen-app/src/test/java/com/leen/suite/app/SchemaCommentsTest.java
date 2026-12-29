package com.leen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.*;
import java.util.TreeSet;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 读取数据库实际元数据，避免 SQL 文件中写了注释却没有在目标库生效。 */
class SchemaCommentsTest {

    @Test
    void upgradeV7AndCheckEveryTableAndColumn() throws SQLException {
        var source = new DriverManagerDataSource(
            "jdbc:h2:mem:comments;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            "sa",
            ""
        );
        try (var keepAlive = source.getConnection()) {
            Flyway.configure().dataSource(source).target("7").load().migrate();
            var flyway = Flyway.configure().dataSource(source).load();
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(4);
            assertThat(flyway.migrate().migrationsExecuted).isZero();
            check(source);
        }
    }

    static void check(DataSource source) throws SQLException {
        try (var connection = source.getConnection()) {
            var metadata = connection.getMetaData();
            var names = new TreeSet<String>();
            String schema = connection.getSchema();
            try (var tables = metadata.getTables(null, schema, "%", new String[] { "TABLE", "BASE TABLE" })) {
                while (tables.next()) {
                    String name = tables.getString("TABLE_NAME");
                    if (
                        !schema.equals(tables.getString("TABLE_SCHEM")) || name.equals("flyway_schema_history")
                    ) continue;
                    names.add(name);
                    assertThat(tables.getString("REMARKS")).as(name).isNotBlank();
                }
            }
            assertThat(names)
                .hasSizeGreaterThanOrEqualTo(17)
                .contains("operation_log", "document", "inventory_movement");
            try (var columns = metadata.getColumns(null, schema, "%", "%")) {
                int count = 0;
                while (columns.next()) {
                    String table = columns.getString("TABLE_NAME");
                    if (!schema.equals(columns.getString("TABLE_SCHEM")) || !names.contains(table)) continue;
                    count++;
                    assertThat(columns.getString("REMARKS"))
                        .as(table + "." + columns.getString("COLUMN_NAME"))
                        .isNotBlank();
                }
                assertThat(count).isGreaterThanOrEqualTo(82);
            }
        }
    }
}
