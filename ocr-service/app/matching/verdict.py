"""Verdict evaluation engine and pre-fill suggestion builder for CAPSULE OCR."""

from __future__ import annotations

import logging
from datetime import date, datetime, timezone
from typing import TYPE_CHECKING

from app.matching.comparator import (
    compare_batch_number,
    compare_brand,
    compare_doctor_name,
    compare_doctor_reg,
    compare_dosage_form,
    compare_expiry_date,
    compare_medicine_name,
    compare_prescription_date,
    compare_quantity,
    compare_strength,
)
from app.matching.extractors import (
    extract_batch_number,
    extract_doctor_info,
    extract_dosage_forms,
    extract_expiry_date,
    extract_medicine_candidates,
    extract_prescription_date,
    extract_quantity,
    extract_strengths,
)
from app.models.schemas import (
    ADVISORY_NOTICE,
    ExpiryEvaluation,
    ExpiryStatus,
    FieldMatchStatus,
    FieldResult,
    ImageQualityReport,
    LabelDetails,
    OCRCheckResponse,
    PrescriptionDetails,
    PrescriptionExtractResponse,
    PrescriptionValidityEvaluation,
    PrescriptionValidityStatus,
    Verdict,
)

if TYPE_CHECKING:
    from app.core.catalog import MedicineCatalog
    from app.core.config import Settings
    from app.vision.engine import OCRResult
    from app.vision.quality import QualityResult

logger = logging.getLogger(__name__)

_NO_TEXT_REASON = (
    "OCR not available: no readable text detected in image; route submission to manual review."
)


def _utc_timestamp() -> str:
    return datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")


def _clamp_confidence(value: float) -> float:
    return round(max(0.0, min(1.0, float(value))), 4)


def _has_readable_text(text: str) -> bool:
    if not text or not text.strip():
        return False
    return sum(1 for ch in text if ch.isalnum()) >= 3


def _build_quality_report(quality: QualityResult) -> ImageQualityReport:
    return ImageQualityReport(
        width=quality.width,
        height=quality.height,
        format=quality.format,
        blur_score=round(float(quality.blur_score), 4),
        is_blurry=bool(quality.is_blurry),
        is_low_resolution=bool(quality.is_low_resolution),
        warnings=list(quality.warnings),
    )


def _dedupe_reasons(reasons: list[str]) -> list[str]:
    seen: set[str] = set()
    unique: list[str] = []
    for reason in reasons:
        cleaned = reason.strip()
        if cleaned and cleaned not in seen:
            seen.add(cleaned)
            unique.append(cleaned)
    return unique


def _build_prescription_suggestions(
    ocr_text: str,
    lines: list[str],
    catalog: MedicineCatalog | None = None,
) -> dict[str, str | int | None]:
    suggestions: dict[str, str | int | None] = {}
    suggested_generic, suggested_brand = extract_medicine_candidates(ocr_text, lines, catalog)
    strengths = extract_strengths(ocr_text)
    dosage_forms = extract_dosage_forms(ocr_text)
    qty = extract_quantity(ocr_text)
    _, rx_date = extract_prescription_date(ocr_text)
    doc_name, doc_reg = extract_doctor_info(ocr_text)

    if suggested_generic:
        suggestions["generic_name"] = suggested_generic
    if suggested_brand:
        suggestions["brand"] = suggested_brand
    if strengths:
        suggestions["strength"] = strengths[0]
    if dosage_forms:
        suggestions["dosage_form"] = dosage_forms[0]
    if qty is not None:
        suggestions["quantity"] = qty
    if rx_date is not None:
        suggestions["prescription_date"] = rx_date.isoformat()
    if doc_name:
        suggestions["doctor_name"] = doc_name
    if doc_reg:
        suggestions["doctor_registration_number"] = doc_reg

    return suggestions


def _build_label_suggestions(
    ocr_text: str,
    lines: list[str],
    catalog: MedicineCatalog | None = None,
) -> dict[str, str | int | None]:
    suggestions: dict[str, str | int | None] = {}
    suggested_generic, suggested_brand = extract_medicine_candidates(ocr_text, lines, catalog)
    strengths = extract_strengths(ocr_text)
    dosage_forms = extract_dosage_forms(ocr_text)
    batch_num = extract_batch_number(ocr_text)
    _, exp_date = extract_expiry_date(ocr_text)

    if suggested_generic or suggested_brand:
        suggestions["medicine_name"] = suggested_generic or suggested_brand
    if suggested_brand:
        suggestions["brand"] = suggested_brand
    if strengths:
        suggestions["strength"] = strengths[0]
    if dosage_forms:
        suggestions["dosage_form"] = dosage_forms[0]
    if batch_num:
        suggestions["batch_number"] = batch_num
    if exp_date is not None:
        suggestions["expiry_date"] = exp_date.strftime("%Y-%m")

    return suggestions


