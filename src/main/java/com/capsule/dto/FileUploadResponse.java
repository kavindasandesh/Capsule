package com.capsule.dto;

import com.capsule.domain.FilePurpose;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@Schema(description = "Response after a successful file upload")
public class FileUploadResponse {

    @Schema(description = "Unique file identifier")
    private UUID id;

    @Schema(description = "File purpose")
    private FilePurpose purpose;

    @Schema(description = "Sanitized original filename")
    private String originalName;

    @Schema(description = "Detected MIME type")
    private String contentType;

    @Schema(description = "File size in bytes")
    private long sizeBytes;

    @Schema(description = "Upload timestamp")
    private Instant createdAt;
}
