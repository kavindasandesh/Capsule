"""OpenCV in-memory image preprocessing pipeline for medicine labels and prescriptions."""

from __future__ import annotations

import cv2
import numpy as np


def _normalize_min_area_angle(raw_angle: float) -> float:
    """Normalize cv2.minAreaRect angle into [-45.0, 45.0] across OpenCV versions."""
    if raw_angle < -45.0:
        return raw_angle + 90.0
    if raw_angle > 45.0:
        return raw_angle - 90.0
    return raw_angle


def deskew_image(gray: np.ndarray, max_angle: float = 15.0) -> np.ndarray:
    """Estimate document/label skew and rotate back only when skew is significant.

    Uses ``cv2.minAreaRect`` over merged text-line contours (with a fallback to all
    foreground pixels) so uneven line lengths on straight prescriptions do not cause
    spurious rotations. Rotates only when ``0.5 < abs(angle) <= max_angle``.
    """
    if gray is None or gray.size == 0:
        return gray

    work = cv2.cvtColor(gray, cv2.COLOR_BGR2GRAY) if gray.ndim == 3 else gray
    height, width = work.shape[:2]
    if height < 20 or width < 20:
        return work

    # Ensure dark text becomes bright foreground for Otsu thresholding.
    blurred = cv2.GaussianBlur(work, (3, 3), 0)
    if float(np.mean(work)) >= 127.0:
        _, binary = cv2.threshold(
            blurred, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU
        )
    else:
        _, binary = cv2.threshold(
            blurred, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU
        )

    if int(cv2.countNonZero(binary)) < 100:
        return work

    # Merge nearby characters horizontally into text-line components.
    kernel_w = max(15, min(45, width // 35))
    kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (kernel_w, 3))
    merged = cv2.dilate(binary, kernel, iterations=1)

    contours, _ = cv2.findContours(merged, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    line_angles: list[float] = []
    min_line_area = max(150.0, float(width * height) * 0.0005)

    for contour in contours:
        if cv2.contourArea(contour) < min_line_area:
            continue
        rect = cv2.minAreaRect(contour)
        (_, _), (rw, rh), raw_angle = rect
        long_side = max(rw, rh)
        short_side = max(1.0, min(rw, rh))
        if (long_side / short_side) < 2.2:
            continue
        angle = _normalize_min_area_angle(float(raw_angle))
        if abs(angle) <= max_angle:
            line_angles.append(angle)

    if line_angles:
        estimated_angle = float(np.median(line_angles))
    else:
        ys, xs = np.where(binary > 0)
        if xs.size < 100:
            return work
        coords = np.column_stack((xs, ys)).astype(np.float32)
        rect = cv2.minAreaRect(coords)
        (_, _), (rw, rh), raw_angle = rect
        long_side = max(rw, rh)
        short_side = max(1.0, min(rw, rh))
        if (long_side / short_side) < 1.5:
            return work
        estimated_angle = _normalize_min_area_angle(float(raw_angle))

    if not (0.5 < abs(estimated_angle) <= max_angle):
        return work

    center = (width / 2.0, height / 2.0)
    rotation_matrix = cv2.getRotationMatrix2D(center, estimated_angle, 1.0)
    return cv2.warpAffine(
        work,
        rotation_matrix,
        (width, height),
        flags=cv2.INTER_CUBIC,
        borderMode=cv2.BORDER_REPLICATE,
    )


def upscale_if_needed(
    image: np.ndarray,
    min_height: int = 1000,
    max_dim: int = 2400,
) -> np.ndarray:
    """Upscale small images for OCR legibility and cap oversized images for latency."""
    if image is None or image.size == 0:
        return image

    height, width = image.shape[:2]
    if height <= 0 or width <= 0:
        return image

    largest_dim = max(height, width)
    if largest_dim > max_dim:
        scale = max_dim / float(largest_dim)
        new_w = max(1, int(round(width * scale)))
        new_h = max(1, int(round(height * scale)))
        return cv2.resize(image, (new_w, new_h), interpolation=cv2.INTER_AREA)

    if height < min_height:
        scale = min(min_height / float(height), max_dim / float(largest_dim))
        if scale > 1.01:
            new_w = max(1, int(round(width * scale)))
            new_h = max(1, int(round(height * scale)))
            return cv2.resize(image, (new_w, new_h), interpolation=cv2.INTER_CUBIC)

    return image


def preprocess_variants(image: np.ndarray) -> dict[str, np.ndarray]:
    """Generate ordered in-memory grayscale and thresholded variants for OCR.

    Variant order:
      1. ``clean_gray``: upscaled grayscale + mild bilateral denoise + deskew
      2. ``clahe``: CLAHE contrast enhancement on deskewed grayscale
      3. ``otsu_thresh``: Otsu binarization after mild Gaussian blur
      4. ``adaptive_thresh``: adaptive Gaussian thresholding for uneven lighting
    """
    if image is None or image.size == 0:
        raise ValueError("Cannot preprocess an empty image.")

    resized = upscale_if_needed(image)
    gray = cv2.cvtColor(resized, cv2.COLOR_BGR2GRAY) if resized.ndim == 3 else resized.copy()

    # Mild edge-preserving denoising before deskewing keeps thin glyphs intact.
    denoised = cv2.bilateralFilter(gray, d=5, sigmaColor=40, sigmaSpace=40)
    clean_gray = deskew_image(denoised)

    clahe_op = cv2.createCLAHE(clipLimit=2.0, tileGridSize=(8, 8))
    clahe = clahe_op.apply(clean_gray)

    otsu_blur = cv2.GaussianBlur(clean_gray, (3, 3), 0)
    _, otsu_thresh = cv2.threshold(
        otsu_blur, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU
    )

    adaptive_blur = cv2.GaussianBlur(clahe, (3, 3), 0)
    adaptive_thresh = cv2.adaptiveThreshold(
        adaptive_blur,
        255,
        cv2.ADAPTIVE_THRESH_GAUSSIAN_C,
        cv2.THRESH_BINARY,
        blockSize=31,
        C=11,
    )

    return {
        "clean_gray": clean_gray,
        "clahe": clahe,
        "otsu_thresh": otsu_thresh,
        "adaptive_thresh": adaptive_thresh,
    }
