package com.capsule.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation for administrative methods requiring automated audit logging in the same transaction.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditedAdminAction {

    /**
     * Action name, e.g. "USER_APPROVE", "USER_REJECT", "USER_BLOCK", "USER_UNBLOCK",
     * "PRESCRIPTION_APPROVE", "PRESCRIPTION_REJECT", "PRESCRIPTION_REQUEST_DOCTOR_CONFIRMATION",
     * "LISTING_APPROVE", "LISTING_REJECT", "LISTING_VERIFY_SPECIAL_RISK"
     */
    String action();

    /**
     * Target entity type / table name, e.g. "users", "prescriptions", "listings", "medicine_catalog"
     */
    String entityType();
}
