package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.AuditLog;
import com.bfhotel.hotel.repository.AuditLogRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuditLogService {
    private final AuditLogRepository auditLogRepo;

    public AuditLogService(AuditLogRepository auditLogRepo) {
        this.auditLogRepo = auditLogRepo;
    }

    public void log(String action, String entityType, String entityId, String details) {
        Long actorId = currentUserId();
        auditLogRepo.save(new AuditLog(actorId, action, entityType, entityId, details));
    }

    public void logWithActor(Long actorId, String action, String entityType, String entityId, String details) {
        auditLogRepo.save(new AuditLog(actorId, action, entityType, entityId, details));
    }

    @SuppressWarnings("unchecked")
    public Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getCredentials() instanceof Map<?, ?> map)) {
            return null;
        }
        Object uid = ((Map<String, Object>) map).get("uid");
        if (uid instanceof Number n) {
            return n.longValue();
        }
        return null;
    }
}
