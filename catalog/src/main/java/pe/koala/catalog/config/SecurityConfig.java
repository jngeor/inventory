package pe.koala.catalog.config;

import org.springframework.boot.security.autoconfigure.actuate.web.reactive.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import pe.koala.catalog.adapter.in.web.security.KeycloakRolesConverter;
import pe.koala.catalog.adapter.in.web.security.SecurityProblemHandler;

/**
 * HTTP security of the service: a stateless OAuth2 resource server that validates the Keycloak JWT
 * by itself (ADR-0013, security.md 4).
 *
 * <ul>
 *   <li>Only health and metrics are open, and they live on the management port, which the gateway
 *       does not route (security.md 7). Everything else needs a valid token, or gets a {@code 401}.
 *   <li>Roles are checked per operation with {@code @PreAuthorize} on each controller method,
 *       following the {@code x-roles} of the contract (security.md 5.1).
 *   <li>No session, no CSRF, no login form: every request carries its own bearer token.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http, ServerCodecConfigurer codecs) {
        SecurityProblemHandler problems = new SecurityProblemHandler(codecs);
        return http.authorizeExchange(exchange ->
                        exchange.matchers(EndpointRequest.to("health", "prometheus"))
                                .permitAll()
                                .anyExchange()
                                .authenticated())
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt ->
                                        jwt.jwtAuthenticationConverter(
                                                jwtAuthenticationConverter()))
                                .authenticationEntryPoint(problems)
                                .accessDeniedHandler(problems))
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .build();
    }

    private static ReactiveJwtAuthenticationConverterAdapter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRolesConverter());
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }
}
