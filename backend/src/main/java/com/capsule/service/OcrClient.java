package com.capsule.service;

import com.capsule.domain.OcrVerdict;
import com.capsule.dto.OcrResultResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * HTTP client for the internal Python FastAPI CAPSULE OCR microservice.
 * All errors, timeouts, and unsupported media types degrade gracefully to an
 * advisory WARN result (ocrAvailable=false) so uploads are never blocked.
 */
@Slf4j
@Component
public class OcrClient {

    public static final String DEFAULT_ADVISORY_NOTICE =
            "Automated OCR suggestion only. Final decision must be made by a human administrator.";

    private final RestClient ocrRestClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;

    public OcrClient(
            @Qualifier("ocrRestClient") RestClient ocrRestClient,
            ObjectMapper objectMapper,
            @Value("${capsule.ocr.api-key:capsule-ocr-dev-key}") String apiKey) {
        this.ocrRestClient = ocrRestClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
    }

    public OcrResultResponse checkPrescription(byte[] imageBytes, String filename, Map<String, Object> details) {
        return invokeCheck("/ocr/prescription-check", imageBytes, filename, details);
    }

    public OcrResultResponse checkLabel(byte[] imageBytes, String filename, Map<String, Object> details) {
        return invokeCheck("/ocr/label-check", imageBytes, filename, details);
    }

    private OcrResultResponse invokeCheck(
            String path, byte[] imageBytes, String filename, Map<String, Object> details) {
        try {
            String detailsJson = objectMapper.writeValueAsString(details);
            String safeFilename = (filename == null || filename.isBlank()) ? "upload.jpg" : filename;

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("image", new NamedByteArrayResource(imageBytes, safeFilename));
            body.add("details", detailsJson);

            String raw = ocrRestClient.post()
                    .uri(path)
                    .header("X-API-Key", apiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                return unavailable("OCR service returned an empty response; route to manual review.");
            }
            return parseResponse(raw);
        } catch (HttpClientErrorException e) {
            int code = e.getStatusCode().value();
            if (code == 413) {
                log.warn("OCR skipped on {}: image exceeded OCR size limit (413)", path);
                return unavailable("Image exceeds OCR 5 MB limit; route submission to manual review.");
            }
            if (code == 415) {
                log.warn("OCR skipped on {}: unsupported media format (415)", path);
                return unavailable("File format is not supported by OCR (JPEG/PNG only); route submission to manual review.");
            }
            log.warn("OCR client error on {}: status={}", path, code);
            return unavailable("OCR not available; route submission to manual review.");
        } catch (Exception e) {
            log.warn("OCR request failed on {}: errorType={}", path, e.getClass().getSimpleName());
            return unavailable("OCR not available; route submission to manual review.");
        }
    }

    OcrResultResponse parseResponse(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            String verdictStr = root.path("verdict").asText("WARN").toUpperCase();
            OcrVerdict verdict;
            try {
                verdict = OcrVerdict.valueOf(verdictStr);
            } catch (IllegalArgumentException e) {
                verdict = OcrVerdict.WARN;
            }

            boolean ocrAvailable = root.path("ocr_available").asBoolean(false);
            double confidence = root.path("confidence").asDouble(0.0);
            String advisoryNotice = root.path("advisory_notice").asText(DEFAULT_ADVISORY_NOTICE);
            int processingTimeMs = root.path("processing_time_ms").asInt(0);

            List<OcrResultResponse.OcrFieldResultDto> fields = new ArrayList<>();
            JsonNode fieldsNode = root.path("fields");
            if (fieldsNode.isArray()) {
                for (JsonNode f : fieldsNode) {
                    fields.add(OcrResultResponse.OcrFieldResultDto.builder()
                            .field(f.path("field").asText(""))
                            .enteredValue(f.path("entered_value").isNull() ? null : f.path("entered_value").asText(null))
                            .foundValue(f.path("found_value").isNull() ? null : f.path("found_value").asText(null))
                            .score(f.path("score").asDouble(0.0))
                            .match(f.path("match").asBoolean(false))
                            .status(f.path("status").asText("NOT_FOUND"))
                            .note(f.path("note").isNull() ? null : f.path("note").asText(null))
                            .build());
                }
            }

            List<String> reasons = new ArrayList<>();
            JsonNode reasonsNode = root.path("reasons");
            if (reasonsNode.isArray()) {
                for (JsonNode r : reasonsNode) {
                    String text = r.asText("").trim();
                    if (!text.isEmpty()) reasons.add(text);
                }
            }

            List<String> warnings = new ArrayList<>();
            JsonNode warningsNode = root.path("image_quality").path("warnings");
            if (warningsNode.isArray()) {
                for (JsonNode w : warningsNode) {
                    String text = w.asText("").trim();
                    if (!text.isEmpty()) warnings.add(text);
                }
            }

            return OcrResultResponse.builder()
                    .verdict(verdict)
                    .ocrAvailable(ocrAvailable)
                    .confidence(confidence)
                    .advisoryNotice(advisoryNotice)
                    .fields(fields)
                    .reasons(reasons)
                    .warnings(warnings)
                    .processingTimeMs(processingTimeMs)
                    .build();
        } catch (Exception e) {
            log.warn("Failed to parse OCR JSON response: errorType={}", e.getClass().getSimpleName());
            return unavailable("OCR response could not be parsed; route submission to manual review.");
        }
    }

    public static OcrResultResponse unavailable(String reason) {
        return OcrResultResponse.builder()
                .verdict(OcrVerdict.WARN)
                .ocrAvailable(false)
                .confidence(0.0)
                .advisoryNotice(DEFAULT_ADVISORY_NOTICE)
                .fields(List.of())
                .reasons(List.of(reason))
                .warnings(List.of())
                .processingTimeMs(0)
                .build();
    }

    private static final class NamedByteArrayResource extends ByteArrayResource {
        private final String filename;

        private NamedByteArrayResource(byte[] byteArray, String filename) {
            super(byteArray);
            this.filename = filename;
        }

        @Override
        public String getFilename() {
            return filename;
        }
    }
}
