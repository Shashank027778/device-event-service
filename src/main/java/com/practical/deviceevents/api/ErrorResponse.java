package com.practical.deviceevents.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.List;

/**
 * Standard error body. {@code requestId} lets a caller quote an id that support can find in logs and the audit log.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(Instant timestamp, int status, String error, String message, String path,
                            String requestId, List<String> details) {

    /** MDC key written by RequestIdFilter (kept as a literal to avoid api -> filter dependency). */
    private static final String REQUEST_ID_MDC_KEY = "requestId";

    public static ErrorResponse of(int status, String error, String message, String path, List<String> details) {
        return new ErrorResponse(Instant.now(), status, error, message, path, MDC.get(REQUEST_ID_MDC_KEY), details);
    }
}
