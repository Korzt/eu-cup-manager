package com.eucup.support;

import org.junit.jupiter.api.Tag;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for tests that need a real database: one PostgreSQL 16 container (the version
 * Compose and the Helm chart run), started once and shared by every integration test in
 * the JVM. Flyway migrates it and Hibernate validates the schema, as in production.
 *
 * <p>Tagged {@code integration}: {@code ./gradlew unitTest} skips these (no Docker needed).
 */
@Tag("integration")
public abstract class PostgresIntegrationTest {

    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        // Singleton container: stopped by Testcontainers' reaper when the JVM exits
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
