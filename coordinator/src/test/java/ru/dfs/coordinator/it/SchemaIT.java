package ru.dfs.coordinator.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class SchemaIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migrationsCreateAllTables() {
        Integer count = jdbc.queryForObject("select count(*) from information_schema.tables "
                + "where table_schema = 'public' "
                + "and table_name in ('users', 'files', 'chunks', 'chunk_replicas', 'storage_nodes')",
                Integer.class);

        assertEquals(5, count.intValue());
    }

    @Test
    void initialMigrationIsRecorded() {
        Integer count = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version = '1' and success", Integer.class);

        assertEquals(1, count.intValue());
    }
}
