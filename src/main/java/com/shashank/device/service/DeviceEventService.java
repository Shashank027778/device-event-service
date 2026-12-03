package com.shashank.device.service;

import com.shashank.device.api.DeviceEventRequest;
import com.shashank.device.domain.DeviceRecord;
import com.shashank.device.domain.DeviceRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class DeviceEventService {

    private final DeviceRecordRepository repository;

    public DeviceEventService(DeviceRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public DeviceRecord store(DeviceEventRequest event, String rawPayload, String path) {
        return repository.save(new DeviceRecord(
                event.recordType(),
                event.deviceId(),
                event.eventDateTime(),
                event.fieldA(),
                event.fieldB(),
                event.fieldC(),
                rawPayload,
                path,
                Instant.now()));
    }
}
