package net.lbku.lol.dto.serialization;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class BooleanDeserializerTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    private record Holder(@JsonDeserialize(using = BooleanDeserializer.class) boolean value) {}

    @Nested
    @DisplayName("deserialize")
    class Deserialize {
        @ParameterizedTest(name = "\"{0}\" -> {1}")
        @CsvSource({
            "Yes, true",
            "yes, true",
            "YES, true",
            "No, false",
            "true, false",
            "1, false",
            "'', false",
            "' Yes ', false"
        })
        void deserialize_string_isTrueOnlyForYesIgnoringCase(String input, boolean expected) {
            Holder holder = mapper.readValue("{\"value\": \"%s\"}".formatted(input), Holder.class);

            assertThat(holder.value()).isEqualTo(expected);
        }
    }
}
