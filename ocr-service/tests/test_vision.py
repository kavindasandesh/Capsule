"""Unit tests for image validation, preprocessing, OCR engine helpers, and catalog lookup."""

from __future__ import annotations

import cv2
import numpy as np
import pytest

from app.core.catalog import MedicineCatalog, get_medicine_catalog
from app.core.config import Settings
from app.vision.engine import (
    OCRResult,
    OCRToken,
    RapidOCREngine,
    TesseractOCREngine,
    _compute_weighted_confidence,
    _group_boxes_into_lines,
    _score_result,
    get_ocr_engine,
)
from app.vision.preprocess import deskew_image, preprocess_variants, upscale_if_needed
from app.vision.quality import (
    ImageValidationError,
    detect_image_format,
    validate_and_decode_image,
)
from tests.conftest import make_image_bytes


class TestImageFormatAndQuality:
    def test_detect_image_format_magic_bytes(self) -> None:
        png = make_image_bytes(fmt="PNG")
        jpg = make_image_bytes(fmt="JPEG")
        assert detect_image_format(png) == "PNG"
        assert detect_image_format(jpg) == "JPEG"
        assert detect_image_format(b"%PDF-1.7\n...") is None
        assert detect_image_format(b"GIF89a...") is None
        assert detect_image_format(b"") is None

    def test_validate_and_decode_valid_png_and_jpeg(self, test_settings: Settings) -> None:
        png_bytes = make_image_bytes(width=800, height=500, fmt="PNG")
        arr, quality = validate_and_decode_image(png_bytes, test_settings)
        assert arr.shape == (500, 800, 3)
        assert quality.format == "PNG"
        assert quality.width == 800
        assert quality.height == 500
        assert quality.is_low_resolution is False
        assert quality.is_blurry is False

        jpg_bytes = make_image_bytes(width=640, height=480, fmt="JPEG")
        arr2, quality2 = validate_and_decode_image(jpg_bytes, test_settings)
        assert arr2.shape == (480, 640, 3)
        assert quality2.format == "JPEG"

    def test_empty_image_raises_400(self, test_settings: Settings) -> None:
        with pytest.raises(ImageValidationError) as exc_info:
            validate_and_decode_image(b"", test_settings)
        assert exc_info.value.code == "EMPTY_IMAGE"
        assert exc_info.value.status_code == 400

    def test_oversized_image_raises_413(self, test_settings: Settings) -> None:
        oversized = b"\x89PNG\r\n\x1a\n" + (b"\x00" * (test_settings.max_image_size_mb * 1024 * 1024 + 10))
        with pytest.raises(ImageValidationError) as exc_info:
            validate_and_decode_image(oversized, test_settings)
        assert exc_info.value.code == "IMAGE_TOO_LARGE"
        assert exc_info.value.status_code == 413

    def test_unsupported_media_type_raises_415(self, test_settings: Settings) -> None:
        with pytest.raises(ImageValidationError) as exc_info:
            validate_and_decode_image(b"%PDF-1.4 fake document content", test_settings)
        assert exc_info.value.code == "UNSUPPORTED_MEDIA_TYPE"
        assert exc_info.value.status_code == 415

    def test_corrupted_png_raises_400(self, test_settings: Settings) -> None:
        corrupted = b"\x89PNG\r\n\x1a\n" + b"corrupted-not-real-png-chunks"
        with pytest.raises(ImageValidationError) as exc_info:
            validate_and_decode_image(corrupted, test_settings)
        assert exc_info.value.code == "INVALID_IMAGE"
        assert exc_info.value.status_code == 400

    def test_blurry_and_low_resolution_warnings(self, test_settings: Settings) -> None:
        blurry_small = make_image_bytes(
            width=220,
            height=150,
            text_lines=["Imatinib 400 mg"],
            blur_radius=8.0,
        )
        _, quality = validate_and_decode_image(blurry_small, test_settings)
        assert quality.is_low_resolution is True
        assert quality.is_blurry is True
        assert any("Low image resolution" in w for w in quality.warnings)
        assert any("blurry" in w.lower() for w in quality.warnings)

    def test_dark_and_overexposed_warnings(self, test_settings: Settings) -> None:
        dark = make_image_bytes(width=500, height=300, bg=(15, 15, 15))
        _, q_dark = validate_and_decode_image(dark, test_settings)
        assert any("too dark" in w.lower() for w in q_dark.warnings)

        bright = make_image_bytes(width=500, height=300, bg=(254, 254, 254), text_lines=["."])
        _, q_bright = validate_and_decode_image(bright, test_settings)
        assert any("overexposed" in w.lower() for w in q_bright.warnings)


