package com.digitalzoo.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CorsPropertiesTest {
    @Test void onlyExactOriginsAreAccepted() {
        assertThatCode(() -> new CorsProperties(List.of("http://localhost:5173", "https://zoo.example"))).doesNotThrowAnyException();
        for (String invalid : List.of("*", "https://*.example", "https://zoo.example/path", "null", "https://user@zoo.example")) {
            assertThatThrownBy(() -> new CorsProperties(List.of(invalid))).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
