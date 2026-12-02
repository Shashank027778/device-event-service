package com.practical.deviceevents.web.admin;

import com.practical.deviceevents.domain.AuditLog;

import java.time.Instant;

public record AuditLogView(Long id, Instant receivedAt, String requestId, String method, String path,
                           String clientId, String remoteAddress, int statusCode, long durationMs,
                           String requestBody) {

    static AuditLogView from(AuditLog a) {
        return new AuditLogView(a.getId(), a.getReceivedAt(), a.getRequestId(), a.getMethod(), a.getPath(),
                a.getClientId(), a.getRemoteAddress(), a.getStatusCode(), a.getDurationMs(), a.getRequestBody());
    }
}
