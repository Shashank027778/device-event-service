package com.practical.deviceevents.config;

import com.practical.deviceevents.DeviceEventServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityPropertiesTest {

    @Test
    void unresolvedPlaceholderTokenIsRejected() {
        assertThatThrownBy(() -> new SecurityProperties.Client("demo-client", "${DEMO_API_TOKEN}", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("is not set");
    }

    @Test
    void duplicateTokensAreRejected() {
        assertThatThrownBy(() -> new SecurityProperties(List.of(
                new SecurityProperties.Client("a", "same-token", false),
                new SecurityProperties.Client("b", "same-token", true))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate token");
    }

    /** The prod profile has no default tokens: without the env vars the application must not start. */
    @Test
    void prodProfileFailsToStartWithoutTokenEnvironmentVariables() {
        assertThat(System.getenv("DEMO_API_TOKEN")).as("test assumes env var is unset").isNull();

        assertThatThrownBy(() -> new SpringApplicationBuilder(DeviceEventServiceApplication.class)
                .profiles("prod")
                .properties("server.port=0", "spring.datasource.url=jdbc:h2:mem:prodcheck")
                .run().close())
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .hasRootCauseMessage("Token for client 'demo-client' is not set (unresolved placeholder ${DEMO_API_TOKEN})");
    }
}