class TestPreprocessing:
    def test_upscale_and_downscale_bounds(self) -> None:
        small = np.full((400, 600, 3), 255, dtype=np.uint8)
        up = upscale_if_needed(small, min_height=1000, max_dim=2400)
        assert up.shape[0] >= 1000
        assert max(up.shape[:2]) <= 2400

        huge = np.full((3000, 4000, 3), 255, dtype=np.uint8)
        down = upscale_if_needed(huge, min_height=1000, max_dim=2400)
        assert max(down.shape[:2]) == 2400

    def test_deskew_image_handles_rotated_and_tiny_inputs(self) -> None:
        # Synthetic canvas with slightly tilted horizontal bars
        canvas = np.full((400, 700), 255, dtype=np.uint8)
        for y in (100, 180, 260):
            cv2.rectangle(canvas, (80, y), (620, y + 18), 0, -1)
        rot_mat = cv2.getRotationMatrix2D((350, 200), 4.0, 1.0)
        tilted = cv2.warpAffine(canvas, rot_mat, (700, 400), borderValue=255)
        deskewed = deskew_image(tilted)
        assert deskewed.shape == tilted.shape

        tiny = np.full((10, 10), 255, dtype=np.uint8)
        assert deskew_image(tiny).shape == (10, 10)

    def test_preprocess_variants_returns_all_four_variants(self) -> None:
        png = make_image_bytes(width=600, height=400, text_lines=["Imatinib 400 mg Tablet"])
        img = cv2.imdecode(np.frombuffer(png, dtype=np.uint8), cv2.IMREAD_COLOR)
        variants = preprocess_variants(img)
        assert list(variants.keys()) == ["clean_gray", "clahe", "otsu_thresh", "adaptive_thresh"]
        for arr in variants.values():
            assert arr.ndim == 2
            assert arr.shape[0] >= 1000

    def test_preprocess_empty_raises_value_error(self) -> None:
        with pytest.raises(ValueError):
            preprocess_variants(np.array([], dtype=np.uint8))


class TestCatalogAndEngineHelpers:
    def test_catalog_loads_and_matches_generics_and_brands(self) -> None:
        cat = get_medicine_catalog()
        assert isinstance(cat, MedicineCatalog)
        assert len(cat.entries) >= 80
        assert len(cat.all_generic_names()) >= 80
        assert len(cat.all_brand_names()) >= 50

        assert cat.lookup_brand_to_generic("Glivec") == "Imatinib mesylate"
        assert cat.lookup_brand_to_generic("farxiga") == "Dapagliflozin"
        assert cat.lookup_brand_to_generic("UnknownBrandXYZ") is None
        assert cat.lookup_brand_to_generic("") is None

        entry, score = cat.match_medicine_name("Imatinib mesylate")
        assert entry is not None and entry.generic_name == "Imatinib mesylate"
        assert score == 1.0

        fuzzy_entry, fuzzy_score = cat.match_medicine_name("Imatnib mesylte", threshold=0.75)
        assert fuzzy_entry is not None and fuzzy_entry.generic_name == "Imatinib mesylate"
        assert fuzzy_score >= 0.75

        missing_entry, missing_score = cat.match_medicine_name("Zzqwertyuiop", threshold=0.80)
        assert missing_entry is None and missing_score == 0.0

    def test_ocr_scoring_and_line_grouping_helpers(self) -> None:
        tokens = [
            OCRToken(text="400", confidence=0.95, bbox=(180, 100, 45, 22)),
            OCRToken(text="Imatinib", confidence=0.90, bbox=(20, 102, 120, 22)),
            OCRToken(text="mg", confidence=0.85, bbox=(235, 100, 35, 22)),
            OCRToken(text="EXP", confidence=0.92, bbox=(20, 200, 50, 22)),
            OCRToken(text="03/2028", confidence=0.98, bbox=(85, 200, 90, 22)),
        ]
        lines = _group_boxes_into_lines(tokens)
        assert lines == ["Imatinib 400 mg", "EXP 03/2028"]
        conf = _compute_weighted_confidence(tokens)
        assert 0.85 <= conf <= 0.98
        res = OCRResult(text="\n".join(lines), lines=lines, tokens=tokens, confidence=conf)
        assert _score_result(res) > 0.0
        assert _score_result(OCRResult(text="")) == 0.0
        assert _compute_weighted_confidence([]) == 0.0

    def test_get_ocr_engine_selection_modes(self) -> None:
        s_rapid = Settings(ocr_engine="rapidocr")
        eng_rapid = get_ocr_engine(s_rapid)
        assert isinstance(eng_rapid, RapidOCREngine)
        assert eng_rapid.name == "rapidocr"

        s_tess = Settings(ocr_engine="tesseract")
        eng_tess = get_ocr_engine(s_tess)
        assert isinstance(eng_tess, TesseractOCREngine)
        assert eng_tess.name == "tesseract"

        s_auto = Settings(ocr_engine="auto")
        eng_auto = get_ocr_engine(s_auto)
        assert eng_auto.name in ("tesseract", "rapidocr")
