package pe.koala.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.koala.catalog.adapter.in.web.security.SecurityProblemHandler;
import pe.koala.catalog.testsupport.LogCapture;
import reactor.core.publisher.Mono;

/**
 * The real filter chain, roles converter and problem handler, in front of a probe controller. The
 * decoder is mocked, so every token goes through {@code KeycloakRolesConverter}.
 */
@WebFluxTest(controllers = SecurityConfigTest.ProbeController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, SecurityConfigTest.ProbeController.class})
class SecurityConfigTest {

    private static final String ADMIN_ONLY = "/probe/admin";

    @Autowired private WebTestClient client;

    @MockitoBean private ReactiveJwtDecoder decoder;

    private LogCapture logs;

    @BeforeEach
    void captureLogs() {
        logs = LogCapture.of(SecurityProblemHandler.class);
    }

    @AfterEach
    void releaseLogs() {
        logs.close();
    }

    @Test
    void answers401AsProblemWithoutToken() {
        client.get()
                .uri(ADMIN_ONLY)
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo(401)
                .jsonPath("$.title")
                .isEqualTo("No autenticado")
                .jsonPath("$.code")
                .isEqualTo("UNAUTHORIZED")
                .jsonPath("$.traceId")
                .isEqualTo("")
                .jsonPath("$.instance")
                .isEqualTo(ADMIN_ONLY)
                .jsonPath("$.properties")
                .doesNotExist();

        assertThat(logs.securityEvents("AUTHENTICATION_FAILED"))
                .singleElement()
                .satisfies(event ->
                        assertThat(event)
                                .containsEntry("method", "GET")
                                .containsEntry("path", ADMIN_ONLY));
    }

    @Test
    void answers401WithoutTellingWhyTheTokenIsInvalid() {
        given(decoder.decode(anyString()))
                .willReturn(Mono.error(new BadJwtException("Jwt expired at 2026-12-01T00:00:00Z")));

        client.get()
                .uri(ADMIN_ONLY)
                .headers(headers -> headers.setBearerAuth("secret-token-value"))
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectHeader()
                .valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"")
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("UNAUTHORIZED").doesNotContain("expired"));

        assertThat(logs.securityEvents("AUTHENTICATION_FAILED"))
                .singleElement()
                .satisfies(event -> assertThat(event.get("reason").toString()).contains("expired"));
        assertThat(logs.allText()).doesNotContain("secret-token-value");
    }

    @Test
    void answers403AsProblemWithoutTheRole() {
        given(decoder.decode(anyString())).willReturn(Mono.just(jwt("user-7", "CUSTOMER")));

        client.get()
                .uri(ADMIN_ONLY)
                .headers(headers -> headers.setBearerAuth("token"))
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectHeader()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo(403)
                .jsonPath("$.title")
                .isEqualTo("Acceso denegado")
                .jsonPath("$.code")
                .isEqualTo("FORBIDDEN")
                .jsonPath("$.traceId")
                .isEqualTo("");

        assertThat(logs.securityEvents("ACCESS_DENIED"))
                .singleElement()
                .satisfies(event ->
                        assertThat(event)
                                .containsEntry("sub", "user-7")
                                .containsEntry("roles", List.of("ROLE_CUSTOMER"))
                                .containsEntry("requiredRoles", "hasRole('ADMIN')")
                                .containsEntry("path", ADMIN_ONLY));
    }

    @Test
    void letsThroughWithTheRole() {
        given(decoder.decode(anyString())).willReturn(Mono.just(jwt("user-1", "ADMIN")));

        client.get()
                .uri(ADMIN_ONLY)
                .headers(headers -> headers.setBearerAuth("token"))
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody(String.class)
                .isEqualTo("user-1");

        assertThat(logs.events()).isEmpty();
    }

    private static Jwt jwt(String subject, String... roles) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
    }

    @RestController
    static class ProbeController {

        @GetMapping(ADMIN_ONLY)
        @PreAuthorize("hasRole('ADMIN')")
        Mono<String> adminOnly(Principal principal) {
            return Mono.just(principal.getName());
        }
    }
}
