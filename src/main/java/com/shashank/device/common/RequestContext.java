package com.shashank.device.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;

/**
 * Per-request values shared by the filters, controllers and error handling.
 */
public final class RequestContext {

    /** Header carrying the correlation id, in both the request and the response. */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    /** Logging MDC key under which the correlation id is stored for the current request. */
    public static final String REQUEST_ID_MDC_KEY = "requestId";

    private RequestContext() {
    }

    /** Correlation id of the request being handled on this thread, or {@code null} outside a request. */
    public static String currentRequestId() {
        return MDC.get(REQUEST_ID_MDC_KEY);
    }

    /** Request path without the servlet context path, e.g. {@code /echo}. */
    public static String pathWithinApplication(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
