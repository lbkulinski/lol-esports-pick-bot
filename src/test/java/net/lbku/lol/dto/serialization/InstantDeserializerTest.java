package net.lbku.lol.dto.serialization;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.DateTimeException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstantDeserializerTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    private record Holder(@JsonDeserialize(using = InstantDeserializer.class) Instant value) {}

    private Holder read(String input) {
        return mapper.readValue("{\"value\": \"%s\"}".formatted(input), Holder.class);
    }

    @Nested
    @DisplayName("deserialize")
    class Deserialize {
        @ParameterizedTest(name = "\"{0}\" -> {1}")
        @CsvSource({
            "2026-03-04 05:06:07, 2026-03-04T05:06:07Z",
            "2026-12-31 23:59:59, 2026-12-31T23:59:59Z",
            "2028-02-29 00:00:00, 2028-02-29T00:00:00Z"
        })
        void deserialize_cargoTimestamp_isReadAsUtc(String input, Instant expected) {
            Holder holder = read(input);

            assertThat(holder.value()).isEqualTo(expected);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "2026-03-04", "2026-03-04T05:06:07Z", "2026-13-01 00:00:00"})
        void deserialize_otherFormat_fails(String input) {
            assertThatThrownBy(() -> read(input)).hasRootCauseInstanceOf(DateTimeException.class);
        }
    }
}
