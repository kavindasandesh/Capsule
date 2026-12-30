"""Pydantic v2 request/response schemas and enums for the CAPSULE OCR service."""

from __future__ import annotations

from enum import Enum
from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator

ADVISORY_NOTICE = (
    "Automated OCR suggestion only. Final decision must be made by a human administrator."
)


class Verdict(str, Enum):
    """Overall verification verdict returned by the OCR engine."""

    PASS = "PASS"
    WARN = "WARN"
    FAIL = "FAIL"


class FieldMatchStatus(str, Enum):
    """Per-field comparison outcome between entered details and OCR text."""

    MATCH = "MATCH"
    PARTIAL = "PARTIAL"
    MISMATCH = "MISMATCH"
    NOT_FOUND = "NOT_FOUND"
    NOT_PROVIDED = "NOT_PROVIDED"


class ExpiryStatus(str, Enum):
    """Shelf-life evaluation status for medicine label expiry dates."""

    VALID = "VALID"
    BELOW_MIN_SHELF_LIFE = "BELOW_MIN_SHELF_LIFE"
    EXPIRED = "EXPIRED"
    NOT_FOUND = "NOT_FOUND"


class PrescriptionValidityStatus(str, Enum):
    """Validity-period evaluation status for prescription dates."""

    VALID = "VALID"
    EXPIRED = "EXPIRED"
    NOT_FOUND = "NOT_FOUND"


def _strip_required(value: Any) -> Any:
    if isinstance(value, str):
        return value.strip()
    return value


def _strip_optional(value: Any) -> Any:
    if isinstance(value, str):
        cleaned = value.strip()
        return cleaned if cleaned else None
    return value


class PrescriptionDetails(BaseModel):
    """Form details submitted by a patient/requester for prescription verification."""

    generic_name: str = Field(..., min_length=1)
    strength: str = Field(..., min_length=1)
    dosage_form: str = Field(..., min_length=1)
    quantity: int | None = Field(default=None, ge=1)
    prescription_date: str | None = None
    doctor_name: str | None = None
    doctor_registration_number: str | None = None

    @field_validator("generic_name", "strength", "dosage_form", mode="before")
    @classmethod
    def _clean_required_strings(cls, value: Any) -> Any:
        return _strip_required(value)

    @field_validator(
        "prescription_date",
        "doctor_name",
        "doctor_registration_number",
        mode="before",
    )
    @classmethod
    def _clean_optional_strings(cls, value: Any) -> Any:
        return _strip_optional(value)


class LabelDetails(BaseModel):
    """Form details submitted by a donor for medicine package/label verification."""

    medicine_name: str = Field(..., min_length=1)
    brand: str | None = None
    strength: str = Field(..., min_length=1)
    dosage_form: str = Field(..., min_length=1)
    batch_number: str | None = None
    expiry_date: str | None = None

    @field_validator("medicine_name", "strength", "dosage_form", mode="before")
    @classmethod
    def _clean_required_strings(cls, value: Any) -> Any:
        return _strip_required(value)

    @field_validator("brand", "batch_number", "expiry_date", mode="before")
    @classmethod
    def _clean_optional_strings(cls, value: Any) -> Any:
        return _strip_optional(value)


class FieldResult(BaseModel):
    """Detailed verification outcome for a single form field."""

    field: str
    entered_value: str | None
    found_value: str | None
    score: float = Field(..., ge=0.0, le=1.0)
    match: bool
    status: FieldMatchStatus
    note: str | None = None


class ImageQualityReport(BaseModel):
    """Image quality metrics reported alongside OCR verification results."""

    width: int
    height: int
    format: str
    blur_score: float
    is_blurry: bool
    is_low_resolution: bool
    warnings: list[str] = Field(default_factory=list)


class ExpiryEvaluation(BaseModel):
    """Shelf-life evaluation for a medicine label expiry date."""

    status: ExpiryStatus
    parsed_expiry_date: str | None = None
    days_remaining: int | None = None
    months_remaining: float | None = None
    min_shelf_life_months: int


class PrescriptionValidityEvaluation(BaseModel):
    """Validity-period evaluation for a prescription issue date."""

    status: PrescriptionValidityStatus
    parsed_prescription_date: str | None = None
    days_old: int | None = None
    validity_period_days: int


class OCRCheckResponse(BaseModel):
    """Response payload for prescription and medicine-label OCR checks."""

    check_type: Literal["prescription", "label"]
    verdict: Verdict
    ocr_available: bool = True
    confidence: float = Field(..., ge=0.0, le=1.0)
    advisory_notice: str = ADVISORY_NOTICE
    fields: list[FieldResult]
    expiry_evaluation: ExpiryEvaluation | None = None
    prescription_validity: PrescriptionValidityEvaluation | None = None
    image_quality: ImageQualityReport
    suggested_fields: dict[str, str | int | None] = Field(default_factory=dict)
    reasons: list[str]
    processing_time_ms: int = Field(..., ge=0)
    timestamp: str


class PrescriptionExtractResponse(BaseModel):
    """Response payload for OCR-assisted prescription pre-fill extraction."""

    ocr_available: bool = True
    confidence: float = Field(..., ge=0.0, le=1.0)
    advisory_notice: str = ADVISORY_NOTICE
    suggested_fields: dict[str, str | int | None] = Field(default_factory=dict)
    image_quality: ImageQualityReport
    reasons: list[str]
    processing_time_ms: int = Field(..., ge=0)
    timestamp: str


class HealthResponse(BaseModel):
    """Health-check payload for the CAPSULE OCR microservice."""

    status: Literal["ok", "degraded"]
    service: str
    version: str
    ocr_engine: str
    ocr_engine_available: bool
    catalog_size: int
    timestamp: str


class ErrorResponse(BaseModel):
    """Standardized error payload for API error handlers."""

    code: str
    message: str
    timestamp: str
