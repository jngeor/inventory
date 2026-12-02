package pe.koala.catalog.adapter.in.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import pe.koala.catalog.testsupport.LogCapture;

class KeycloakRolesConverterTest {

    private final KeycloakRolesConverter converter = new KeycloakRolesConverter();

    @Test
    void mapsASingleBusinessRole() {
        assertThat(authorities(jwtWithRoles(List.of("OPERATOR")))).containsExactly("ROLE_OPERATOR");
    }

    @Test
    void keepsNonBusinessRoles() {
        assertThat(authorities(jwtWithRoles(List.of("SERVICE", "offline_access"))))
                .containsExactlyInAnyOrder("ROLE_SERVICE", "ROLE_offline_access");
    }

    @Test
    void keepsOnlyTheHighestBusinessRoleAndLogsAWarning() {
        Jwt jwt = jwtWithRoles(List.of("CUSTOMER", "ADMIN", "OPERATOR", "offline_access"));

        try (LogCapture logs = LogCapture.of(KeycloakRolesConverter.class)) {
            assertThat(authorities(jwt))
                    .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_offline_access");
            assertThat(logs.securityEvents("MULTIPLE_BUSINESS_ROLES"))
                    .singleElement()
                    .satisfies(event -> assertThat(event).containsEntry("sub", "user-1"));
        }
    }

    @Test
    void doesNotLogWithASingleBusinessRole() {
        try (LogCapture logs = LogCapture.of(KeycloakRolesConverter.class)) {
            authorities(jwtWithRoles(List.of("CUSTOMER", "offline_access")));

            assertThat(logs.events()).isEmpty();
        }
    }

    @Test
    void grantsNothingWithoutRealmAccess() {
        Jwt jwt = jwtBuilder().claim("scope", "openid").build();

        assertThat(authorities(jwt)).isEmpty();
    }

    @Test
    void grantsNothingWhenRolesAreMissingOrMalformed() {
        assertThat(authorities(jwtBuilder().claim("realm_access", Map.of()).build())).isEmpty();
        assertThat(
                        authorities(
                                jwtBuilder()
                                        .claim("realm_access", Map.of("roles", "ADMIN"))
                                        .build()))
                .isEmpty();
    }

    @Test
    void ignoresBlankAndNonTextRoles() {
        Jwt jwt =
                jwtBuilder()
                        .claim("realm_access", Map.of("roles", List.of("", " ", 42, "ADMIN")))
                        .build();

        assertThat(authorities(jwt)).containsExactly("ROLE_ADMIN");
    }

    private Collection<String> authorities(Jwt jwt) {
        return converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();
    }

    private static Jwt jwtWithRoles(List<String> roles) {
        return jwtBuilder().claim("realm_access", Map.of("roles", roles)).build();
    }

    private static Jwt.Builder jwtBuilder() {
        return Jwt.withTokenValue("token").header("alg", "RS256").subject("user-1");
    }
}
