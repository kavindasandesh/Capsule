"""Unit tests for the CAPSULE OCR verdict evaluation engine and pre-fill builder."""

from __future__ import annotations

from datetime import date

from app.core.catalog import MedicineCatalog
from app.core.config import Settings
from app.matching.verdict import (
    evaluate_label_check,
    evaluate_prescription_check,
    extract_prescription_suggestions,
)
from app.models.schemas import (
    ADVISORY_NOTICE,
    ExpiryStatus,
    FieldMatchStatus,
    LabelDetails,
    PrescriptionDetails,
    PrescriptionValidityStatus,
    Verdict,
)
from app.vision.engine import OCRResult
from app.vision.quality import QualityResult

_REF_DATE = date(2026, 6, 15)


def _good_quality(*, is_blurry: bool = False) -> QualityResult:
    return QualityResult(
        width=1100,
        height=800,
        format="PNG",
        size_bytes=95000,
        blur_score=25.0 if is_blurry else 240.0,
        brightness=210.0,
        is_blurry=is_blurry,
        is_low_resolution=False,
        warnings=["Image appears blurry."] if is_blurry else [],
    )


def _ocr(text: str, confidence: float = 0.92) -> OCRResult:
    return OCRResult(
        text=text,
        lines=[ln for ln in text.splitlines() if ln.strip()],
        tokens=[],
        confidence=confidence,
        engine_name="fake-ocr",
        variant_used="clean_gray",
    )


