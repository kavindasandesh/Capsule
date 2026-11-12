package com.capsule.service;

import com.capsule.domain.DosageForm;
import com.capsule.domain.QuantityUnit;
import com.capsule.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Validates that a quantity_unit is compatible with a dosage_form.
 *
 * Compatibility table (documented in docs/ASSUMPTIONS.md assumption 40):
 *   TABLET         → TABLET
 *   CAPSULE        → CAPSULE
 *   ORAL_SOLUTION  → BOTTLE
 *   ORAL_GRANULES  → SACHET, BOTTLE
 *   SC_INJECTION   → VIAL, AMPOULE
 *   IV_INJECTION   → VIAL, AMPOULE
 *   IM_INJECTION   → VIAL, AMPOULE
 *   SC_PEN         → PEN
 *   IV_INFUSION    → VIAL
 *   INHALATION     → VIAL, AMPOULE, BOTTLE
 *   IMPLANT        → OTHER
 */
@Component
public class QuantityUnitCompatibilityValidator {

    private static final Map<DosageForm, Set<QuantityUnit>> COMPATIBILITY;

    static {
        COMPATIBILITY = new EnumMap<>(DosageForm.class);
        COMPATIBILITY.put(DosageForm.TABLET,        Set.of(QuantityUnit.TABLET));
        COMPATIBILITY.put(DosageForm.CAPSULE,       Set.of(QuantityUnit.CAPSULE));
        COMPATIBILITY.put(DosageForm.ORAL_SOLUTION, Set.of(QuantityUnit.BOTTLE));
        COMPATIBILITY.put(DosageForm.ORAL_GRANULES, Set.of(QuantityUnit.SACHET, QuantityUnit.BOTTLE));
        COMPATIBILITY.put(DosageForm.SC_INJECTION,  Set.of(QuantityUnit.VIAL, QuantityUnit.AMPOULE));
        COMPATIBILITY.put(DosageForm.IV_INJECTION,  Set.of(QuantityUnit.VIAL, QuantityUnit.AMPOULE));
        COMPATIBILITY.put(DosageForm.IM_INJECTION,  Set.of(QuantityUnit.VIAL, QuantityUnit.AMPOULE));
        COMPATIBILITY.put(DosageForm.SC_PEN,        Set.of(QuantityUnit.PEN));
        COMPATIBILITY.put(DosageForm.IV_INFUSION,   Set.of(QuantityUnit.VIAL));
        COMPATIBILITY.put(DosageForm.INHALATION,    Set.of(QuantityUnit.VIAL, QuantityUnit.AMPOULE, QuantityUnit.BOTTLE));
        COMPATIBILITY.put(DosageForm.IMPLANT,       Set.of(QuantityUnit.OTHER));
    }

    public void validate(DosageForm dosageForm, QuantityUnit quantityUnit) {
        Set<QuantityUnit> allowed = COMPATIBILITY.get(dosageForm);
        if (allowed == null || !allowed.contains(quantityUnit)) {
            throw new BadRequestException(
                    "quantity_unit " + quantityUnit + " is not compatible with dosage_form " + dosageForm +
                    ". Allowed: " + (allowed != null ? allowed : "none"));
        }
    }

    /**
     * Exposed for testing.
     */
    public Set<QuantityUnit> getAllowedUnits(DosageForm dosageForm) {
        return COMPATIBILITY.getOrDefault(dosageForm, Set.of());
    }
}
