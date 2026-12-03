package com.shashank.device.service;

import com.shashank.device.domain.AuditLog;
import com.shashank.device.domain.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Own transaction so the audit row is kept even if the business work rolled back. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditLog entry) {
        repository.save(entry);
    }
}
