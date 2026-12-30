package com.capsule.service;

import com.capsule.exception.BadRequestException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Normalises strength values and units according to CAPSULE rules.
 *
 * <ul>
 *   <li>g  → mg  (×1000)</li>
 *   <li>mcg → mg (÷1000)</li>
 *   <li>mcg/ml → mg/ml (÷1000)</li>
 *   <li>All other canonical units pass through unchanged.</li>
 *   <li>BigDecimal only; scale 6; never float/double.</li>
 *   <li>Rejects zero, negative, null, unknown units.</li>
 * </ul>
 *
 * For combination catalog entries ({@code is_combination = true}), only
 * {@code strength_label} is accepted; value/unit must be null.
 * For non-combination entries, value + unit are required; label must be null.
 */
@Service
public class StrengthNormalizer {

    private static final int SCALE = 6;
    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    public enum StrengthUnit {
        MG, ML, MG_PER_ML,
        IU, IU_PER_ML,
        UNITS, UNITS_PER_ML
    }

    public record NormalizedStrength(BigDecimal value, StrengthUnit unit) {}

    /**
     * Normalize a user-supplied value + unit string to canonical form.
     * Accepted input units (case-insensitive): g, mg, mcg, ml, mg/ml, mcg/ml, IU, IU/ml, units, units/ml.
     */
    public NormalizedStrength normalize(BigDecimal value, String inputUnit) {
        if (value == null) {
            throw new BadRequestException("Strength value must not be null");
        }
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Strength value must be positive, got: " + value.toPlainString());
        }
        if (inputUnit == null || inputUnit.isBlank()) {
            throw new BadRequestException("Strength unit must not be null or blank");
        }

        String unit = inputUnit.trim().toLowerCase();
        return switch (unit) {
            case "g"        -> new NormalizedStrength(scale(value.multiply(THOUSAND)), StrengthUnit.MG);
            case "mg"       -> new NormalizedStrength(scale(value), StrengthUnit.MG);
            case "mcg"      -> new NormalizedStrength(scale(value.divide(THOUSAND, SCALE, RoundingMode.HALF_UP)), StrengthUnit.MG);
            case "ml"       -> new NormalizedStrength(scale(value), StrengthUnit.ML);
            case "mg/ml"    -> new NormalizedStrength(scale(value), StrengthUnit.MG_PER_ML);
            case "mcg/ml"   -> new NormalizedStrength(scale(value.divide(THOUSAND, SCALE, RoundingMode.HALF_UP)), StrengthUnit.MG_PER_ML);
            case "iu"       -> new NormalizedStrength(scale(value), StrengthUnit.IU);
            case "iu/ml"    -> new NormalizedStrength(scale(value), StrengthUnit.IU_PER_ML);
            case "units"    -> new NormalizedStrength(scale(value), StrengthUnit.UNITS);
            case "units/ml" -> new NormalizedStrength(scale(value), StrengthUnit.UNITS_PER_ML);
            default -> throw new BadRequestException("Unknown strength unit: '" + inputUnit + "'. " +
                    "Accepted: g, mg, mcg, ml, mg/ml, mcg/ml, IU, IU/ml, units, units/ml");
        };
    }

    /**
     * Validate a strength_label for a combination product.
     * Must be non-null, lowercase, no whitespace.
     */
    public String validateCombinationLabel(String label) {
        if (label == null || label.isBlank()) {
            throw new BadRequestException("strength_label is required for combination products");
        }
        if (!label.equals(label.toLowerCase())) {
            throw new BadRequestException("strength_label must be lowercase: '" + label + "'");
        }
        if (label.contains(" ") || label.contains("\t")) {
            throw new BadRequestException("strength_label must not contain whitespace: '" + label + "'");
        }
        return label;
    }

    /**
     * Assert that for a non-combination item, label is null and value+unit are set;
     * for combination items, value and unit are null and label is set.
     */
    public void validateMutualExclusivity(boolean isCombination, BigDecimal value, String unit, String label) {
        if (isCombination) {
            if (value != null || unit != null) {
                throw new BadRequestException("Combination products must use strength_label, not value/unit");
            }
            validateCombinationLabel(label);
        } else {
            if (label != null) {
                throw new BadRequestException("Non-combination products must use strength_value and strength_unit, not strength_label");
            }
            if (value == null || unit == null) {
                throw new BadRequestException("strength_value and strength_unit are both required for non-combination products");
            }
        }
    }

    private BigDecimal scale(BigDecimal v) {
        return v.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
