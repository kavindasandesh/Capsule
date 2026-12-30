package com.capsule.dto;

import com.capsule.domain.DosageForm;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create or update a medicine catalog entry")
public class MedicineCatalogRequest {

    @NotBlank(message = "code is required")
    private String code;

    @NotBlank(message = "generic_name is required")
    private String genericName;

    @NotBlank(message = "display_name is required")
    private String displayName;

    @NotBlank(message = "category is required")
    private String category;

    private String indicationGroup;
    private String drugClass;
    private String exampleBrand;
    private String formDescription;

    @NotBlank(message = "handling_class is required")
    @Pattern(regexp = "^[ABCD]$", message = "handling_class must be A, B, C, or D")
    private String handlingClass;

    @NotBlank(message = "nmra_status is required")
    @Pattern(regexp = "^(REGISTERED|NOT_REGISTERED|UNKNOWN)$", message = "nmra_status must be REGISTERED, NOT_REGISTERED, or UNKNOWN")
    private String nmraStatus;

    private boolean isCombination;

    @NotEmpty(message = "At least one allowed dosage form must be specified")
    private List<DosageForm> allowedDosageForms;
}
