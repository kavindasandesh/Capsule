package com.capsule.service;

import com.capsule.domain.DosageForm;
import com.capsule.domain.MedicineCatalog;
import com.capsule.domain.MedicineCatalogDosageForm;
import com.capsule.dto.MedicineCatalogRequest;
import com.capsule.dto.MedicineCatalogResponse;
import com.capsule.exception.ConflictException;
import com.capsule.exception.DuplicateResourceException;
import com.capsule.exception.ResourceNotFoundException;
import com.capsule.repository.MedicineCatalogDosageFormRepository;
import com.capsule.repository.MedicineCatalogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MedicineCatalogService {

    private final MedicineCatalogRepository catalogRepository;
    private final MedicineCatalogDosageFormRepository dosageFormRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<MedicineCatalogResponse> searchPublicCatalog(
            String q, String category, String handlingClass, DosageForm dosageForm, Pageable pageable) {

        String trimmedQ = (q != null && !q.isBlank()) ? q.trim() : null;
        String trimmedCategory = (category != null && !category.isBlank()) ? category.trim() : null;
        String trimmedClass = (handlingClass != null && !handlingClass.isBlank()) ? handlingClass.trim().toUpperCase() : null;

        Page<MedicineCatalog> page;
        if (dosageForm != null) {
            page = catalogRepository.searchWithDosageForm(trimmedQ, trimmedCategory, trimmedClass, dosageForm.name(), pageable);
        } else {
            page = catalogRepository.search(trimmedQ, trimmedCategory, trimmedClass, pageable);
        }

        return page.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public Page<MedicineCatalogResponse> searchAdminCatalog(
            String q, String category, String handlingClass, Boolean active, Pageable pageable) {
        String trimmedQ = (q != null && !q.isBlank()) ? q.trim() : null;
        String trimmedCategory = (category != null && !category.isBlank()) ? category.trim() : null;
        String trimmedClass = (handlingClass != null && !handlingClass.isBlank()) ? handlingClass.trim().toUpperCase() : null;

        return catalogRepository.searchAdmin(trimmedQ, trimmedCategory, trimmedClass, active, pageable)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public MedicineCatalogResponse getById(UUID id) {
        MedicineCatalog entry = catalogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + id));
        return mapToResponse(entry);
    }

    @Transactional
    public MedicineCatalogResponse createEntry(MedicineCatalogRequest request, UUID adminId) {
        if (catalogRepository.findByCode(request.getCode().trim()).isPresent()) {
            throw new DuplicateResourceException("Catalog entry with code already exists: " + request.getCode());
        }

        MedicineCatalog entry = MedicineCatalog.builder()
                .code(request.getCode().trim())
                .genericName(request.getGenericName().trim().toLowerCase())
                .displayName(request.getDisplayName().trim())
                .category(request.getCategory().trim())
                .indicationGroup(request.getIndicationGroup() != null ? request.getIndicationGroup().trim() : null)
                .drugClass(request.getDrugClass() != null ? request.getDrugClass().trim() : null)
                .exampleBrand(request.getExampleBrand() != null ? request.getExampleBrand().trim() : null)
                .formDescription(request.getFormDescription() != null ? request.getFormDescription().trim() : null)
                .handlingClass(request.getHandlingClass().trim().toUpperCase())
                .nmraStatus(request.getNmraStatus().trim().toUpperCase())
                .isCombination(request.isCombination())
                .active(true)
                .build();

        MedicineCatalog saved = catalogRepository.save(entry);

        // Add dosage forms
        if (request.getAllowedDosageForms() != null) {
            Set<DosageForm> distinctForms = new LinkedHashSet<>(request.getAllowedDosageForms());
            for (DosageForm form : distinctForms) {
                MedicineCatalogDosageForm df = MedicineCatalogDosageForm.builder()
                        .catalog(saved)
                        .dosageForm(form)
                        .build();
                dosageFormRepository.save(df);
            }
        }

        auditService.record(adminId, "CATALOG_CREATE", "medicine_catalog", saved.getId(),
                "{\"code\":\"" + saved.getCode() + "\",\"action\":\"created\"}");

        return getById(saved.getId());
    }

    @Transactional
    public MedicineCatalogResponse updateEntry(UUID id, MedicineCatalogRequest request, UUID adminId) {
        MedicineCatalog entry = catalogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + id));

        Optional<MedicineCatalog> withCode = catalogRepository.findByCode(request.getCode().trim());
        if (withCode.isPresent() && !withCode.get().getId().equals(id)) {
            throw new DuplicateResourceException("Another catalog entry exists with code: " + request.getCode());
        }

        entry.setCode(request.getCode().trim());
        entry.setGenericName(request.getGenericName().trim().toLowerCase());
        entry.setDisplayName(request.getDisplayName().trim());
        entry.setCategory(request.getCategory().trim());
        entry.setIndicationGroup(request.getIndicationGroup() != null ? request.getIndicationGroup().trim() : null);
        entry.setDrugClass(request.getDrugClass() != null ? request.getDrugClass().trim() : null);
        entry.setExampleBrand(request.getExampleBrand() != null ? request.getExampleBrand().trim() : null);
        entry.setFormDescription(request.getFormDescription() != null ? request.getFormDescription().trim() : null);
        entry.setHandlingClass(request.getHandlingClass().trim().toUpperCase());
        entry.setNmraStatus(request.getNmraStatus().trim().toUpperCase());
        entry.setCombination(request.isCombination());

        catalogRepository.save(entry);

        // Update allowed dosage forms safely
        if (request.getAllowedDosageForms() != null) {
            List<MedicineCatalogDosageForm> currentForms = dosageFormRepository.findByCatalogId(id);
            Set<DosageForm> requestedForms = new LinkedHashSet<>(request.getAllowedDosageForms());

            for (MedicineCatalogDosageForm existing : currentForms) {
                if (!requestedForms.contains(existing.getDosageForm())) {
                    // Check if referenced by listing or prescription item before removing
                    if (dosageFormRepository.isReferencedByListingOrPrescription(id, existing.getDosageForm().name())) {
                        throw new ConflictException("Cannot remove dosage form " + existing.getDosageForm() +
                                " as it is referenced by existing listings or prescriptions");
                    }
                    dosageFormRepository.delete(existing);
                } else {
                    requestedForms.remove(existing.getDosageForm()); // already present
                }
            }

            // Insert new ones
            for (DosageForm form : requestedForms) {
                MedicineCatalogDosageForm df = MedicineCatalogDosageForm.builder()
                        .catalog(entry)
                        .dosageForm(form)
                        .build();
                dosageFormRepository.save(df);
            }
        }

        auditService.record(adminId, "CATALOG_UPDATE", "medicine_catalog", entry.getId(),
                "{\"code\":\"" + entry.getCode() + "\",\"action\":\"updated\"}");

        return getById(entry.getId());
    }

    @Transactional
    public MedicineCatalogResponse addDosageForm(UUID catalogId, DosageForm dosageForm, UUID adminId) {
        MedicineCatalog catalog = catalogRepository.findById(catalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + catalogId));

        if (!dosageFormRepository.existsByCatalogIdAndDosageForm(catalogId, dosageForm)) {
            MedicineCatalogDosageForm df = MedicineCatalogDosageForm.builder()
                    .catalog(catalog)
                    .dosageForm(dosageForm)
                    .build();
            dosageFormRepository.save(df);

            auditService.record(adminId, "CATALOG_DOSAGE_FORM_ADD", "medicine_catalog_dosage_forms",
                    catalogId, "{\"code\":\"" + catalog.getCode() + "\",\"dosageForm\":\"" + dosageForm.name() + "\"}");
        }

        return getById(catalogId);
    }

    @Transactional
    public MedicineCatalogResponse removeDosageForm(UUID catalogId, DosageForm dosageForm, UUID adminId) {
        MedicineCatalog catalog = catalogRepository.findById(catalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + catalogId));

        if (!dosageFormRepository.existsByCatalogIdAndDosageForm(catalogId, dosageForm)) {
            throw new ResourceNotFoundException("Dosage form " + dosageForm + " not found on catalog entry");
        }

        if (dosageFormRepository.isReferencedByListingOrPrescription(catalogId, dosageForm.name())) {
            throw new ConflictException("Cannot remove dosage form " + dosageForm +
                    " as it is referenced by existing listings or prescriptions");
        }

        dosageFormRepository.deleteByCatalogIdAndDosageForm(catalogId, dosageForm);

        auditService.record(adminId, "CATALOG_DOSAGE_FORM_REMOVE", "medicine_catalog_dosage_forms",
                catalogId, "{\"code\":\"" + catalog.getCode() + "\",\"dosageForm\":\"" + dosageForm.name() + "\"}");

        return getById(catalogId);
    }

    @Transactional
    public MedicineCatalogResponse setActiveStatus(UUID id, boolean active, UUID adminId) {
        MedicineCatalog entry = catalogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine catalog entry not found: " + id));

        entry.setActive(active);
        catalogRepository.save(entry);

        auditService.record(adminId, active ? "CATALOG_ACTIVATE" : "CATALOG_DEACTIVATE",
                "medicine_catalog", entry.getId(),
                "{\"code\":\"" + entry.getCode() + "\",\"active\":" + active + "}");

        return getById(entry.getId());
    }

    private MedicineCatalogResponse mapToResponse(MedicineCatalog m) {
        List<MedicineCatalogDosageForm> dfs = dosageFormRepository.findByCatalogId(m.getId());
        List<DosageForm> forms = dfs.stream().map(MedicineCatalogDosageForm::getDosageForm).sorted().toList();

        return MedicineCatalogResponse.builder()
                .id(m.getId())
                .code(m.getCode())
                .genericName(m.getGenericName())
                .displayName(m.getDisplayName())
                .category(m.getCategory())
                .indicationGroup(m.getIndicationGroup())
                .drugClass(m.getDrugClass())
                .exampleBrand(m.getExampleBrand())
                .formDescription(m.getFormDescription())
                .handlingClass(m.getHandlingClass())
                .nmraStatus(m.getNmraStatus())
                .isCombination(m.isCombination())
                .active(m.isActive())
                .allowedDosageForms(forms)
                .build();
    }
}
