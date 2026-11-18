package com.capsule.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to report an issue encountered during medicine handover")
public class ReportIssueRequest {

    @JsonAlias({"issueNote", "note", "message"})
    private String reason;

    private String issueNote;

    public String getReason() {
        if (reason != null && !reason.trim().isBlank()) {
            return reason.trim();
        }
        if (issueNote != null && !issueNote.trim().isBlank()) {
            return issueNote.trim();
        }
        return null;
    }

    public String getIssueNote() {
        return getReason();
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    @AssertTrue(message = "Reason cannot be blank")
    public boolean isValid() {
        return getReason() != null && !getReason().isBlank();
    }
}
