package pe.koala.catalog.config;

import ch.qos.logback.classic.spi.ILoggingEvent;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * Writes the {@code timestamp} of each structured log line in UTC with milliseconds, such as {@code
 * 2026-12-01T14:54:36.679Z} (observability.md 6.1). The logstash format writes it in the JVM time
 * zone with more digits, and no property changes that, so {@code application.yml} excludes the
 * original {@code @timestamp} and this customizer adds the field instead.
 */
public class UtcLogTimestamp implements StructuredLoggingJsonMembersCustomizer<ILoggingEvent> {

    private static final DateTimeFormatter UTC_MILLIS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    @Override
    public void customize(JsonWriter.Members<ILoggingEvent> members) {
        members.add("timestamp", event -> format(event.getInstant()));
    }

    static String format(Instant instant) {
        return UTC_MILLIS.format(instant);
    }
}
