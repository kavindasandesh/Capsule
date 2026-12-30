"""FastAPI routes for health checks, prescription/label OCR verification, and pre-fill extraction."""

from __future__ import annotations

import json
import time
from typing import Any

from fastapi import APIRouter, Depends, File, Form, UploadFile
from pydantic import ValidationError
from starlette.concurrency import run_in_threadpool

from app.core.catalog import MedicineCatalog, get_medicine_catalog
from app.core.config import Settings, get_settings
from app.core.errors import APIError, utc_now_iso
from app.core.security import log_ocr_event, verify_api_key
from app.matching.verdict import (
    evaluate_label_check,
    evaluate_prescription_check,
    extract_prescription_suggestions,
)
from app.models.schemas import (
    ADVISORY_NOTICE,
    ExpiryEvaluation,
    ExpiryStatus,
    FieldMatchStatus,
    FieldResult,
    HealthResponse,
    ImageQualityReport,
    LabelDetails,
    OCRCheckResponse,
    PrescriptionDetails,
    PrescriptionExtractResponse,
    PrescriptionValidityEvaluation,
    PrescriptionValidityStatus,
    Verdict,
)
from app.vision.engine import OCREngine, get_ocr_engine
from app.vision.quality import ImageValidationError, QualityResult, validate_and_decode_image

router = APIRouter()

_ENGINE_UNAVAILABLE_REASON = (
    "OCR engine unavailable; route submission to manual review."
)


def get_engine_dep(settings: Settings = Depends(get_settings)) -> OCREngine:
    """Dependency providing the configured self-hosted OCR engine."""
    return get_ocr_engine(settings)


def get_catalog_dep(settings: Settings = Depends(get_settings)) -> MedicineCatalog:
    """Dependency providing the rare medicines reference catalog."""
    return get_medicine_catalog(settings.catalog_path)


async def _read_upload_in_memory(image: UploadFile, settings: Settings) -> bytes:
    """Read uploaded file bytes strictly into RAM with an upper bound before decoding."""
    max_bytes = settings.max_image_size_mb * 1024 * 1024
    try:
        data = await image.read(max_bytes + 1)
    finally:
        await image.close()
    if len(data) > max_bytes:
        raise ImageValidationError(
            code="IMAGE_TOO_LARGE",
            message=(
                f"Uploaded image exceeds the maximum allowed size of "
                f"{settings.max_image_size_mb} MB."
            ),
            status_code=413,
        )
    return data


def _build_unavailable_prescription_response(
    *,
    parsed_details: PrescriptionDetails,
    quality: QualityResult,
    settings: Settings,
    elapsed_ms: int,
) -> OCRCheckResponse:
    quality_report = _quality_to_report(quality)
    return OCRCheckResponse(
        check_type="prescription",
        verdict=Verdict.WARN,
        ocr_available=False,
        confidence=0.0,
        advisory_notice=ADVISORY_NOTICE,
        fields=[
            _unavailable_field("generic_name", parsed_details.generic_name),
            _unavailable_field("strength", parsed_details.strength),
            _unavailable_field("dosage_form", parsed_details.dosage_form),
            _unavailable_field(
                "quantity",
                str(parsed_details.quantity) if parsed_details.quantity is not None else None,
            ),
            _unavailable_field("prescription_date", parsed_details.prescription_date),
            _unavailable_field("doctor_name", parsed_details.doctor_name),
            _unavailable_field(
                "doctor_registration_number",
                parsed_details.doctor_registration_number,
            ),
        ],
        expiry_evaluation=None,
        prescription_validity=PrescriptionValidityEvaluation(
            status=PrescriptionValidityStatus.NOT_FOUND,
            validity_period_days=settings.prescription_validity_days,
        ),
        image_quality=quality_report,
        suggested_fields={},
        reasons=_dedupe_list([_ENGINE_UNAVAILABLE_REASON, *quality_report.warnings]),
        processing_time_ms=elapsed_ms,
        timestamp=utc_now_iso(),
    )


