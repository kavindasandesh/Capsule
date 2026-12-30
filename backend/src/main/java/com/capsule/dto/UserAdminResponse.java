package com.capsule.dto;

import com.capsule.domain.DonorType;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Detailed user view for administrative queues and verification")
public class UserAdminResponse {

    private UUID id;
    private String email;
    private String fullName;
    private String phone;
    private UserRole role;
    private DonorType donorType;
    private String nicNumber;
    private String district;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private VerificationStatus verificationStatus;
    private String rejectionReason;
    private UUID verifiedBy;
    private Instant verifiedAt;
    private boolean isBlocked;
    private String pharmacyName;
    private String pharmacyRegistrationNo;
    private String pharmacyLicenseNo;
    private String doctorCouncilRegNo;
    private String publicAlias;
    private Instant createdAt;
    private Instant updatedAt;
}
