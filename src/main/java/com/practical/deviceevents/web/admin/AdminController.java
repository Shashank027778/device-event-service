package com.practical.deviceevents.web.admin;

import com.practical.deviceevents.domain.AuditLogRepository;
import com.practical.deviceevents.domain.DeviceRecordRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only, paged views of stored records and the audit trail.
 * Restricted to admin clients by {@link com.practical.deviceevents.filter.TokenAuthFilter}.
 * Returns DTOs, never JPA entities, so the API contract is decoupled from the schema.
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    static final int MAX_PAGE_SIZE = 100;

    private final DeviceRecordRepository records;
    private final AuditLogRepository auditLogs;

    public AdminController(DeviceRecordRepository records, AuditLogRepository auditLogs) {
        this.records = records;
        this.auditLogs = auditLogs;
    }

    @GetMapping("/records")
    public PageResponse<DeviceRecordView> records(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(records.findAll(newestFirst(page, size)), DeviceRecordView::from);
    }

    @GetMapping("/audit")
    public PageResponse<AuditLogView> audit(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(auditLogs.findAll(newestFirst(page, size)), AuditLogView::from);
    }

    /** Out-of-range values are clamped rather than rejected: page >= 0, 1 <= size <= 100. */
    private static Pageable newestFirst(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "id"));
    }
}
