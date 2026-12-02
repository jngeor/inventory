package pe.koala.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.koala.catalog.testsupport.PostgresTestcontainer;

/**
 * The whole service against a real PostgreSQL: Flyway migrations, the catalog schema, R2DBC with
 * SCRAM authentication, and the health probes on the management port.
 */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "management.server.port=0")
@ActiveProfiles("test")
@Import(PostgresTestcontainer.class)
class CatalogApplicationIT {

    @Autowired private DatabaseClient database;

    @LocalManagementPort private int managementPort;

    @Test
    void flywayAppliesTheMigrationsInTheCatalogSchema() {
        List<String> versions =
                database.sql(
                                "SELECT version FROM catalog.flyway_schema_history"
                                        + " WHERE success AND version IS NOT NULL ORDER BY installed_rank")
                        .map(row -> row.get("version", String.class))
                        .all()
                        .collectList()
                        .block();

        assertThat(versions).containsExactly("1", "2", "3");
    }

    @Test
    void tablesLiveInTheCatalogSchemaOnly() {
        List<String> tables =
                database.sql(
                                "SELECT table_schema || '.' || table_name AS name"
                                        + " FROM information_schema.tables"
                                        + " WHERE table_name IN"
                                        + " ('units_of_measure', 'categories', 'products')")
                        .map(row -> row.get("name", String.class))
                        .all()
                        .collectList()
                        .block();

        assertThat(tables)
                .containsExactlyInAnyOrder(
                        "catalog.units_of_measure", "catalog.categories", "catalog.products");
    }

    @Test
    void r2dbcUsesTheCatalogSchemaByDefault() {
        String schema =
                database.sql("SELECT current_schema() AS schema")
                        .map(row -> row.get("schema", String.class))
                        .one()
                        .block();
        Long products =
                database.sql("SELECT count(*) AS total FROM products")
                        .map(row -> row.get("total", Long.class))
                        .one()
                        .block();

        assertThat(schema).isEqualTo("catalog");
        assertThat(products).isZero();
    }

    @Test
    void r2dbcAuthenticatesWithScram() {
        String systemUser =
                database.sql("SELECT system_user AS method")
                        .map(row -> row.get("method", String.class))
                        .one()
                        .block();

        assertThat(systemUser).startsWith("scram-sha-256:");
    }

    @Test
    void probesAreUpWithTheDatabase() {
        WebTestClient management =
                WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build();

        management
                .get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("UP");
        management.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
    }
}
