package pe.koala.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UtcLogTimestampTest {

    @Test
    void writesUtcWithMilliseconds() {
        Instant instant = Instant.parse("2026-12-01T09:54:36.6798542-05:00");

        assertThat(UtcLogTimestamp.format(instant)).isEqualTo("2026-12-01T14:54:36.679Z");
    }

    @Test
    void keepsTheMillisecondsWhenTheyAreZero() {
        assertThat(UtcLogTimestamp.format(Instant.parse("2026-12-01T14:00:00Z")))
                .isEqualTo("2026-12-01T14:00:00.000Z");
    }
}
