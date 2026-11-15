package com.capsule.dto;

import com.capsule.domain.DonorType;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Standard user response (NIC is never exposed here for privacy)")
public class UserResponse {

    @Schema(description = "User unique ID")
    private UUID id;

    @Schema(description = "Email address")
    private String email;

    @Schema(description = "Full name")
    private String fullName;

    @Schema(description = "Phone number")
    private String phone;

    @Schema(description = "User role")
    private UserRole role;

    @Schema(description = "Donor type (if role is DONOR)")
    private DonorType donorType;

    @Schema(description = "District")
    private String district;

    @Schema(description = "Latitude")
    private BigDecimal latitude;

    @Schema(description = "Longitude")
    private BigDecimal longitude;

    @Schema(description = "Account verification status")
    private VerificationStatus verificationStatus;

    @Schema(description = "Rejection reason if verification was rejected")
    private String rejectionReason;

    @Schema(description = "Pharmacy name")
    private String pharmacyName;

    @Schema(description = "Public masked identifier for patients (format PT-XXXX)")
    private String publicAlias;

    @Schema(description = "Account creation timestamp")
    private Instant createdAt;

    @Schema(description = "Count of resubmissions following rejection")
    private int resubmissionCount;
}
