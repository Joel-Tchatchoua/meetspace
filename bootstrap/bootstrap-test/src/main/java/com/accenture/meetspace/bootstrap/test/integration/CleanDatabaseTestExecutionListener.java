package com.accenture.meetspace.bootstrap.test.integration;

import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;
import org.springframework.test.context.transaction.TransactionalTestExecutionListener;

import javax.sql.DataSource;

public class CleanDatabaseTestExecutionListener extends AbstractTestExecutionListener {

    @Override
    public int getOrder() {
        return new TransactionalTestExecutionListener().getOrder() - 1;
    }

    @Override
    public void beforeTestMethod(TestContext testContext) throws Exception {
        var dataSource = testContext.getApplicationContext().getBean(DataSource.class);
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            var tables = DatabaseTables.of(connection);
            statement.execute("set foreign_key_checks = 0");
            try {
                for (var table : tables) {
                    statement.execute("truncate table `" + table + "`");
                }
            } finally {
                statement.execute("set foreign_key_checks = 1");
            }
        }
    }
}