def _build_unavailable_label_response(
    *,
    parsed_details: LabelDetails,
    quality: QualityResult,
    settings: Settings,
    elapsed_ms: int,
) -> OCRCheckResponse:
    quality_report = _quality_to_report(quality)
    return OCRCheckResponse(
        check_type="label",
        verdict=Verdict.WARN,
        ocr_available=False,
        confidence=0.0,
        advisory_notice=ADVISORY_NOTICE,
        fields=[
            _unavailable_field("medicine_name", parsed_details.medicine_name),
            _unavailable_field("brand", parsed_details.brand),
            _unavailable_field("strength", parsed_details.strength),
            _unavailable_field("dosage_form", parsed_details.dosage_form),
            _unavailable_field("batch_number", parsed_details.batch_number),
            _unavailable_field("expiry_date", parsed_details.expiry_date),
        ],
        expiry_evaluation=ExpiryEvaluation(
            status=ExpiryStatus.NOT_FOUND,
            min_shelf_life_months=settings.min_shelf_life_months,
        ),
        prescription_validity=None,
        image_quality=quality_report,
        suggested_fields={},
        reasons=_dedupe_list([_ENGINE_UNAVAILABLE_REASON, *quality_report.warnings]),
        processing_time_ms=elapsed_ms,
        timestamp=utc_now_iso(),
    )


def _build_unavailable_extract_response(
    *,
    quality: QualityResult,
    elapsed_ms: int,
) -> PrescriptionExtractResponse:
    quality_report = _quality_to_report(quality)
    return PrescriptionExtractResponse(
        ocr_available=False,
        confidence=0.0,
        advisory_notice=ADVISORY_NOTICE,
        suggested_fields={},
        image_quality=quality_report,
        reasons=_dedupe_list([_ENGINE_UNAVAILABLE_REASON, *quality_report.warnings]),
        processing_time_ms=elapsed_ms,
        timestamp=utc_now_iso(),
    )


def _format_pydantic_error(exc: ValidationError) -> str:
    parts: list[str] = []
    for err in exc.errors():
        loc = ".".join(str(seg) for seg in err.get("loc", ()))
        msg = str(err.get("msg", "Invalid field"))
        parts.append(f"{loc}: {msg}" if loc else msg)
    return "; ".join(parts) if parts else "Invalid form details."


def _merge_details_payload(
    raw_details: str | None,
    individual_fields: dict[str, Any],
) -> dict[str, Any]:
    payload: dict[str, Any] = {}
    if raw_details is not None and raw_details.strip():
        try:
            parsed = json.loads(raw_details)
        except json.JSONDecodeError as exc:
            raise APIError(
                code="INVALID_DETAILS",
                message="The 'details' form field must contain valid JSON.",
                status_code=422,
            ) from exc
        if not isinstance(parsed, dict):
            raise APIError(
                code="INVALID_DETAILS",
                message="The 'details' JSON payload must be an object.",
                status_code=422,
            )
        payload.update(parsed)

    for key, value in individual_fields.items():
        if value is not None:
            if isinstance(value, str) and not value.strip():
                continue
            payload.setdefault(key, value)

    return payload


def _parse_prescription_details(
    *,
    details: str | None,
    generic_name: str | None,
    strength: str | None,
    dosage_form: str | None,
    quantity: int | None,
    prescription_date: str | None,
    doctor_name: str | None,
    doctor_registration_number: str | None,
) -> PrescriptionDetails:
    payload = _merge_details_payload(
        details,
        {
            "generic_name": generic_name,
            "strength": strength,
            "dosage_form": dosage_form,
            "quantity": quantity,
            "prescription_date": prescription_date,
            "doctor_name": doctor_name,
            "doctor_registration_number": doctor_registration_number,
        },
    )
    try:
        return PrescriptionDetails.model_validate(payload)
    except ValidationError as exc:
        raise APIError(
            code="INVALID_DETAILS",
            message=_format_pydantic_error(exc),
            status_code=422,
        ) from exc


def _parse_label_details(
    *,
    details: str | None,
    medicine_name: str | None,
    brand: str | None,
    strength: str | None,
    dosage_form: str | None,
    batch_number: str | None,
    expiry_date: str | None,
) -> LabelDetails:
    payload = _merge_details_payload(
        details,
        {
            "medicine_name": medicine_name,
            "brand": brand,
            "strength": strength,
            "dosage_form": dosage_form,
            "batch_number": batch_number,
            "expiry_date": expiry_date,
        },
    )
    try:
        return LabelDetails.model_validate(payload)
    except ValidationError as exc:
        raise APIError(
            code="INVALID_DETAILS",
            message=_format_pydantic_error(exc),
            status_code=422,
        ) from exc


