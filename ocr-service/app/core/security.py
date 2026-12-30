"""API key authentication and privacy-safe logging utilities."""

from __future__ import annotations

import hmac
import logging

from fastapi import Depends, Header

from app.core.config import Settings, get_settings
from app.core.errors import APIError

audit_logger = logging.getLogger("capsule_ocr.audit")


def verify_api_key(
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
    settings: Settings = Depends(get_settings),
) -> None:
    """Validate the internal service ``X-API-Key`` header using constant-time comparison."""
    if not settings.require_api_key:
        return

    if not x_api_key or not hmac.compare_digest(x_api_key, settings.api_key):
        raise APIError(
            code="UNAUTHORIZED",
            message="Invalid or missing API key.",
            status_code=401,
        )


def configure_logging(level: int = logging.INFO) -> None:
    """Configure concise, privacy-safe application logging.

    Only operational metadata (endpoint, status_code, verdict, confidence,
    processing_time_ms) is emitted by CAPSULE OCR loggers. Patient names,
    doctor names, uploaded images, and raw OCR text are never logged.
    """
    root_logger = logging.getLogger("capsule_ocr")
    root_logger.setLevel(level)
    if not root_logger.handlers:
        handler = logging.StreamHandler()
        formatter = logging.Formatter(
            fmt="%(asctime)s %(levelname)s %(name)s %(message)s",
            datefmt="%Y-%m-%dT%H:%M:%SZ",
        )
        handler.setFormatter(formatter)
        root_logger.addHandler(handler)

    # Keep third-party OCR runtime logs quiet so no OCR strings leak to stdout/stderr.
    for noisy_logger in ("RapidOCR", "rapidocr", "rapidocr_onnxruntime", "onnxruntime"):
        logging.getLogger(noisy_logger).setLevel(logging.ERROR)


def log_ocr_event(
    *,
    endpoint: str,
    status_code: int,
    verdict: str | None,
    ocr_available: bool,
    confidence: float,
    processing_time_ms: int,
) -> None:
    """Emit a strictly non-PII operational log entry for an OCR request."""
    audit_logger.info(
        "endpoint=%s status_code=%d verdict=%s ocr_available=%s confidence=%.4f processing_time_ms=%d",
        endpoint,
        status_code,
        verdict or "N/A",
        ocr_available,
        round(max(0.0, min(1.0, float(confidence))), 4),
        max(0, int(processing_time_ms)),
    )
