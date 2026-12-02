package com.practical.deviceevents.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One row per HTTP request, regardless of outcome.
 */
@Entity
@Table(name = "audit_log")
public class AuditLog {

    public static final int MAX_BODY_LENGTH = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant receivedAt;

    /** Correlation id shared with the logs and the X-Request-Id response header. */
    @Column(length = 64)
    private String requestId;

    @Column(nullable = false, length = 10)
    private String method;

    @Column(nullable = false, length = 2048)
    private String path;

    /** Client resolved from the token; null when the request was not authorized. */
    private String clientId;

    private String remoteAddress;

    @Column(nullable = false)
    private int statusCode;

    @Column(nullable = false)
    private long durationMs;

    @Column(length = MAX_BODY_LENGTH)
    private String requestBody;

    protected AuditLog() {
    }

    public AuditLog(Instant receivedAt, String requestId, String method, String path, String clientId,
                    String remoteAddress, int statusCode, long durationMs, String requestBody) {
        this.receivedAt = receivedAt;
        this.requestId = requestId;
        this.method = method;
        this.path = path;
        this.clientId = clientId;
        this.remoteAddress = remoteAddress;
        this.statusCode = statusCode;
        this.durationMs = durationMs;
        this.requestBody = requestBody != null && requestBody.length() > MAX_BODY_LENGTH
                ? requestBody.substring(0, MAX_BODY_LENGTH)
                : requestBody;
    }

    public Long getId() { return id; }
    public Instant getReceivedAt() { return receivedAt; }
    public String getRequestId() { return requestId; }
    public String getMethod() { return method; }
    public String getPath() { return path; }
    public String getClientId() { return clientId; }
    public String getRemoteAddress() { return remoteAddress; }
    public int getStatusCode() { return statusCode; }
    public long getDurationMs() { return durationMs; }
    public String getRequestBody() { return requestBody; }
}
