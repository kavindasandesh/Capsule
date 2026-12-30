package com.capsule.security;

import com.capsule.service.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditAspect {

    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @AfterReturning(pointcut = "@annotation(auditedAdminAction)", returning = "result")
    public void logAdminAction(JoinPoint joinPoint, AuditedAdminAction auditedAdminAction, Object result) {
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            Method method = signature.getMethod();
            Object[] args = joinPoint.getArgs();
            Parameter[] parameters = method.getParameters();

            UUID entityId = null;
            UUID adminId = null;
            Map<String, Object> detailsMap = new HashMap<>();

            for (int i = 0; i < parameters.length; i++) {
                String paramName = parameters[i].getName();
                Object arg = args[i];

                if (arg instanceof UUID uuid) {
                    if ("adminId".equalsIgnoreCase(paramName) || (adminId == null && i == parameters.length - 1)) {
                        adminId = uuid;
                    } else if (entityId == null) {
                        entityId = uuid;
                    } else {
                        detailsMap.put(paramName, uuid.toString());
                    }
                } else if (arg instanceof String str) {
                    detailsMap.put(paramName, str);
                } else if (arg != null && !paramName.toLowerCase().contains("pageable")) {
                    detailsMap.put(paramName, arg.toString());
                }
            }

            // Fallback for adminId from Spring Security context if not extracted from args
            if (adminId == null) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
                    adminId = principal.getId();
                }
            }

            if (adminId != null && entityId != null) {
                detailsMap.put("action", auditedAdminAction.action());
                detailsMap.put("entityType", auditedAdminAction.entityType());
                detailsMap.put("entityId", entityId.toString());

                String detailsJson = objectMapper.writeValueAsString(detailsMap);
                auditService.record(adminId, auditedAdminAction.action(), auditedAdminAction.entityType(), entityId, detailsJson);
                log.info("AOP Audited admin action: {} on {}/{} by admin {}",
                        auditedAdminAction.action(), auditedAdminAction.entityType(), entityId, adminId);
            } else {
                log.warn("AOP Audit skipped: adminId or entityId could not be resolved for {}", method.getName());
            }
        } catch (Exception ex) {
            log.error("Failed to automatically record audit log in AOP aspect: {}", ex.getMessage(), ex);
            // Re-throw so transaction rolls back if audit fails, per audit requirements
            throw new RuntimeException("Audit recording failed: " + ex.getMessage(), ex);
        }
    }
}
