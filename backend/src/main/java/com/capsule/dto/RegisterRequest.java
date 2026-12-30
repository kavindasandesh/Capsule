package com.capsule.dto;

import com.capsule.domain.DonorType;
import com.capsule.domain.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "User self-registration request payload")
public class RegisterRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Schema(description = "User email address", example = "patient@capsule.lk")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 10, message = "Password must be at least 10 characters long")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{10,}$", message = "Password must be at least 10 characters long and contain at least one letter and one number")
    @Schema(description = "Password (minimum 10 characters, at least one letter and one number)", example = "SecretPass123")
    private String password;

    @NotBlank(message = "Full name is required")
    @Schema(description = "User full name", example = "Kamal Perera")
    private String fullName;

    @Schema(description = "Contact phone number", example = "+94771234567")
    private String phone;

    @NotNull(message = "Role is required (PATIENT, DONOR, or DOCTOR)")
    @Schema(description = "User role to register as", example = "PATIENT")
    private UserRole role;

    @Schema(description = "Donor type (required for DONOR role)", example = "INDIVIDUAL")
    private DonorType donorType;

    @Pattern(regexp = "^([0-9]{9}[vVxX]|[0-9]{12})?$", message = "NIC must be in valid Sri Lankan format (old 9 digits followed by V/X, or new 12 digits)")
    @Schema(description = "National Identity Card (NIC) number", example = "199012345678")
    private String nicNumber;

    @Schema(description = "District in Sri Lanka", example = "Colombo")
    private String district;

    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
    @Schema(description = "Location latitude", example = "6.9271")
    private BigDecimal latitude;

    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
    @Schema(description = "Location longitude", example = "79.8612")
    private BigDecimal longitude;

    @Schema(description = "Pharmacy name (if donor_type is PHARMACY)", example = "Lanka Health Pharmacy")
    private String pharmacyName;

    @Schema(description = "Pharmacy registration number", example = "PH-2024-001")
    private String pharmacyRegistrationNo;

    @Schema(description = "Pharmacy NMRA license number", example = "NMRA/LIC/2026/89")
    private String pharmacyLicenseNo;

    @Schema(description = "Sri Lanka Medical Council registration number (if role is DOCTOR)", example = "SLMC-45123")
    private String doctorCouncilRegNo;
}