def _empty_field_result(field: str, entered_value: str | None) -> FieldResult:
    if entered_value is None:
        return FieldResult(
            field=field,
            entered_value=None,
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Not provided in form.",
        )
    return FieldResult(
        field=field,
        entered_value=entered_value,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="No readable OCR text available.",
    )


def evaluate_prescription_check(
    ocr_result: OCRResult,
    details: PrescriptionDetails,
    quality: QualityResult,
    settings: Settings,
    catalog: MedicineCatalog | None = None,
    reference_date: date | None = None,
    processing_time_ms: int = 0,
) -> OCRCheckResponse:
    """Evaluate a prescription OCR result against patient-entered prescription details."""
    quality_report = _build_quality_report(quality)
    confidence = _clamp_confidence(ocr_result.confidence)
    proc_ms = max(0, int(processing_time_ms))

    if not _has_readable_text(ocr_result.text):
        empty_fields = [
            _empty_field_result("generic_name", details.generic_name),
            _empty_field_result("strength", details.strength),
            _empty_field_result("dosage_form", details.dosage_form),
            _empty_field_result(
                "quantity", str(details.quantity) if details.quantity is not None else None
            ),
            _empty_field_result("prescription_date", details.prescription_date),
            _empty_field_result("doctor_name", details.doctor_name),
            _empty_field_result("doctor_registration_number", details.doctor_registration_number),
        ]
        reasons = _dedupe_reasons([_NO_TEXT_REASON, *quality_report.warnings])
        logger.debug(
            "Prescription OCR check completed: verdict=WARN ocr_available=False processing_time_ms=%d",
            proc_ms,
        )
        return OCRCheckResponse(
            check_type="prescription",
            verdict=Verdict.WARN,
            ocr_available=False,
            confidence=0.0,
            advisory_notice=ADVISORY_NOTICE,
            fields=empty_fields,
            expiry_evaluation=None,
            prescription_validity=PrescriptionValidityEvaluation(
                status=PrescriptionValidityStatus.NOT_FOUND,
                validity_period_days=settings.prescription_validity_days,
            ),
            image_quality=quality_report,
            suggested_fields={},
            reasons=reasons,
            processing_time_ms=proc_ms,
            timestamp=_utc_timestamp(),
        )

    ocr_text = ocr_result.text
    lines = list(ocr_result.lines) if ocr_result.lines else ocr_text.splitlines()

    # Per-field comparisons
    name_res = compare_medicine_name(
        entered=details.generic_name,
        ocr_text=ocr_text,
        lines=lines,
        threshold=settings.name_match_threshold,
        catalog=catalog,
        field_name="generic_name",
    )
    strength_res = compare_strength(
        entered=details.strength,
        ocr_text=ocr_text,
        threshold=settings.strength_match_threshold,
    )
    dosage_res = compare_dosage_form(
        entered=details.dosage_form,
        ocr_text=ocr_text,
        threshold=settings.dosage_form_match_threshold,
    )
    qty_res = compare_quantity(entered=details.quantity, ocr_text=ocr_text)
    rx_date_res, rx_validity = compare_prescription_date(
        entered=details.prescription_date,
        ocr_text=ocr_text,
        validity_days=settings.prescription_validity_days,
        reference_date=reference_date,
    )
    doctor_res = compare_doctor_name(
        entered=details.doctor_name,
        ocr_text=ocr_text,
        lines=lines,
        threshold=settings.doctor_match_threshold,
    )
    doctor_reg_res = compare_doctor_reg(
        entered=details.doctor_registration_number,
        ocr_text=ocr_text,
    )

    critical_fields = [name_res, strength_res, dosage_res]
    optional_fields = [qty_res, rx_date_res, doctor_res, doctor_reg_res]
    all_fields = [*critical_fields, *optional_fields]

    fail_reasons: list[str] = []
    warn_reasons: list[str] = []

    # FAIL rules
    for f_res in critical_fields:
        if f_res.status == FieldMatchStatus.MISMATCH:
            fail_reasons.append(
                f_res.note or f"Critical field '{f_res.field}' does not match OCR text."
            )

    if rx_validity.status == PrescriptionValidityStatus.EXPIRED:
        fail_reasons.append(
            f"Prescription is expired ({rx_validity.days_old} days old; "
            f"maximum allowed validity is {rx_validity.validity_period_days} days)."
        )

    # WARN rules
    for f_res in critical_fields:
        if f_res.status == FieldMatchStatus.PARTIAL:
            warn_reasons.append(
                f"Critical field '{f_res.field}' only partially matched (score {f_res.score:.2f})."
            )
        elif f_res.status == FieldMatchStatus.NOT_FOUND:
            warn_reasons.append(f"Critical field '{f_res.field}' was not found in OCR text.")

    for f_res in optional_fields:
        if f_res.status == FieldMatchStatus.MISMATCH:
            warn_reasons.append(
                f_res.note or f"Optional field '{f_res.field}' did not match OCR text."
            )
        elif f_res.status == FieldMatchStatus.PARTIAL:
            warn_reasons.append(
                f"Optional field '{f_res.field}' only partially matched (score {f_res.score:.2f})."
            )
        elif f_res.status == FieldMatchStatus.NOT_FOUND:
            warn_reasons.append(f"Provided field '{f_res.field}' was not found in OCR text.")

    if confidence < settings.ocr_confidence_threshold:
        warn_reasons.append(
            f"Overall OCR confidence ({confidence:.2f}) is below threshold "
            f"({settings.ocr_confidence_threshold:.2f})."
        )

    if quality_report.is_blurry and confidence < 0.75:
        warn_reasons.append("Uploaded image appears blurry; manual verification recommended.")

    # Verdict selection
    if fail_reasons:
        verdict = Verdict.FAIL
        reasons = _dedupe_reasons([*fail_reasons, *warn_reasons])
    elif (
        all(f.match for f in critical_fields)
        and confidence >= settings.ocr_confidence_threshold
        and not warn_reasons
        and (not quality_report.is_blurry or confidence >= 0.75)
    ):
        verdict = Verdict.PASS
        pass_reasons = [
            "All required prescription fields verified against OCR text with sufficient confidence."
        ]
        if rx_validity.status == PrescriptionValidityStatus.VALID and rx_validity.days_old is not None:
            pass_reasons.append(
                f"Prescription date is within the {rx_validity.validity_period_days}-day validity period."
            )
        reasons = _dedupe_reasons(pass_reasons)
    else:
        verdict = Verdict.WARN
        reasons = _dedupe_reasons([*warn_reasons, *quality_report.warnings])
        if not reasons:
            reasons = ["Manual review recommended based on OCR verification heuristics."]

    suggested_fields = _build_prescription_suggestions(ocr_text, lines, catalog)

    logger.debug(
        "Prescription OCR check completed: verdict=%s confidence=%.3f processing_time_ms=%d",
        verdict.value,
        confidence,
        proc_ms,
    )

    return OCRCheckResponse(
        check_type="prescription",
        verdict=verdict,
        ocr_available=True,
        confidence=confidence,
        advisory_notice=ADVISORY_NOTICE,
        fields=all_fields,
        expiry_evaluation=None,
        prescription_validity=rx_validity,
        image_quality=quality_report,
        suggested_fields=suggested_fields,
        reasons=reasons,
        processing_time_ms=proc_ms,
        timestamp=_utc_timestamp(),
    )


