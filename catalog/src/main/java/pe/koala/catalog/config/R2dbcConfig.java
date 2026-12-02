package pe.koala.catalog.config;

import io.r2dbc.spi.Option;
import org.springframework.boot.r2dbc.autoconfigure.ConnectionFactoryOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Every R2DBC connection works in the {@code catalog} schema, so queries name tables without the
 * schema (data-model.md 1 and 2.1).
 *
 * <p>This is set here and not with {@code spring.r2dbc.properties.schema}: Spring Boot ignores that
 * property when the connection comes from elsewhere, such as a Testcontainers service connection,
 * and then the tests would not run what production runs.
 */
@Configuration(proxyBeanMethods = false)
public class R2dbcConfig {

    static final String SCHEMA = "catalog";

    /** The r2dbc-postgresql option that sets the {@code search_path} of each connection. */
    private static final Option<String> POSTGRES_SCHEMA = Option.valueOf("schema");

    @Bean
    ConnectionFactoryOptionsBuilderCustomizer catalogSchema() {
        return options -> options.option(POSTGRES_SCHEMA, SCHEMA);
    }
}
