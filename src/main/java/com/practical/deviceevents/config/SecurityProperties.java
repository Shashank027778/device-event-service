package com.practical.deviceevents.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Clients allowed to call the API, each identified by a static bearer token.
 * Only clients with {@code admin: true} may call the {@code /admin/**} endpoints.
 * <p>
 * Invalid configuration fails startup rather than silently weakening authentication.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(@NotEmpty List<@Valid Client> clients) {

    public SecurityProperties {
        if (clients != null) {
            Set<String> seen = new HashSet<>();
            for (Client client : clients) {
                if (client.token() != null && !seen.add(client.token())) {
                    throw new IllegalArgumentException("Duplicate token configured for client '" + client.name() + "'");
                }
            }
        }
    }

    public record Client(@NotBlank String name, @NotBlank String token, @DefaultValue("false") boolean admin) {

        public Client {
            // Spring leaves an unresolved ${ENV_VAR} as literal text; that must never become a usable token.
            if (token != null && token.contains("${")) {
                throw new IllegalArgumentException(
                        "Token for client '" + name + "' is not set (unresolved placeholder " + token + ")");
            }
        }
    }
}
