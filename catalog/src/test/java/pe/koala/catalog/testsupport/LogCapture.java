package pe.koala.catalog.testsupport;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;

/**
 * Captures the log events of one class, so tests check the key-value pairs of an event and not how
 * the encoder prints them (observability.md 6.1).
 */
public final class LogCapture implements AutoCloseable {

    private final Logger logger;
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private LogCapture(Class<?> source) {
        this.logger = (Logger) LoggerFactory.getLogger(source);
        appender.start();
        logger.addAppender(appender);
    }

    public static LogCapture of(Class<?> source) {
        return new LogCapture(source);
    }

    /** The key-value pairs of each captured event, in order. */
    public List<Map<String, Object>> events() {
        return appender.list.stream().map(LogCapture::keyValues).toList();
    }

    /** The captured events whose {@code securityEvent} is the given one. */
    public List<Map<String, Object>> securityEvents(String securityEvent) {
        return events().stream()
                .filter(event -> securityEvent.equals(event.get("securityEvent")))
                .toList();
    }

    /** Everything the events carry, as text, to check that something never appears. */
    public String allText() {
        return appender.list.stream()
                .map(event -> event.getFormattedMessage() + " " + keyValues(event))
                .collect(Collectors.joining("\n"));
    }

    @Override
    public void close() {
        logger.detachAppender(appender);
        appender.stop();
    }

    private static Map<String, Object> keyValues(ILoggingEvent event) {
        List<KeyValuePair> pairs = event.getKeyValuePairs();
        if (pairs == null) {
            return Map.of();
        }
        return pairs.stream()
                .collect(
                        Collectors.toMap(
                                pair -> pair.key,
                                pair -> Objects.requireNonNullElse(pair.value, ""),
                                (first, second) -> second));
    }
}
