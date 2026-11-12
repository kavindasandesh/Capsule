package com.capsule.dto;

import com.capsule.domain.DosageForm;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Medicine catalog item response")
public class MedicineCatalogResponse {

    private UUID id;
    private String code;
    private String genericName;
    private String displayName;
    private String category;
    private String indicationGroup;
    private String drugClass;
    private String exampleBrand;
    private String formDescription;
    private String handlingClass;
    private String nmraStatus;
    private boolean isCombination;
    private boolean active;
    private List<DosageForm> allowedDosageForms;
}
