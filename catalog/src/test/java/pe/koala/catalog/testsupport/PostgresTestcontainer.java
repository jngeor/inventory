package pe.koala.catalog.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL container for every test class of the service (testing.md 2). It starts once, the
 * first time a test context needs it, and Testcontainers removes it when the JVM ends.
 *
 * <p>{@link ServiceConnection} hands its address and credentials to R2DBC and Flyway, so tests do
 * not need the {@code CATALOG_DB_*} variables.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    /** Same major version as the local and real environments. */
    public static final String IMAGE = "postgres:18-alpine";

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(IMAGE);

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }
}
