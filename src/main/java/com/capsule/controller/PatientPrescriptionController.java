package com.capsule.controller;

import com.capsule.domain.User;
import com.capsule.dto.CreatePrescriptionRequest;
import com.capsule.dto.PrescriptionResponse;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.UserRepository;
import com.capsule.security.UserPrincipal;
import com.capsule.service.PrescriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patient/prescriptions")
@RequiredArgsConstructor
@Tag(name = "Patient Prescriptions", description = "Prescription upload and management by patient")
public class PatientPrescriptionController {

    private final PrescriptionService prescriptionService;
    private final UserRepository userRepository;

    @PostMapping
    @PreAuthorize("hasRole('PATIENT')")
    @Operation(summary = "Submit a new prescription",
               description = "Patients (PENDING or APPROVED) submit their prescription details and attach uploaded files.")
    public ResponseEntity<PrescriptionResponse> createPrescription(
            @Valid @RequestBody CreatePrescriptionRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(prescriptionService.createPrescription(request, user));
    }

    @GetMapping
    @PreAuthorize("hasRole('PATIENT')")
    @Operation(summary = "List patient's prescriptions (paginated)")
    public ResponseEntity<Page<PrescriptionResponse>> getMyPrescriptions(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 10) Pageable pageable) {

        return ResponseEntity.ok(prescriptionService.getMyPrescriptions(principal.getId(), pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('PATIENT')")
    @Operation(summary = "Get a specific prescription by ID (own only, otherwise 404)")
    public ResponseEntity<PrescriptionResponse> getMyPrescriptionById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {

        return ResponseEntity.ok(prescriptionService.getMyPrescriptionById(id, principal.getId()));
    }
}
