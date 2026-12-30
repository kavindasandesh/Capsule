package com.capsule.dto;

import com.capsule.domain.OcrVerdict;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Advisory OCR verification result (no full extracted OCR text is stored)")
public class OcrResultResponse {

    private OcrVerdict verdict;
    private boolean ocrAvailable;
    private double confidence;
    private String advisoryNotice;
    private List<OcrFieldResultDto> fields;
    private List<String> reasons;
    private List<String> warnings;
    private int processingTimeMs;
    private Instant createdAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Per-field comparison between entered value and OCR-extracted text")
    public static class OcrFieldResultDto {
        private String field;
        private String enteredValue;
        private String foundValue;
        private double score;
        private boolean match;
        private String status;
        private String note;
    }
}
