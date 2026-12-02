package com.practical.deviceevents.web.admin;

import com.practical.deviceevents.domain.DeviceRecord;

import java.math.BigDecimal;
import java.time.Instant;

/** Admin view of a stored record. The raw payload is intentionally not exposed. */
public record DeviceRecordView(Long id, String recordType, String deviceId, Instant eventDateTime, Integer fieldA,
                               String fieldB, BigDecimal fieldC, String requestPath, Instant receivedAt) {

    static DeviceRecordView from(DeviceRecord r) {
        return new DeviceRecordView(r.getId(), r.getRecordType(), r.getDeviceId(), r.getEventDateTime(),
                r.getFieldA(), r.getFieldB(), r.getFieldC(), r.getRequestPath(), r.getReceivedAt());
    }
}
