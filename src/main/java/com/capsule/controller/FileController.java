package com.capsule.controller;

import com.capsule.domain.FilePurpose;
import com.capsule.dto.FileUploadResponse;
import com.capsule.exception.BadRequestException;
import com.capsule.repository.UserRepository;
import com.capsule.security.UserPrincipal;
import com.capsule.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.capsule.domain.User;
import com.capsule.exception.ResourceNotFoundException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
@Tag(name = "Files", description = "Encrypted file upload and download")
public class FileController {

    private final FileService fileService;
    private final UserRepository userRepository;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Upload a file",
               description = "Upload JPEG, PNG, or PDF. Max 10 MB. Purpose must match your role.")
    public ResponseEntity<FileUploadResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("purpose") FilePurpose purpose,
            @AuthenticationPrincipal UserPrincipal principal) {

        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        FileUploadResponse response = fileService.upload(file, purpose, user);
        return ResponseEntity.status(201).body(response);
    }

    @GetMapping("/mine")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List current user's files", description = "Retrieve list of files uploaded by the authenticated user, optionally filtered by purpose")
    public ResponseEntity<java.util.List<FileUploadResponse>> getMyFiles(
            @RequestParam(required = false) FilePurpose purpose,
            @AuthenticationPrincipal UserPrincipal principal) {
        java.util.List<FileUploadResponse> responses = fileService.getMyFiles(principal.getId(), purpose);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Download a file",
               description = "Owner and ADMIN only. All others receive 404.")
    public ResponseEntity<byte[]> download(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {

        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        FileService.FileDownloadData data = fileService.download(id, user);

        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + data.originalName() + "\"")
                .contentType(MediaType.parseMediaType(data.contentType()))
                .body(data.data());
    }
}
