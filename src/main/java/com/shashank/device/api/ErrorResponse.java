package com.shashank.device.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.shashank.device.common.RequestContext;

import java.time.Instant;
import java.util.List;

/**
 * Standard error body. {@code requestId} lets a caller quote an id that support can find in logs and the audit log.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(Instant timestamp, int status, String error, String message, String path,
                            String requestId, List<String> details) {

    public static ErrorResponse of(int status, String error, String message, String path, List<String> details) {
        return new ErrorResponse(Instant.now(), status, error, message, path,
                RequestContext.currentRequestId(), details);
    }
}
