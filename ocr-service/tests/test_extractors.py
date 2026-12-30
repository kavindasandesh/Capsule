"""Unit tests for pharmaceutical field extractors and normalizers."""

from __future__ import annotations

from datetime import date

import pytest

from app.core.catalog import MedicineCatalog
from app.matching.extractors import (
    canonicalize_dosage_form,
    extract_batch_number,
    extract_doctor_info,
    extract_dosage_forms,
    extract_expiry_date,
    extract_medicine_candidates,
    extract_prescription_date,
    extract_quantity,
    extract_strengths,
    normalize_strength,
    parse_concentration_numerator,
    parse_date_string,
)


class TestStrengthExtraction:
    @pytest.mark.parametrize(
        ("raw", "expected"),
        [
            ("400 mg", (400.0, "mg")),
            ("400mg", (400.0, "mg")),
            ("0.5 g", (500.0, "mg")),
            ("1 gm", (1000.0, "mg")),
            ("500 mcg", (500.0, "mcg")),
            ("500 ug", (500.0, "mcg")),
            ("500 µg", (500.0, "mcg")),
            ("100 IU", (100.0, "iu")),
            ("100 mg/5 ml", (20.0, "mg/ml")),
            ("10 mg/ml", (10.0, "mg/ml")),
            ("24/26 mg", (50.0, "combo:24/26:mg")),
            ("24mg/26mg", (50.0, "combo:24/26:mg")),
            ("2.5%", (2.5, "%")),
        ],
    )
    def test_normalize_strength_equivalences(
        self, raw: str, expected: tuple[float, str]
    ) -> None:
        assert normalize_strength(raw) == expected

    def test_gram_and_milligram_equivalence(self) -> None:
        assert normalize_strength("0.5 g") == normalize_strength("500 mg")
        assert normalize_strength("1 g") == normalize_strength("1000 mg")

    def test_parse_concentration_numerator(self) -> None:
        assert parse_concentration_numerator("40 mg/0.4 ml") == (40.0, "mg")
        assert parse_concentration_numerator("100 mg/5 ml") == (100.0, "mg")
        assert parse_concentration_numerator("400 mg") is None

    def test_extract_strengths_from_ocr_text(self) -> None:
        text = "Rx: Adalimumab 40 mg/0.4 ml Pre-filled Syringe\nAlternative: Deferasirox 0.5 g"
        strengths = extract_strengths(text)
        assert "40 mg/0.4 ml" in strengths
        assert "0.5 g" in strengths


class TestDosageFormExtraction:
    @pytest.mark.parametrize(
        ("raw", "canonical"),
        [
            ("Film-Coated Tablets", "tablet"),
            ("Dispersible Tablet", "tablet"),
            ("Caplets", "tablet"),
            ("Tab", "tablet"),
            ("Hard Gelatin Capsules", "capsule"),
            ("Softgels", "capsule"),
            ("Caps", "capsule"),
            ("Pre-filled Syringe", "injection"),
            ("Pre-filled Pen", "injection"),
            ("IV Infusion", "injection"),
            ("Vial", "injection"),
            ("Oral Suspension", "solution"),
            ("Syrup", "solution"),
            ("Nebulizer", "inhaler"),
            ("Powder for Injection", "powder"),
            ("Ointment", "cream"),
            ("Depot Implant", "implant"),
        ],
    )
    def test_canonicalize_dosage_form_aliases(self, raw: str, canonical: str) -> None:
        assert canonicalize_dosage_form(raw) == canonical

    def test_extract_dosage_forms_unique_order(self) -> None:
        text = "Glivec 400 mg Film-Coated Tablets. 30 Tablets per box. Hard Capsules not included."
        assert extract_dosage_forms(text) == ["tablet", "capsule"]


