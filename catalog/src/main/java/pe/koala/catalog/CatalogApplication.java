package pe.koala.catalog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Catalog service.
 *
 * <p>It lives in the root package so that component scanning covers {@code domain}, {@code
 * application}, {@code adapter} and {@code config} (ADR-0002). Beans are declared in {@code
 * config}, not here.
 */
@SpringBootApplication
public class CatalogApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogApplication.class, args);
    }
}