def evaluate_label_check(
    ocr_result: OCRResult,
    details: LabelDetails,
    quality: QualityResult,
    settings: Settings,
    catalog: MedicineCatalog | None = None,
    reference_date: date | None = None,
    processing_time_ms: int = 0,
) -> OCRCheckResponse:
    """Evaluate a medicine package/label OCR result against donor-entered label details."""
    quality_report = _build_quality_report(quality)
    confidence = _clamp_confidence(ocr_result.confidence)
    proc_ms = max(0, int(processing_time_ms))

    if not _has_readable_text(ocr_result.text):
        empty_fields = [
            _empty_field_result("medicine_name", details.medicine_name),
            _empty_field_result("brand", details.brand),
            _empty_field_result("strength", details.strength),
            _empty_field_result("dosage_form", details.dosage_form),
            _empty_field_result("batch_number", details.batch_number),
            _empty_field_result("expiry_date", details.expiry_date),
        ]
        reasons = _dedupe_reasons([_NO_TEXT_REASON, *quality_report.warnings])
        logger.debug(
            "Label OCR check completed: verdict=WARN ocr_available=False processing_time_ms=%d",
            proc_ms,
        )
        return OCRCheckResponse(
            check_type="label",
            verdict=Verdict.WARN,
            ocr_available=False,
            confidence=0.0,
            advisory_notice=ADVISORY_NOTICE,
            fields=empty_fields,
            expiry_evaluation=ExpiryEvaluation(
                status=ExpiryStatus.NOT_FOUND,
                min_shelf_life_months=settings.min_shelf_life_months,
            ),
            prescription_validity=None,
            image_quality=quality_report,
            suggested_fields={},
            reasons=reasons,
            processing_time_ms=proc_ms,
            timestamp=_utc_timestamp(),
        )

    ocr_text = ocr_result.text
    lines = list(ocr_result.lines) if ocr_result.lines else ocr_text.splitlines()

    # Per-field comparisons
    name_res = compare_medicine_name(
        entered=details.medicine_name,
        ocr_text=ocr_text,
        lines=lines,
        threshold=settings.name_match_threshold,
        catalog=catalog,
        field_name="medicine_name",
    )
    brand_res = compare_brand(
        entered=details.brand,
        ocr_text=ocr_text,
        lines=lines,
        threshold=settings.brand_match_threshold,
    )
    strength_res = compare_strength(
        entered=details.strength,
        ocr_text=ocr_text,
        threshold=settings.strength_match_threshold,
    )
    dosage_res = compare_dosage_form(
        entered=details.dosage_form,
        ocr_text=ocr_text,
        threshold=settings.dosage_form_match_threshold,
    )
    batch_res = compare_batch_number(
        entered=details.batch_number,
        ocr_text=ocr_text,
        threshold=settings.batch_match_threshold,
    )
    expiry_res, expiry_eval = compare_expiry_date(
        entered=details.expiry_date,
        ocr_text=ocr_text,
        min_shelf_life_months=settings.min_shelf_life_months,
        reference_date=reference_date,
    )

    critical_fields = [name_res, strength_res, dosage_res]
    optional_fields = [brand_res, batch_res, expiry_res]
    all_fields = [name_res, brand_res, strength_res, dosage_res, batch_res, expiry_res]

    fail_reasons: list[str] = []
    warn_reasons: list[str] = []

    # FAIL rules
    for f_res in critical_fields:
        if f_res.status == FieldMatchStatus.MISMATCH:
            fail_reasons.append(
                f_res.note or f"Critical field '{f_res.field}' does not match OCR text."
            )

    if expiry_eval.status == ExpiryStatus.EXPIRED:
        fail_reasons.append(
            f"Medicine is expired (expiry date: {expiry_eval.parsed_expiry_date})."
        )
    elif expiry_eval.status == ExpiryStatus.BELOW_MIN_SHELF_LIFE:
        shelf_msg = (
            f"Remaining shelf life ({expiry_eval.months_remaining} months) is below the "
            f"required minimum of {expiry_eval.min_shelf_life_months} months."
        )
        if settings.fail_on_below_min_shelf_life:
            fail_reasons.append(shelf_msg)
        else:
            warn_reasons.append(shelf_msg)
    elif expiry_eval.status == ExpiryStatus.NOT_FOUND:
        warn_reasons.append(
            "Expiry date could not be detected on the medicine label; manual verification required."
        )

    if expiry_res.status == FieldMatchStatus.MISMATCH:
        fail_reasons.append(
            expiry_res.note or "Entered expiry date does not match expiry date printed on label."
        )

    # WARN rules
    for f_res in critical_fields:
        if f_res.status == FieldMatchStatus.PARTIAL:
            warn_reasons.append(
                f"Critical field '{f_res.field}' only partially matched (score {f_res.score:.2f})."
            )
        elif f_res.status == FieldMatchStatus.NOT_FOUND:
            warn_reasons.append(f"Critical field '{f_res.field}' was not found in OCR text.")

    for f_res in optional_fields:
        if f_res.field == "expiry_date" and f_res.status == FieldMatchStatus.MISMATCH:
            continue  # Already captured under fail_reasons
        if f_res.status == FieldMatchStatus.MISMATCH:
            warn_reasons.append(
                f_res.note or f"Optional field '{f_res.field}' did not match OCR text."
            )
        elif f_res.status == FieldMatchStatus.PARTIAL:
            warn_reasons.append(
                f"Optional field '{f_res.field}' only partially matched (score {f_res.score:.2f})."
            )
        elif f_res.status == FieldMatchStatus.NOT_FOUND:
            warn_reasons.append(f"Provided field '{f_res.field}' was not found in OCR text.")

    if confidence < settings.ocr_confidence_threshold:
        warn_reasons.append(
            f"Overall OCR confidence ({confidence:.2f}) is below threshold "
            f"({settings.ocr_confidence_threshold:.2f})."
        )

    if quality_report.is_blurry and confidence < 0.75:
        warn_reasons.append("Uploaded label image appears blurry; manual verification recommended.")

    # Verdict selection
    if fail_reasons:
        verdict = Verdict.FAIL
        reasons = _dedupe_reasons([*fail_reasons, *warn_reasons])
    elif (
        all(f.match for f in critical_fields)
        and expiry_eval.status == ExpiryStatus.VALID
        and confidence >= settings.ocr_confidence_threshold
        and not warn_reasons
        and (not quality_report.is_blurry or confidence >= 0.75)
    ):
        verdict = Verdict.PASS
        reasons = _dedupe_reasons(
            [
                "All required label fields verified against OCR text with sufficient confidence.",
                (
                    f"Medicine expiry date ({expiry_eval.parsed_expiry_date}) satisfies the "
                    f"{expiry_eval.min_shelf_life_months}-month minimum shelf-life requirement."
                ),
            ]
        )
    else:
        verdict = Verdict.WARN
        reasons = _dedupe_reasons([*warn_reasons, *quality_report.warnings])
        if not reasons:
            reasons = ["Manual review recommended based on OCR verification heuristics."]

    suggested_fields = _build_label_suggestions(ocr_text, lines, catalog)

    logger.debug(
        "Label OCR check completed: verdict=%s expiry_status=%s confidence=%.3f processing_time_ms=%d",
        verdict.value,
        expiry_eval.status.value,
        confidence,
        proc_ms,
    )

    return OCRCheckResponse(
        check_type="label",
        verdict=verdict,
        ocr_available=True,
        confidence=confidence,
        advisory_notice=ADVISORY_NOTICE,
        fields=all_fields,
        expiry_evaluation=expiry_eval,
        prescription_validity=None,
        image_quality=quality_report,
        suggested_fields=suggested_fields,
        reasons=reasons,
        processing_time_ms=proc_ms,
        timestamp=_utc_timestamp(),
    )


