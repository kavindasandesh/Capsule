package com.capsule.service;

import com.capsule.repository.AuditLogRepository;
import com.capsule.domain.AuditLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Minimal AuditService that writes to audit_logs in the caller's transaction.
 * Phase 4 will add an AOP aspect for automatic auditing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    /**
     * Record an audit event in the same transaction as the caller.
     *
     * @param adminId    The user performing the action (must be ADMIN for most operations).
     * @param action     Verb (e.g. "FILE_DOWNLOAD", "CATALOG_CREATE").
     * @param entityType Table name or domain type (e.g. "stored_files", "medicine_catalog").
     * @param entityId   UUID of the affected entity.
     * @param detailsJson Raw JSON string of relevant context.
     */
    public void record(UUID adminId, String action, String entityType, UUID entityId, String detailsJson) {
        AuditLog log = AuditLog.builder()
                .adminId(adminId)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(detailsJson)
                .build();
        auditLogRepository.saveAndFlush(log);
    }
}
