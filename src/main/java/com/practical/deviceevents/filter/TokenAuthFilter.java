package com.practical.deviceevents.filter;

import com.practical.deviceevents.config.SecurityProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * Simple token based authorization.
 * <ul>
 *   <li>Every request needs "Authorization: Bearer &lt;token&gt;" matching a configured client, else 401.</li>
 *   <li>{@code /admin/**} and non-public {@code /actuator/**} additionally need a client with
 *       {@code admin: true}, else 403.</li>
 *   <li>Health/info probes are public (see {@link PublicPaths}).</li>
 * </ul>
 * The resolved client name is exposed as a request attribute for auditing.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class TokenAuthFilter extends OncePerRequestFilter {

    public static final String CLIENT_ATTRIBUTE = TokenAuthFilter.class.getName() + ".client";
    private static final String BEARER_PREFIX = "Bearer ";

    private final SecurityProperties properties;
    private final ErrorResponseWriter errorWriter;

    public TokenAuthFilter(SecurityProperties properties, ErrorResponseWriter errorWriter) {
        this.properties = properties;
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            unauthorized(request, response, "Missing bearer token");
            return;
        }

        Optional<SecurityProperties.Client> client = resolveClient(header.substring(BEARER_PREFIX.length()).trim());
        if (client.isEmpty()) {
            unauthorized(request, response, "Invalid token");
            return;
        }
        request.setAttribute(CLIENT_ATTRIBUTE, client.get().name());

        if (PublicPaths.isAdminOnly(request) && !client.get().admin()) {
            errorWriter.write(request, response, HttpStatus.FORBIDDEN, "Admin access required");
            return;
        }

        chain.doFilter(request, response);
    }

    private Optional<SecurityProperties.Client> resolveClient(String token) {
        byte[] presented = token.getBytes(StandardCharsets.UTF_8);
        for (SecurityProperties.Client client : properties.clients()) {
            // constant-time comparison to avoid leaking token contents via timing
            if (MessageDigest.isEqual(presented, client.token().getBytes(StandardCharsets.UTF_8))) {
                return Optional.of(client);
            }
        }
        return Optional.empty();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PublicPaths.isPublic(request);
    }

    private void unauthorized(HttpServletRequest request, HttpServletResponse response, String message)
            throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        errorWriter.write(request, response, HttpStatus.UNAUTHORIZED, message);
    }
}
