package com.practical.deviceevents.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Incoming device event. All fields are mandatory; text fields are limited to their column length (255).
 */
public record DeviceEventRequest(
        @JsonProperty("RecordType")
        @NotBlank(message = "RecordType is mandatory")
        @Size(max = 255, message = "RecordType must be at most 255 characters") String recordType,

        @JsonProperty("DeviceId")
        @NotBlank(message = "DeviceId is mandatory")
        @Size(max = 255, message = "DeviceId must be at most 255 characters") String deviceId,

        @JsonProperty("EventDateTime")
        @NotNull(message = "EventDateTime is mandatory") Instant eventDateTime,

        @JsonProperty("FieldA")
        @NotNull(message = "FieldA is mandatory") Integer fieldA,

        @JsonProperty("FieldB")
        @NotBlank(message = "FieldB is mandatory")
        @Size(max = 255, message = "FieldB must be at most 255 characters") String fieldB,

        @JsonProperty("FieldC")
        @NotNull(message = "FieldC is mandatory") BigDecimal fieldC) {
}
