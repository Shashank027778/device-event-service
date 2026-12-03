package com.shashank.device.filter;

import com.shashank.device.common.RequestContext;
import com.shashank.device.domain.AuditLog;
import com.shashank.device.service.AuditService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.time.Instant;

/**
 * Outermost application filter: audits every request (including unauthorized, oversized and invalid ones).
 * The response is buffered so the audit row is committed before the client receives the response.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuditFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuditFilter.class);

    private final AuditService auditService;
    private final ErrorResponseWriter errorWriter;
    private final int maxPayloadBytes;

    public AuditFilter(AuditService auditService, ErrorResponseWriter errorWriter,
                       @Value("${app.max-payload-size:64KB}") DataSize maxPayloadSize) {
        this.auditService = auditService;
        this.errorWriter = errorWriter;
        this.maxPayloadBytes = Math.toIntExact(maxPayloadSize.toBytes());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Instant receivedAt = Instant.now();
        long start = System.nanoTime();

        CachedBodyHttpServletRequest cachedRequest;
        try {
            cachedRequest = new CachedBodyHttpServletRequest(request, maxPayloadBytes);
        } catch (PayloadTooLargeException e) {
            // Rejected before authentication, so no client is known and the (partial) body is not kept.
            audit(receivedAt, start, request, null, HttpStatus.PAYLOAD_TOO_LARGE.value(), null);
            errorWriter.write(request, response, HttpStatus.PAYLOAD_TOO_LARGE, e.getMessage());
            return;
        }

        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(response);
        boolean failed = true;
        try {
            chain.doFilter(cachedRequest, cachedResponse);
            failed = false;
        } finally {
            int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : cachedResponse.getStatus();
            audit(receivedAt, start, request,
                    (String) cachedRequest.getAttribute(TokenAuthFilter.CLIENT_ATTRIBUTE),
                    status, cachedRequest.getBodyAsString());
            cachedResponse.copyBodyToResponse();
        }
    }

    /** Health/info probes are high-volume and carry no business data, so they are not audited. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PublicPaths.isPublic(request);
    }

    private void audit(Instant receivedAt, long startNanos, HttpServletRequest request, String clientId,
                       int status, String body) {
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
        // access log line; requestId is attached to it via the MDC
        log.info("{} {} -> {} in {} ms (client={})",
                request.getMethod(), request.getRequestURI(), status, durationMs, clientId);
        try {
            auditService.record(new AuditLog(
                    receivedAt,
                    RequestContext.currentRequestId(),
                    request.getMethod(),
                    request.getRequestURI(),
                    clientId,
                    request.getRemoteAddr(),
                    status,
                    durationMs,
                    body));
        } catch (RuntimeException e) {
            // Auditing must never break the request itself.
            log.error("Failed to write audit record for {} {}", request.getMethod(), request.getRequestURI(), e);
        }
    }
}