def extract_prescription_suggestions(
    ocr_result: OCRResult,
    quality: QualityResult,
    settings: Settings,
    catalog: MedicineCatalog | None = None,
    processing_time_ms: int = 0,
) -> PrescriptionExtractResponse:
    """Extract pre-fill field suggestions from a prescription image without verdict scoring."""
    quality_report = _build_quality_report(quality)
    confidence = _clamp_confidence(ocr_result.confidence)
    proc_ms = max(0, int(processing_time_ms))

    if not _has_readable_text(ocr_result.text):
        reasons = _dedupe_reasons([_NO_TEXT_REASON, *quality_report.warnings])
        logger.debug(
            "Prescription extract completed: ocr_available=False processing_time_ms=%d",
            proc_ms,
        )
        return PrescriptionExtractResponse(
            ocr_available=False,
            confidence=0.0,
            advisory_notice=ADVISORY_NOTICE,
            suggested_fields={},
            image_quality=quality_report,
            reasons=reasons,
            processing_time_ms=proc_ms,
            timestamp=_utc_timestamp(),
        )

    ocr_text = ocr_result.text
    lines = list(ocr_result.lines) if ocr_result.lines else ocr_text.splitlines()
    suggested_fields = _build_prescription_suggestions(ocr_text, lines, catalog)

    reasons: list[str] = []
    if suggested_fields:
        extracted_names = ", ".join(sorted(suggested_fields.keys()))
        reasons.append(f"Extracted suggested prescription fields: {extracted_names}.")
    else:
        reasons.append(
            "Readable text detected, but no structured prescription fields could be extracted."
        )

    if confidence < settings.ocr_confidence_threshold:
        reasons.append(
            f"Overall OCR confidence ({confidence:.2f}) is below threshold "
            f"({settings.ocr_confidence_threshold:.2f}); please review suggested values carefully."
        )
    if quality_report.warnings:
        reasons.extend(quality_report.warnings)

    logger.debug(
        "Prescription extract completed: fields_extracted=%d confidence=%.3f processing_time_ms=%d",
        len(suggested_fields),
        confidence,
        proc_ms,
    )

    return PrescriptionExtractResponse(
        ocr_available=True,
        confidence=confidence,
        advisory_notice=ADVISORY_NOTICE,
        suggested_fields=suggested_fields,
        image_quality=quality_report,
        reasons=_dedupe_reasons(reasons),
        processing_time_ms=proc_ms,
        timestamp=_utc_timestamp(),
    )
