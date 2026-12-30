"""In-memory image validation, format inspection, and quality diagnostics."""

from __future__ import annotations

from dataclasses import dataclass, field

import cv2
import numpy as np

from app.core.config import Settings

_JPEG_MAGIC = b"\xff\xd8\xff"
_PNG_MAGIC = b"\x89PNG\r\n\x1a\n"
_MIN_BRIGHTNESS = 40.0
_MAX_BRIGHTNESS = 245.0


class ImageValidationError(Exception):
    """Raised when uploaded image bytes fail format, size, or decode validation."""

    def __init__(self, code: str, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code


@dataclass
class QualityResult:
    """Quality diagnostics computed from an in-memory decoded image."""

    width: int
    height: int
    format: str
    size_bytes: int
    blur_score: float
    brightness: float
    is_blurry: bool
    is_low_resolution: bool
    warnings: list[str] = field(default_factory=list)


def detect_image_format(image_bytes: bytes) -> str | None:
    """Detect supported image format strictly from leading magic bytes."""
    if not image_bytes:
        return None
    if image_bytes.startswith(_JPEG_MAGIC):
        return "JPEG"
    if image_bytes.startswith(_PNG_MAGIC):
        return "PNG"
    return None


def validate_and_decode_image(
    image_bytes: bytes,
    settings: Settings,
) -> tuple[np.ndarray, QualityResult]:
    """Validate uploaded bytes and decode into a BGR numpy array strictly in memory.

    Never writes image bytes or intermediate artifacts to disk.
    """
    if not image_bytes:
        raise ImageValidationError(
            code="EMPTY_IMAGE",
            message="Uploaded image is empty.",
            status_code=400,
        )

    size_bytes = len(image_bytes)
    max_bytes = settings.max_image_size_mb * 1024 * 1024
    if size_bytes > max_bytes:
        raise ImageValidationError(
            code="IMAGE_TOO_LARGE",
            message=(
                f"Uploaded image exceeds the maximum allowed size of "
                f"{settings.max_image_size_mb} MB."
            ),
            status_code=413,
        )

    image_format = detect_image_format(image_bytes)
    if image_format is None:
        raise ImageValidationError(
            code="UNSUPPORTED_MEDIA_TYPE",
            message="Only JPEG and PNG images are supported.",
            status_code=415,
        )

    buffer = np.frombuffer(image_bytes, dtype=np.uint8)
    decoded = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
    if decoded is None or decoded.size == 0:
        raise ImageValidationError(
            code="INVALID_IMAGE",
            message="Image could not be decoded.",
            status_code=400,
        )

    height, width = decoded.shape[:2]
    gray = cv2.cvtColor(decoded, cv2.COLOR_BGR2GRAY)

    blur_score = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    brightness = float(np.mean(gray))

    is_blurry = blur_score < settings.blur_laplacian_threshold
    is_low_resolution = (
        width < settings.min_image_width or height < settings.min_image_height
    )

    warnings: list[str] = []
    if is_low_resolution:
        warnings.append(
            f"Low image resolution ({width}x{height}); recommended minimum is "
            f"{settings.min_image_width}x{settings.min_image_height}."
        )
    if is_blurry:
        warnings.append(
            f"Image appears blurry (sharpness {blur_score:.1f} < "
            f"{settings.blur_laplacian_threshold:.1f}); retake a sharper photo if extraction fails."
        )
    if brightness < _MIN_BRIGHTNESS:
        warnings.append(
            f"Image is too dark (brightness {brightness:.1f}); retake in brighter lighting."
        )
    elif brightness > _MAX_BRIGHTNESS:
        warnings.append(
            f"Image is overexposed (brightness {brightness:.1f}); avoid direct glare or flash."
        )

    quality = QualityResult(
        width=width,
        height=height,
        format=image_format,
        size_bytes=size_bytes,
        blur_score=round(blur_score, 2),
        brightness=round(brightness, 2),
        is_blurry=is_blurry,
        is_low_resolution=is_low_resolution,
        warnings=warnings,
    )
    return decoded, quality
