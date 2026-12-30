package com.capsule.controller;

import com.capsule.dto.UpdateProfileRequest;
import com.capsule.dto.UserResponse;
import com.capsule.security.UserPrincipal;
import com.capsule.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User profile and account operations")
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get current user profile", description = "Returns the profile of the currently authenticated user")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthenticated")
    })
    public ResponseEntity<UserResponse> getCurrentUser(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.getUserProfile(principal.getId()));
    }

    @PutMapping("/me/profile")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Update user profile", description = "Updates phone, district, and coordinates for the currently authenticated user")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile updated successfully"),
            @ApiResponse(responseCode = "400", description = "Validation error for input data"),
            @ApiResponse(responseCode = "401", description = "Unauthenticated")
    })
    public ResponseEntity<UserResponse> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(principal.getId(), request));
    }

    @PostMapping("/me/resubmit")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Resubmit for verification", description = "Allows a rejected user to resubmit their profile for verification after uploading a new NIC document")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User verification resubmitted successfully and transitioned to PENDING"),
            @ApiResponse(responseCode = "400", description = "Not in REJECTED status, max resubmissions reached, or no new NIC file uploaded"),
            @ApiResponse(responseCode = "401", description = "Unauthenticated"),
            @ApiResponse(responseCode = "403", description = "Blocked user cannot resubmit")
    })
    public ResponseEntity<UserResponse> resubmitVerification(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.resubmitVerification(principal.getId()));
    }
}
