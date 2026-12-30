package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.AuditLog;
import com.bfhotel.hotel.repository.AuditLogRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-logs")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class AuditLogController {
    private final AuditLogRepository auditLogRepo;

    public AuditLogController(AuditLogRepository auditLogRepo) {
        this.auditLogRepo = auditLogRepo;
    }

    @GetMapping
    public List<AuditLog> list() {
        return auditLogRepo.findTop100ByOrderByCreatedAtDesc();
    }
}
