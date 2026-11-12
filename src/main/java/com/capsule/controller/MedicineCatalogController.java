package com.capsule.controller;

import com.capsule.domain.DosageForm;
import com.capsule.dto.MedicineCatalogResponse;
import com.capsule.service.MedicineCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
@RequiredArgsConstructor
@Tag(name = "Medicine Catalog", description = "Public catalog browse and search for authenticated users")
public class MedicineCatalogController {

    private final MedicineCatalogService catalogService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Search and filter medicine catalog",
               description = "Paginated list of active medicines with search query and category/class/form filters")
    public ResponseEntity<Page<MedicineCatalogResponse>> searchCatalog(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(value = "handling_class", required = false) String handlingClassSnake,
            @RequestParam(value = "handlingClass", required = false) String handlingClassCamel,
            @RequestParam(value = "dosage_form", required = false) DosageForm dosageFormSnake,
            @RequestParam(value = "dosageForm", required = false) DosageForm dosageFormCamel,
            @PageableDefault(size = 20) Pageable pageable) {

        String handlingClass = handlingClassSnake != null ? handlingClassSnake : handlingClassCamel;
        DosageForm dosageForm = dosageFormSnake != null ? dosageFormSnake : dosageFormCamel;

        return ResponseEntity.ok(catalogService.searchPublicCatalog(q, category, handlingClass, dosageForm, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get medicine catalog entry by ID")
    public ResponseEntity<MedicineCatalogResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(catalogService.getById(id));
    }
}
