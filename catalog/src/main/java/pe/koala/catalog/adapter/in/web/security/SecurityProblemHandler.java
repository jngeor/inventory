package pe.koala.catalog.adapter.in.web.security;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.authorization.ExpressionAuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.reactive.result.view.ViewResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Writes the {@code 401} and {@code 403} answers of the security filter chain as {@code
 * application/problem+json}, with the {@code code} and {@code traceId} of the contract (api/README,
 * Errors), and logs each rejection with its {@code securityEvent} (security.md 8).
 *
 * <p>The answer never explains why a token was rejected: that goes to the log only. The token
 * itself is never logged.
 *
 * <p>For a {@code 403} from {@code @PreAuthorize} to reach this handler, the web error handler must
 * not catch {@link AccessDeniedException}.
 */
public final class SecurityProblemHandler
        implements ServerAuthenticationEntryPoint, ServerAccessDeniedHandler {

    private static final Logger log = LoggerFactory.getLogger(SecurityProblemHandler.class);

    /** Only roles are logged, not other authorities such as the {@code FACTOR_*} ones. */
    private static final String ROLE_PREFIX = "ROLE_";

    private final ServerResponse.Context responseContext;

    public SecurityProblemHandler(ServerCodecConfigurer codecs) {
        List<HttpMessageWriter<?>> writers = codecs.getWriters();
        this.responseContext =
                new ServerResponse.Context() {
                    @Override
                    public List<HttpMessageWriter<?>> messageWriters() {
                        return writers;
                    }

                    @Override
                    public List<ViewResolver> viewResolvers() {
                        return List.of();
                    }
                };
    }

    /** {@code 401}: no token, or an expired or otherwise invalid one. */
    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        rejection(exchange, "AUTHENTICATION_FAILED")
                .setMessage("Petición rechazada: no autenticada")
                .addKeyValue("reason", ex.getMessage())
                .log();

        String challenge =
                ex instanceof InvalidBearerTokenException
                        ? "Bearer error=\"invalid_token\""
                        : "Bearer";
        return write(
                exchange,
                HttpStatus.UNAUTHORIZED,
                "No autenticado",
                "UNAUTHORIZED",
                headers -> headers.set(HttpHeaders.WWW_AUTHENTICATE, challenge));
    }

    /** {@code 403}: the token is valid but lacks the roles of the operation. */
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException ex) {
        return exchange.getPrincipal()
                .map(SecurityProblemHandler::describe)
                .defaultIfEmpty(new Caller("", List.of()))
                .flatMap(caller -> {
                    rejection(exchange, "ACCESS_DENIED")
                            .setMessage("Petición rechazada: sin el rol necesario")
                            .addKeyValue("sub", caller.sub())
                            .addKeyValue("roles", caller.roles())
                            .addKeyValue("requiredRoles", requiredRoles(ex))
                            .log();
                    return write(
                            exchange,
                            HttpStatus.FORBIDDEN,
                            "Acceso denegado",
                            "FORBIDDEN",
                            headers -> {});
                });
    }

    private static LoggingEventBuilder rejection(ServerWebExchange exchange, String event) {
        return log.atWarn()
                .addKeyValue("securityEvent", event)
                .addKeyValue("method", exchange.getRequest().getMethod().name())
                .addKeyValue("path", exchange.getRequest().getPath().value());
    }

    private Mono<Void> write(
            ServerWebExchange exchange,
            HttpStatus status,
            String title,
            String code,
            Consumer<HttpHeaders> headers) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setInstance(URI.create(exchange.getRequest().getPath().value()));
        problem.setProperty("code", code);
        problem.setProperty("traceId", currentTraceId());

        return ServerResponse.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .headers(headers)
                .bodyValue(problem)
                .flatMap(response -> response.writeTo(exchange, responseContext));
    }

    /** The id of the current trace, or empty outside a trace (no OpenTelemetry agent). */
    private static String currentTraceId() {
        SpanContext span = Span.current().getSpanContext();
        return span.isValid() ? span.getTraceId() : "";
    }

    /** The {@code @PreAuthorize} expression that denied the call, when there is one. */
    private static String requiredRoles(AccessDeniedException ex) {
        if (ex instanceof AuthorizationDeniedException denied
                && denied.getAuthorizationResult()
                        instanceof ExpressionAuthorizationDecision decision) {
            return decision.getExpression().getExpressionString();
        }
        return "";
    }

    private static Caller describe(Principal principal) {
        if (principal instanceof Authentication authentication) {
            List<String> roles =
                    authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .filter(authority -> authority.startsWith(ROLE_PREFIX))
                            .toList();
            return new Caller(authentication.getName(), roles);
        }
        return new Caller(principal.getName(), List.of());
    }

    private record Caller(String sub, List<String> roles) {}
}