def _quality_to_report(quality: QualityResult) -> ImageQualityReport:
    return ImageQualityReport(
        width=quality.width,
        height=quality.height,
        format=quality.format,
        blur_score=round(float(quality.blur_score), 4),
        is_blurry=bool(quality.is_blurry),
        is_low_resolution=bool(quality.is_low_resolution),
        warnings=list(quality.warnings),
    )


def _unavailable_field(field: str, entered: str | None) -> FieldResult:
    if entered is None:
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
        entered_value=entered,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note=_ENGINE_UNAVAILABLE_REASON,
    )


def _elapsed_ms(start_perf: float) -> int:
    return max(0, int(round((time.perf_counter() - start_perf) * 1000)))


def _dedupe_list(items: list[str]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for item in items:
        if item and item not in seen:
            seen.add(item)
            out.append(item)
    return out


@router.get(
    "/health",
    response_model=HealthResponse,
    tags=["Health"],
    summary="Service health and OCR runtime status",
)
async def health_check(
    settings: Settings = Depends(get_settings),
    engine: OCREngine = Depends(get_engine_dep),
    catalog: MedicineCatalog = Depends(get_catalog_dep),
) -> HealthResponse:
    """Return service liveness, OCR engine availability, and reference catalog size."""
    engine_available = bool(engine.is_available())
    return HealthResponse(
        status="ok" if engine_available else "degraded",
        service=settings.service_name,
        version=settings.service_version,
        ocr_engine=engine.name,
        ocr_engine_available=engine_available,
        catalog_size=len(catalog.entries),
        timestamp=utc_now_iso(),
    )


@router.post(
    "/ocr/prescription-check",
    response_model=OCRCheckResponse,
    tags=["OCR Verification"],
    summary="Verify a prescription image against patient-entered details",
    dependencies=[Depends(verify_api_key)],
)
async def prescription_check(
    image: UploadFile = File(..., description="Prescription photo/scan (JPEG or PNG, max 5 MB)."),
    details: str | None = Form(
        default=None,
        description="JSON string matching PrescriptionDetails schema.",
    ),
    generic_name: str | None = Form(default=None),
    strength: str | None = Form(default=None),
    dosage_form: str | None = Form(default=None),
    quantity: int | None = Form(default=None),
    prescription_date: str | None = Form(default=None),
    doctor_name: str | None = Form(default=None),
    doctor_registration_number: str | None = Form(default=None),
    settings: Settings = Depends(get_settings),
    engine: OCREngine = Depends(get_engine_dep),
    catalog: MedicineCatalog = Depends(get_catalog_dep),
) -> OCRCheckResponse:
    """Run strictly in-memory OCR on a prescription image and compare with form details."""
    start = time.perf_counter()

    parsed_details = _parse_prescription_details(
        details=details,
        generic_name=generic_name,
        strength=strength,
        dosage_form=dosage_form,
        quantity=quantity,
        prescription_date=prescription_date,
        doctor_name=doctor_name,
        doctor_registration_number=doctor_registration_number,
    )

    image_bytes = await _read_upload_in_memory(image, settings)
    img_array, quality = validate_and_decode_image(image_bytes, settings)

    ocr_result = None
    if engine.is_available():
        try:
            ocr_result = await run_in_threadpool(engine.extract_text, img_array)
        except RuntimeError:
            ocr_result = None

    elapsed = _elapsed_ms(start)
    if ocr_result is None:
        response = _build_unavailable_prescription_response(
            parsed_details=parsed_details,
            quality=quality,
            settings=settings,
            elapsed_ms=elapsed,
        )
    else:
        response = evaluate_prescription_check(
            ocr_result=ocr_result,
            details=parsed_details,
            quality=quality,
            settings=settings,
            catalog=catalog,
            processing_time_ms=elapsed,
        )
    log_ocr_event(
        endpoint="/ocr/prescription-check",
        status_code=200,
        verdict=response.verdict.value,
        ocr_available=response.ocr_available,
        confidence=response.confidence,
        processing_time_ms=response.processing_time_ms,
    )
    return response


@router.post(
    "/ocr/label-check",
    response_model=OCRCheckResponse,
    tags=["OCR Verification"],
    summary="Verify a medicine package/label image against donor-entered details",
    dependencies=[Depends(verify_api_key)],
)
async def label_check(
    image: UploadFile = File(..., description="Medicine package/label photo (JPEG or PNG, max 5 MB)."),
    details: str | None = Form(
        default=None,
        description="JSON string matching LabelDetails schema.",
    ),
    medicine_name: str | None = Form(default=None),
    brand: str | None = Form(default=None),
    strength: str | None = Form(default=None),
    dosage_form: str | None = Form(default=None),
    batch_number: str | None = Form(default=None),
    expiry_date: str | None = Form(default=None),
    settings: Settings = Depends(get_settings),
    engine: OCREngine = Depends(get_engine_dep),
    catalog: MedicineCatalog = Depends(get_catalog_dep),
) -> OCRCheckResponse:
    """Run strictly in-memory OCR on a medicine label image and verify against donor input."""
    start = time.perf_counter()

    parsed_details = _parse_label_details(
        details=details,
        medicine_name=medicine_name,
        brand=brand,
        strength=strength,
        dosage_form=dosage_form,
        batch_number=batch_number,
        expiry_date=expiry_date,
    )

    image_bytes = await _read_upload_in_memory(image, settings)
    img_array, quality = validate_and_decode_image(image_bytes, settings)

    ocr_result = None
    if engine.is_available():
        try:
            ocr_result = await run_in_threadpool(engine.extract_text, img_array)
        except RuntimeError:
            ocr_result = None

    elapsed = _elapsed_ms(start)
    if ocr_result is None:
        response = _build_unavailable_label_response(
            parsed_details=parsed_details,
            quality=quality,
            settings=settings,
            elapsed_ms=elapsed,
        )
    else:
        response = evaluate_label_check(
            ocr_result=ocr_result,
            details=parsed_details,
            quality=quality,
            settings=settings,
            catalog=catalog,
            processing_time_ms=elapsed,
        )
    log_ocr_event(
        endpoint="/ocr/label-check",
        status_code=200,
        verdict=response.verdict.value,
        ocr_available=response.ocr_available,
        confidence=response.confidence,
        processing_time_ms=response.processing_time_ms,
    )
    return response


@router.post(
    "/ocr/prescription-extract",
    response_model=PrescriptionExtractResponse,
    tags=["OCR Verification"],
    summary="Extract suggested prescription fields to pre-fill the request form",
    dependencies=[Depends(verify_api_key)],
)
async def prescription_extract(
    image: UploadFile = File(..., description="Prescription photo/scan (JPEG or PNG, max 5 MB)."),
    settings: Settings = Depends(get_settings),
    engine: OCREngine = Depends(get_engine_dep),
    catalog: MedicineCatalog = Depends(get_catalog_dep),
) -> PrescriptionExtractResponse:
    """Run in-memory OCR and return structured pre-fill field suggestions."""
    start = time.perf_counter()

    image_bytes = await _read_upload_in_memory(image, settings)
    img_array, quality = validate_and_decode_image(image_bytes, settings)

    ocr_result = None
    if engine.is_available():
        try:
            ocr_result = await run_in_threadpool(engine.extract_text, img_array)
        except RuntimeError:
            ocr_result = None

    elapsed = _elapsed_ms(start)
    if ocr_result is None:
        response = _build_unavailable_extract_response(
            quality=quality,
            elapsed_ms=elapsed,
        )
    else:
        response = extract_prescription_suggestions(
            ocr_result=ocr_result,
            quality=quality,
            settings=settings,
            catalog=catalog,
            processing_time_ms=elapsed,
        )
    log_ocr_event(
        endpoint="/ocr/prescription-extract",
        status_code=200,
        verdict=None,
        ocr_available=response.ocr_available,
        confidence=response.confidence,
        processing_time_ms=response.processing_time_ms,
    )
    return response
