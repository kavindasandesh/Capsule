"""In-memory image validation, preprocessing, and self-hosted OCR engines."""

from app.vision.engine import (
    OCREngine,
    OCRResult,
    OCRToken,
    RapidOCREngine,
    TesseractOCREngine,
    get_ocr_engine,
)
from app.vision.preprocess import deskew_image, preprocess_variants, upscale_if_needed
from app.vision.quality import (
    ImageValidationError,
    QualityResult,
    detect_image_format,
    validate_and_decode_image,
)

__all__ = [
    "ImageValidationError",
    "OCREngine",
    "OCRResult",
    "OCRToken",
    "QualityResult",
    "RapidOCREngine",
    "TesseractOCREngine",
    "deskew_image",
    "detect_image_format",
    "get_ocr_engine",
    "preprocess_variants",
    "upscale_if_needed",
    "validate_and_decode_image",
]
