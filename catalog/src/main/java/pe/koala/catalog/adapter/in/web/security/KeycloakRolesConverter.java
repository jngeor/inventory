package pe.koala.catalog.adapter.in.web.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns the Keycloak realm roles ({@code realm_access.roles}) into {@code ROLE_<role>} authorities,
 * because Keycloak does not use the standard claim (security.md 4.3, ADR-0013).
 *
 * <p>A user has a single business role. If a token carries more than one, the one with the highest
 * privilege wins ({@code ADMIN} &gt; {@code OPERATOR} &gt; {@code CUSTOMER}) and a {@code
 * MULTIPLE_BUSINESS_ROLES} warning is logged (security.md 2.2 and 8). Any other role, such as
 * {@code SERVICE} or one added later to the realm, is kept as it is.
 *
 * <p>Each service has its own copy of this class, since modules share no code (ADR-0018).
 */
public final class KeycloakRolesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private static final Logger log = LoggerFactory.getLogger(KeycloakRolesConverter.class);

    private static final String REALM_ACCESS_CLAIM = "realm_access";
    private static final String ROLES_KEY = "roles";
    private static final String AUTHORITY_PREFIX = "ROLE_";

    /** Business roles, from the highest privilege to the lowest. */
    private static final List<String> BUSINESS_ROLES = List.of("ADMIN", "OPERATOR", "CUSTOMER");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<String> roles = realmRoles(jwt);

        List<String> businessRoles = BUSINESS_ROLES.stream().filter(roles::contains).toList();
        if (businessRoles.size() > 1) {
            log.atWarn()
                    .setMessage("El token tiene más de un rol de negocio")
                    .addKeyValue("securityEvent", "MULTIPLE_BUSINESS_ROLES")
                    .addKeyValue("sub", jwt.getSubject())
                    .addKeyValue("realmRoles", roles)
                    .log();
        }

        Set<String> granted = new LinkedHashSet<>();
        businessRoles.stream().findFirst().ifPresent(granted::add);
        roles.stream().filter(role -> !BUSINESS_ROLES.contains(role)).forEach(granted::add);

        return granted.stream()
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority(AUTHORITY_PREFIX + role))
                .toList();
    }

    private static Set<String> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap(REALM_ACCESS_CLAIM);
        if (realmAccess == null || !(realmAccess.get(ROLES_KEY) instanceof Collection<?> roles)) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (Object role : roles) {
            if (role instanceof String name && !name.isBlank()) {
                result.add(name);
            }
        }
        return result;
    }
}
