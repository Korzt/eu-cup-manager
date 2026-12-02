package com.eucup.repository;

import com.eucup.support.PostgresIntegrationTest;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Flyway migrations against PostgreSQL, each case in its own schema so it starts empty.
 * Whether the migrated schema matches the entities is checked by Hibernate's
 * {@code ddl-auto: validate} whenever a Spring context starts (RepositoryTest, TournamentFlowTest).
 */
class MigrationTest extends PostgresIntegrationTest {

    private static Flyway flyway(String schema, String target) {
        var config = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema)
                .locations("classpath:db/migration");
        if (target != null) config.target(target);
        return config.load();
    }

    @Test
    void allMigrationsApplyToAnEmptyDatabase() {
        Flyway flyway = flyway("migration_empty", null);
        flyway.migrate();

        // Versioned migrations only: Flyway also records creating the schema, without a version
        MigrationInfo[] applied = Arrays.stream(flyway.info().applied())
                .filter(m -> m.getVersion() != null)
                .toArray(MigrationInfo[]::new);
        // V1..Vn, every one applied, no gaps
        List<String> versions = Arrays.stream(applied).map(m -> m.getVersion().getVersion()).toList();
        List<String> expected = java.util.stream.IntStream.rangeClosed(1, versions.size()).mapToObj(String::valueOf).toList();
        assertEquals(expected, versions);
        assertTrue(versions.size() >= 4, "expected at least V1..V4, got " + versions);
        assertTrue(Arrays.stream(applied).allMatch(m -> m.getState() == MigrationState.SUCCESS));
        assertEquals(0, flyway.info().pending().length);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void v3BackfillsASeedForExistingTournaments() throws SQLException {
        flyway("migration_backfill", "2").migrate();
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO migration_backfill.tournaments (name) VALUES ('Old cup 1'), ('Old cup 2')");
        }

        flyway("migration_backfill", null).migrate();

        try (Connection c = connect(); Statement st = c.createStatement()) {
            ResultSet rs = st.executeQuery("SELECT seed FROM migration_backfill.tournaments");
            int rows = 0;
            while (rs.next()) {
                long seed = rs.getLong(1);
                assertFalse(rs.wasNull(), "seed not backfilled");
                // 53-bit, like SeedSource: survives JSON in a JavaScript client
                assertTrue(seed >= 0 && seed <= (1L << 53) - 1, "seed out of range: " + seed);
                rows++;
            }
            assertEquals(2, rows);

            ResultSet nullable = st.executeQuery("""
                    SELECT is_nullable FROM information_schema.columns
                    WHERE table_schema = 'migration_backfill' AND table_name = 'tournaments' AND column_name = 'seed'""");
            assertTrue(nullable.next());
            assertEquals("NO", nullable.getString(1));
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