class TestPrescriptionVerdict:
    def test_prescription_pass_with_unit_equivalence(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = (
            "Date: 05/06/2026\n"
            "Rx: Deferasirox 0.5 g Dispersible Tablets\n"
            "Quantity: 30 Tablets\n"
            "Dr. Mahesh Gunasekara\n"
            "SLMC Reg No: 21048"
        )
        details = PrescriptionDetails(
            generic_name="Deferasirox",
            strength="500 mg",
            dosage_form="Tablet",
            quantity=30,
            prescription_date="2026-06-05",
            doctor_name="Dr. Mahesh Gunasekara",
            doctor_registration_number="SLMC 21048",
        )
        res = evaluate_prescription_check(
            ocr_result=_ocr(ocr_text, 0.94),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
            processing_time_ms=42,
        )
        assert res.verdict == Verdict.PASS
        assert res.ocr_available is True
        assert res.advisory_notice == ADVISORY_NOTICE
        assert res.prescription_validity is not None
        assert res.prescription_validity.status == PrescriptionValidityStatus.VALID
        assert all(f.status == FieldMatchStatus.MATCH for f in res.fields)
        assert res.processing_time_ms == 42

    def test_prescription_fail_on_strength_mismatch(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "Date: 09/06/2026\nRx: Olaparib 150 mg Film-Coated Tablets"
        details = PrescriptionDetails(
            generic_name="Olaparib",
            strength="100 mg",
            dosage_form="Tablet",
        )
        res = evaluate_prescription_check(
            ocr_result=_ocr(ocr_text, 0.93),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.FAIL
        strength_f = next(f for f in res.fields if f.field == "strength")
        assert strength_f.status == FieldMatchStatus.MISMATCH

    def test_prescription_fail_on_expired_prescription(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "Date: 01/03/2026\nRx: Imatinib mesylate 400 mg Tablets"
        details = PrescriptionDetails(
            generic_name="Imatinib mesylate",
            strength="400 mg",
            dosage_form="Tablet",
            prescription_date="2026-03-01",
        )
        res = evaluate_prescription_check(
            ocr_result=_ocr(ocr_text, 0.92),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.FAIL
        assert res.prescription_validity is not None
        assert res.prescription_validity.status == PrescriptionValidityStatus.EXPIRED

    def test_prescription_warn_on_low_confidence_and_blur(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "Date: 10/06/2026\nRx: Palbociclib 125 mg Capsules"
        details = PrescriptionDetails(
            generic_name="Palbociclib",
            strength="125 mg",
            dosage_form="Capsule",
        )
        res = evaluate_prescription_check(
            ocr_result=_ocr(ocr_text, 0.45),
            details=details,
            quality=_good_quality(is_blurry=True),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.WARN
        assert any("confidence" in r.lower() for r in res.reasons)
        assert any("blurry" in r.lower() for r in res.reasons)

    def test_prescription_unreadable_empty_ocr_returns_warn_unavailable(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        details = PrescriptionDetails(
            generic_name="Imatinib mesylate",
            strength="400 mg",
            dosage_form="Tablet",
        )
        res = evaluate_prescription_check(
            ocr_result=_ocr("   ", 0.0),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.WARN
        assert res.ocr_available is False
        assert res.confidence == 0.0
        assert res.suggested_fields == {}


class TestLabelVerdict:
    def test_label_pass_with_batch_ocr_confusion_and_mfg_ignored(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = (
            "GLIVEC\n"
            "Imatinib mesylate 400 mg Film-Coated Tablets\n"
            "BATCH NO: BN2O26A4I\n"  # O instead of 0, I instead of 1
            "MFG: 01/2025\n"
            "EXP: 03/2028"
        )
        details = LabelDetails(
            medicine_name="Imatinib mesylate",
            brand="Glivec",
            strength="400 mg",
            dosage_form="Tablet",
            batch_number="BN2026A41",
            expiry_date="03/2028",
        )
        res = evaluate_label_check(
            ocr_result=_ocr(ocr_text, 0.91),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.PASS
        assert res.expiry_evaluation is not None
        assert res.expiry_evaluation.status == ExpiryStatus.VALID
        batch_f = next(f for f in res.fields if f.field == "batch_number")
        assert batch_f.status == FieldMatchStatus.MATCH

    def test_label_fail_on_expired_medicine(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "EXJADE\nDeferasirox 500 mg Tablets\nBATCH: EX10294A\nEXP: 01/2025"
        details = LabelDetails(
            medicine_name="Deferasirox",
            brand="Exjade",
            strength="500 mg",
            dosage_form="Tablet",
            batch_number="EX10294A",
            expiry_date="01/2025",
        )
        res = evaluate_label_check(
            ocr_result=_ocr(ocr_text, 0.92),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.FAIL
        assert res.expiry_evaluation is not None
        assert res.expiry_evaluation.status == ExpiryStatus.EXPIRED

    def test_label_below_min_shelf_life_respects_configurable_policy(
        self, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "LYNPARZA\nOlaparib 150 mg Tablets\nEXP: 09/2026"
        details = LabelDetails(
            medicine_name="Olaparib",
            brand="Lynparza",
            strength="150 mg",
            dosage_form="Tablet",
            expiry_date="09/2026",
        )
        strict_settings = Settings(fail_on_below_min_shelf_life=True, min_shelf_life_months=6)
        res_fail = evaluate_label_check(
            ocr_result=_ocr(ocr_text, 0.90),
            details=details,
            quality=_good_quality(),
            settings=strict_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res_fail.verdict == Verdict.FAIL
        assert res_fail.expiry_evaluation is not None
        assert res_fail.expiry_evaluation.status == ExpiryStatus.BELOW_MIN_SHELF_LIFE

        warn_settings = Settings(fail_on_below_min_shelf_life=False, min_shelf_life_months=6)
        res_warn = evaluate_label_check(
            ocr_result=_ocr(ocr_text, 0.90),
            details=details,
            quality=_good_quality(),
            settings=warn_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res_warn.verdict == Verdict.WARN

    def test_label_fail_on_wrong_medicine_name(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = "OZEMPIC\nSemaglutide 1 mg Pre-filled Pen\nEXP: 08/2028"
        details = LabelDetails(
            medicine_name="Adalimumab",
            strength="1 mg",
            dosage_form="Injection",
            expiry_date="08/2028",
        )
        res = evaluate_label_check(
            ocr_result=_ocr(ocr_text, 0.93),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.FAIL
        med_f = next(f for f in res.fields if f.field == "medicine_name")
        assert med_f.status == FieldMatchStatus.MISMATCH

    def test_label_unreadable_empty_ocr_returns_warn_unavailable(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        details = LabelDetails(
            medicine_name="Imatinib mesylate",
            strength="400 mg",
            dosage_form="Tablet",
        )
        res = evaluate_label_check(
            ocr_result=_ocr("", 0.0),
            details=details,
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            reference_date=_REF_DATE,
        )
        assert res.verdict == Verdict.WARN
        assert res.ocr_available is False


class TestPrescriptionExtractSuggestions:
    def test_extract_suggestions_populates_fields(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        ocr_text = (
            "Date: 05/06/2026\n"
            "Rx: Imatinib mesylate 400 mg Film-Coated Tablets\n"
            "Quantity: 30 Tablets\n"
            "Dr. Nimal Perera\n"
            "SLMC Reg No: 18452"
        )
        res = extract_prescription_suggestions(
            ocr_result=_ocr(ocr_text, 0.91),
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
            processing_time_ms=55,
        )
        assert res.ocr_available is True
        assert res.advisory_notice == ADVISORY_NOTICE
        assert res.suggested_fields["generic_name"] == "Imatinib mesylate"
        assert res.suggested_fields["strength"] == "400 mg"
        assert res.suggested_fields["dosage_form"] == "tablet"
        assert res.suggested_fields["quantity"] == 30
        assert res.suggested_fields["prescription_date"] == "2026-06-05"
        assert res.suggested_fields["doctor_name"] == "Dr. Nimal Perera"
        assert res.suggested_fields["doctor_registration_number"] == "SLMC 18452"

    def test_extract_suggestions_empty_text(
        self, test_settings: Settings, catalog: MedicineCatalog
    ) -> None:
        res = extract_prescription_suggestions(
            ocr_result=_ocr("", 0.0),
            quality=_good_quality(),
            settings=test_settings,
            catalog=catalog,
        )
        assert res.ocr_available is False
        assert res.suggested_fields == {}
