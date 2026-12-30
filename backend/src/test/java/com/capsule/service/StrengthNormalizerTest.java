package com.capsule.service;

import com.capsule.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrengthNormalizerTest {

    private StrengthNormalizer normalizer;

    @BeforeEach
    void setUp() {
        normalizer = new StrengthNormalizer();
    }

    @ParameterizedTest
    @CsvSource({
            "1, g, 1000.000000, MG",
            "0.1, g, 100.000000, MG",
            "500, mg, 500.000000, MG",
            "250, mcg, 0.250000, MG",
            "1000, mcg, 1.000000, MG",
            "10, ml, 10.000000, ML",
            "5, mg/ml, 5.000000, MG_PER_ML",
            "500, mcg/ml, 0.500000, MG_PER_ML",
            "100, iu, 100.000000, IU",
            "100, iu/ml, 100.000000, IU_PER_ML",
            "50, units, 50.000000, UNITS",
            "50, units/ml, 50.000000, UNITS_PER_ML"
    })
    @DisplayName("Parameterized conversions: g, mcg, mcg/ml to canonical units and exact scale 6")
    void shouldConvertUnitsCorrectly(String inputVal, String inputUnit, String expectedVal, String expectedUnit) {
        StrengthNormalizer.NormalizedStrength result = normalizer.normalize(new BigDecimal(inputVal), inputUnit);

        assertThat(result.value()).isEqualByComparingTo(new BigDecimal(expectedVal));
        assertThat(result.value().scale()).isEqualTo(6);
        assertThat(result.unit().name()).isEqualTo(expectedUnit);
    }

    @Test
    @DisplayName("0.1 g converts to exactly 100.000000 mg")
    void shouldConvertPointOneGramToExactHundredMilligrams() {
        StrengthNormalizer.NormalizedStrength result = normalizer.normalize(new BigDecimal("0.1"), "g");

        assertThat(result.value()).isEqualByComparingTo(new BigDecimal("100.000000"));
        assertThat(result.unit()).isEqualTo(StrengthNormalizer.StrengthUnit.MG);
    }

    @Test
    @DisplayName("Reject zero, negative, null, or blank inputs")
    void shouldRejectInvalidValues() {
        assertThatThrownBy(() -> normalizer.normalize(BigDecimal.ZERO, "mg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must be positive");

        assertThatThrownBy(() -> normalizer.normalize(new BigDecimal("-5"), "mg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must be positive");

        assertThatThrownBy(() -> normalizer.normalize(null, "mg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must not be null");

        assertThatThrownBy(() -> normalizer.normalize(new BigDecimal("10"), ""))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must not be null or blank");

        assertThatThrownBy(() -> normalizer.normalize(new BigDecimal("10"), "kilograms"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unknown strength unit");
    }

    @Test
    @DisplayName("Combination label validation: requires lowercase and no whitespace")
    void shouldValidateCombinationLabelRules() {
        assertThat(normalizer.validateCombinationLabel("24mg/26mg")).isEqualTo("24mg/26mg");
        assertThat(normalizer.validateCombinationLabel("sacubitril24mg/valsartan26mg"))
                .isEqualTo("sacubitril24mg/valsartan26mg");

        assertThatThrownBy(() -> normalizer.validateCombinationLabel("24mg / 26mg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("whitespace");

        assertThatThrownBy(() -> normalizer.validateCombinationLabel("24MG/26MG"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("lowercase");

        assertThatThrownBy(() -> normalizer.validateCombinationLabel(""))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("required");
    }

    @Test
    @DisplayName("Mutual exclusivity: combination requires label only; non-combination requires value/unit only")
    void shouldEnforceMutualExclusivity() {
        // Combination requires label, rejects value
        assertThatThrownBy(() -> normalizer.validateMutualExclusivity(true, new BigDecimal("10"), "mg", "24mg/26mg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must use strength_label");

        // Non-combination requires value/unit, rejects label
        assertThatThrownBy(() -> normalizer.validateMutualExclusivity(false, new BigDecimal("10"), "mg", "label"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not strength_label");

        // Non-combination missing value
        assertThatThrownBy(() -> normalizer.validateMutualExclusivity(false, null, "mg", null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("both required");
    }
}
