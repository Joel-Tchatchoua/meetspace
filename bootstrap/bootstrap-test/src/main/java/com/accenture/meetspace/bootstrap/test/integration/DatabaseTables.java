package com.accenture.meetspace.bootstrap.test.integration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.TreeSet;

public final class DatabaseTables {

    private static final String APPLICATION_TABLES = """
            select table_name
            from information_schema.tables
            where table_schema = database()
              and table_type = 'BASE TABLE'
              and table_name <> 'flyway_schema_history'
            """;

    private DatabaseTables() {
    }

    public static Set<String> of(DataSource dataSource) throws SQLException {
        try (var connection = dataSource.getConnection()) {
            return of(connection);
        }
    }

    static Set<String> of(Connection connection) throws SQLException {
        var tables = new TreeSet<String>();
        try (var statement = connection.createStatement();
             var result = statement.executeQuery(APPLICATION_TABLES)) {
            while (result.next()) {
                tables.add(result.getString(1));
            }
        }
        return tables;
    }
}
