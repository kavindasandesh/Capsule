package com.capsule.service;

import com.capsule.domain.*;
import com.capsule.dto.OcrResultResponse;
import com.capsule.repository.OcrResultRepository;
import com.capsule.repository.StoredFileRepository;
import com.capsule.storage.FileStorageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OcrVerificationServiceTest {

    @Mock private OcrClient ocrClient;
    @Mock private OcrResultRepository ocrResultRepository;
    @Mock private StoredFileRepository storedFileRepository;
    @Mock private FileStorageService fileStorageService;

    private ObjectMapper objectMapper;
    private OcrVerificationService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new OcrVerificationService(
                ocrClient, ocrResultRepository, storedFileRepository, fileStorageService, objectMapper);
        ReflectionTestUtils.setField(service, "ocrEnabled", true);
    }

    @Test
    @DisplayName("OcrClient parses PASS JSON response including per-field comparison and warnings")
    void shouldParsePassOcrJsonResponse() {
        RestClient unusedClient = mock(RestClient.class);
        OcrClient client = new OcrClient(unusedClient, objectMapper, "test-key");

        String json = """
                {
                  "check_type": "prescription",
                  "verdict": "PASS",
                  "ocr_available": true,
                  "confidence": 0.99,
                  "advisory_notice": "Automated OCR suggestion only.",
                  "fields": [
                    {
                      "field": "generic_name",
                      "entered_value": "Imatinib",
                      "found_value": "Imatinib",
                      "score": 1.0,
                      "match": true,
                      "status": "MATCH",
                      "note": "Exact match"
                    }
                  ],
                  "image_quality": { "warnings": ["Low glare detected"] },
                  "reasons": ["All required fields matched above threshold."],
                  "processing_time_ms": 1450
                }
                """;

        OcrResultResponse res = client.parseResponse(json);
        assertThat(res.getVerdict()).isEqualTo(OcrVerdict.PASS);
        assertThat(res.isOcrAvailable()).isTrue();
        assertThat(res.getConfidence()).isEqualTo(0.99);
        assertThat(res.getProcessingTimeMs()).isEqualTo(1450);
        assertThat(res.getFields()).hasSize(1);
        assertThat(res.getFields().get(0).getField()).isEqualTo("generic_name");
        assertThat(res.getFields().get(0).isMatch()).isTrue();
        assertThat(res.getWarnings()).containsExactly("Low glare detected");
    }

    @Test
    @DisplayName("OcrClient degrades gracefully to WARN when OCR service times out or is unreachable")
    void shouldFallbackGracefullyWhenOcrServiceUnreachable() {
        RestClient mockRestClient = mock(RestClient.class);
        when(mockRestClient.post()).thenThrow(new ResourceAccessException("Connection refused"));

        OcrClient client = new OcrClient(mockRestClient, objectMapper, "test-key");
        OcrResultResponse res = client.checkPrescription(new byte[]{1, 2, 3}, "rx.jpg", Map.of("generic_name", "Imatinib"));

        assertThat(res.getVerdict()).isEqualTo(OcrVerdict.WARN);
        assertThat(res.isOcrAvailable()).isFalse();
        assertThat(res.getReasons()).isNotEmpty();
    }

    @Test
    @DisplayName("PDF prescription skips OCR HTTP call and persists WARN manual-review result")
    void shouldPersistWarnResultForPdfPrescriptionWithoutCallingOcr() {
        UUID rxId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Prescription rx = Prescription.builder().id(rxId).issuedDate(LocalDate.now()).build();
        StoredFile pdf = StoredFile.builder()
                .id(fileId)
                .contentType("application/pdf")
                .sizeBytes(1024L)
                .originalName("rx.pdf")
                .build();

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(pdf));

        service.verifyPrescription(rx, List.of(fileId), "Imatinib", "400 mg", "Tablet", 30);

        verifyNoInteractions(ocrClient, fileStorageService);
        ArgumentCaptor<OcrResult> captor = ArgumentCaptor.forClass(OcrResult.class);
        verify(ocrResultRepository).save(captor.capture());

        OcrResult saved = captor.getValue();
        assertThat(saved.getSubjectType()).isEqualTo(OcrSubjectType.PRESCRIPTION);
        assertThat(saved.getSubjectId()).isEqualTo(rxId);
        assertThat(saved.getVerdict()).isEqualTo(OcrVerdict.WARN);
        assertThat(saved.isOcrAvailable()).isFalse();
        assertThat(saved.getReasonsJson()).contains("JPEG/PNG only");
    }

    @Test
    @DisplayName("Oversized image (>5 MB) skips OCR HTTP call and persists WARN result")
    void shouldSkipOversizedImageGracefully() {
        UUID rxId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Prescription rx = Prescription.builder().id(rxId).issuedDate(LocalDate.now()).build();
        StoredFile bigImg = StoredFile.builder()
                .id(fileId)
                .contentType("image/jpeg")
                .sizeBytes(6L * 1024L * 1024L)
                .originalName("huge.jpg")
                .build();

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(bigImg));

        service.verifyPrescription(rx, List.of(fileId), "Imatinib", "400 mg", "Tablet", 30);

        verifyNoInteractions(ocrClient, fileStorageService);
        ArgumentCaptor<OcrResult> captor = ArgumentCaptor.forClass(OcrResult.class);
        verify(ocrResultRepository).save(captor.capture());
        assertThat(captor.getValue().getVerdict()).isEqualTo(OcrVerdict.WARN);
        assertThat(captor.getValue().isOcrAvailable()).isFalse();
        assertThat(captor.getValue().getReasonsJson()).contains("5 MB");
    }

    @Test
    @DisplayName("Valid JPEG prescription decrypts in memory, calls OcrClient, and persists PASS result")
    void shouldVerifyValidJpegPrescriptionAndPersistResult() {
        UUID rxId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Prescription rx = Prescription.builder().id(rxId).issuedDate(LocalDate.now()).build();
        StoredFile img = StoredFile.builder()
                .id(fileId)
                .contentType("image/jpeg")
                .sizeBytes(2048L)
                .storageKey("enc-key-1")
                .encryptionIv(new byte[12])
                .originalName("rx.jpg")
                .build();

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(img));
        when(fileStorageService.load("enc-key-1", fileId, img.getEncryptionIv())).thenReturn(new byte[]{1, 2, 3});
        when(ocrClient.checkPrescription(any(), eq("rx.jpg"), any())).thenReturn(
                OcrResultResponse.builder()
                        .verdict(OcrVerdict.PASS)
                        .ocrAvailable(true)
                        .confidence(0.98)
                        .advisoryNotice(OcrClient.DEFAULT_ADVISORY_NOTICE)
                        .fields(List.of())
                        .reasons(List.of("All fields matched."))
                        .warnings(List.of())
                        .processingTimeMs(1200)
                        .build()
        );

        service.verifyPrescription(rx, List.of(fileId), "Imatinib", "400 mg", "Tablet", 30);

        ArgumentCaptor<OcrResult> captor = ArgumentCaptor.forClass(OcrResult.class);
        verify(ocrResultRepository).save(captor.capture());
        assertThat(captor.getValue().getVerdict()).isEqualTo(OcrVerdict.PASS);
        assertThat(captor.getValue().isOcrAvailable()).isTrue();
        assertThat(captor.getValue().getConfidence()).isEqualTo(0.98);
    }
}
