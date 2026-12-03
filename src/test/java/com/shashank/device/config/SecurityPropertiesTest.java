package com.shashank.device.config;

import com.shashank.device.DeviceEventServiceApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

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

    /** Only dev has default tokens: every other environment must refuse to start without them. */
    @ParameterizedTest(name = "{0} profile fails to start without token environment variables")
    @ValueSource(strings = {"qa", "uat", "prod"})
    void nonDevProfilesFailToStartWithoutTokens(String profile) {
        assertThat(System.getenv("DEMO_API_TOKEN")).as("test assumes env var is unset").isNull();

        assertThatThrownBy(() -> start(profile).close())
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .hasRootCauseMessage("Token for client 'demo-client' is not set (unresolved placeholder ${DEMO_API_TOKEN})");
    }

    @Test
    void devIsTheDefaultProfileAndHasDemoTokens() {
        try (ConfigurableApplicationContext context = start(null)) {
            assertThat(context.getEnvironment().getActiveProfiles()).isEmpty();
            assertThat(context.getEnvironment().getDefaultProfiles()).containsExactly("dev");
            assertThat(context.getBean(SecurityProperties.class).clients())
                    .extracting(SecurityProperties.Client::name)
                    .containsExactly("demo-client", "admin-client");
        }
    }

    private static ConfigurableApplicationContext start(String profile) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(DeviceEventServiceApplication.class);
        if (profile != null) {
            builder.profiles(profile);
        }
        // command-line args beat the profile files: in-memory database, so the test never
        // creates ./data files or needs DB_URL, and only the token check is exercised
        return builder.run("--server.port=0", "--spring.datasource.url=jdbc:h2:mem:profilecheck",
                "--spring.datasource.username=sa", "--spring.datasource.password=");
    }
}
