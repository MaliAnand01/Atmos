package com.itvedant.atmos;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = "TEST_DB_NAME=context")
class AtmosApplicationTests {

    @Autowired Flyway flyway;
    @Autowired JdbcTemplate jdbc;

    @Test
    void contextLoads() {
    }

    @Test
    void anExistingDatabaseIsUpgraded() {
        FluentConfiguration existing = Flyway.configure().configuration(flyway.getConfiguration())
                .schemas("EXISTING").table("HISTORY");
        existing.target("1").load().migrate();
        jdbc.execute("DROP TABLE EXISTING.HISTORY");

        var upgrade = existing.target("latest").load().migrate();
        assertEquals("1", upgrade.initialSchemaVersion);
        assertEquals(1, upgrade.migrationsExecuted);
    }
}