class TestDateExtraction:
    @pytest.mark.parametrize(
        ("raw", "expected"),
        [
            ("03/2028", date(2028, 3, 31)),
            ("02/2028", date(2028, 2, 29)),  # Leap year month-end
            ("08.2028", date(2028, 8, 31)),
            ("2028-11", date(2028, 11, 30)),
            ("MAR 2029", date(2029, 3, 31)),
            ("06/28", date(2028, 6, 30)),
            ("15/06/2028", date(2028, 6, 15)),
            ("2028-06-15", date(2028, 6, 15)),
        ],
    )
    def test_parse_expiry_date_formats(self, raw: str, expected: date) -> None:
        assert parse_date_string(raw, is_expiry=True) == expected

    def test_extract_expiry_prioritizes_exp_over_mfg(self) -> None:
        text = "BATCH NO: BN2026A1\nMFG: 01/2025\nEXP: 03/2028"
        raw, parsed = extract_expiry_date(text)
        assert raw == "03/2028"
        assert parsed == date(2028, 3, 31)

    def test_extract_expiry_dot_iso_month_and_short_formats(self) -> None:
        assert extract_expiry_date("Use By: 08.2028")[1] == date(2028, 8, 31)
        assert extract_expiry_date("EXPIRY 2028-11")[1] == date(2028, 11, 30)
        assert extract_expiry_date("Best Before MAR 2029")[1] == date(2029, 3, 31)
        assert extract_expiry_date("EXP 06/28")[1] == date(2028, 6, 30)
        # Untagged dates fallback: later date wins
        assert extract_expiry_date("01/2025   09/2028")[1] == date(2028, 9, 30)

    def test_extract_prescription_date_excludes_dob_and_exp(self) -> None:
        text = "DOB: 12/04/1980\nEXP: 05/2029\nDate: 05/06/2026\nRx: Imatinib 400 mg"
        raw, parsed = extract_prescription_date(text)
        assert raw == "05/06/2026"
        assert parsed == date(2026, 6, 5)


class TestBatchQuantityDoctorAndMedicineExtraction:
    @pytest.mark.parametrize(
        ("text", "expected"),
        [
            ("BATCH NO: BN2026A41", "BN2026A41"),
            ("LOT: 78421B", "78421B"),
            ("B.No. AB-44901", "AB-44901"),
            ("Standalone code LOT44819X on carton", "LOT44819X"),
            ("BATCH NO: EXP", None),
        ],
    )
    def test_extract_batch_number(self, text: str, expected: str | None) -> None:
        assert extract_batch_number(text) == expected

    def test_extract_quantity_avoids_strength_and_reg_confusion(self) -> None:
        assert extract_quantity("Rx: Imatinib 400 mg\nQuantity: 30 Tablets") == 30
        assert extract_quantity("Pack of 28 Film-Coated Tablets") == 28
        assert extract_quantity("Palbociclib 125 mg x 21") == 21
        assert extract_quantity("Imatinib 400 mg SLMC Reg No 18452") is None

    def test_extract_doctor_name_and_slmc_reg(self) -> None:
        text = "Prescribed by: Dr. Nimal Perera, MBBS\nSLMC Reg No: 18452"
        doc_name, doc_reg = extract_doctor_info(text)
        assert doc_name == "Dr. Nimal Perera"
        assert doc_reg == "SLMC 18452"

    def test_extract_medicine_candidates_with_and_without_catalog(
        self, catalog: MedicineCatalog
    ) -> None:
        text = "GLIVEC\nImatinib mesylate 400 mg Film-Coated Tablets\nEXP 03/2028"
        gen, brand = extract_medicine_candidates(text, text.splitlines(), catalog)
        assert gen == "Imatinib mesylate"
        assert brand == "Glivec"

        # Without catalog fallback
        rx_text = "Rx: Osimertinib 80 mg Tablets"
        gen2, brand2 = extract_medicine_candidates(rx_text, rx_text.splitlines(), catalog=None)
        assert gen2 == "Osimertinib"
        assert brand2 is None
