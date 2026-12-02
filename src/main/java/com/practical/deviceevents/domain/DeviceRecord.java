package com.practical.deviceevents.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "device_record", indexes = @Index(name = "idx_device_record_device_id", columnList = "deviceId"))
public class DeviceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String recordType;

    @Column(nullable = false)
    private String deviceId;

    @Column(nullable = false)
    private Instant eventDateTime;

    @Column(nullable = false)
    private Integer fieldA;

    @Column(nullable = false)
    private String fieldB;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal fieldC;

    @Lob
    @Column(nullable = false)
    private String rawPayload;

    @Column(nullable = false)
    private String requestPath;

    @Column(nullable = false)
    private Instant receivedAt;

    protected DeviceRecord() {
    }

    public DeviceRecord(String recordType, String deviceId, Instant eventDateTime, Integer fieldA, String fieldB,
                        BigDecimal fieldC, String rawPayload, String requestPath, Instant receivedAt) {
        this.recordType = recordType;
        this.deviceId = deviceId;
        this.eventDateTime = eventDateTime;
        this.fieldA = fieldA;
        this.fieldB = fieldB;
        this.fieldC = fieldC;
        this.rawPayload = rawPayload;
        this.requestPath = requestPath;
        this.receivedAt = receivedAt;
    }

    public Long getId() { return id; }
    public String getRecordType() { return recordType; }
    public String getDeviceId() { return deviceId; }
    public Instant getEventDateTime() { return eventDateTime; }
    public Integer getFieldA() { return fieldA; }
    public String getFieldB() { return fieldB; }
    public BigDecimal getFieldC() { return fieldC; }
    public String getRawPayload() { return rawPayload; }
    public String getRequestPath() { return requestPath; }
    public Instant getReceivedAt() { return receivedAt; }
}
