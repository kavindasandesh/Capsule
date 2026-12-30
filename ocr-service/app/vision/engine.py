"""Self-hosted open-source OCR engine interface (Tesseract OCR & RapidOCR ONNX)."""

from __future__ import annotations

import logging
import math
import os
import shutil
import threading
from abc import ABC, abstractmethod
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import cv2
import numpy as np

from app.core.config import Settings
from app.vision.preprocess import preprocess_variants

logger = logging.getLogger(__name__)

_WINDOWS_TESSERACT_PATHS = (
    r"C:\Program Files\Tesseract-OCR\tesseract.exe",
    r"C:\Program Files (x86)\Tesseract-OCR\tesseract.exe",
)

_EARLY_STOP_CONFIDENCE = 0.82
_EARLY_STOP_MIN_TOKENS = 5

# Cache initialized RapidOCR backend so ONNX models are not reloaded per request.
_CACHED_RAPIDOCR_BACKEND: Any | None = None
_CACHED_RAPIDOCR_FLAVOR: str | None = None
_RAPIDOCR_INIT_LOCK = threading.Lock()


@dataclass
class OCRToken:
    """Single recognized word/segment with normalized confidence and bounding box."""

    text: str
    confidence: float
    bbox: tuple[int, int, int, int]


@dataclass
class OCRResult:
    """Structured output returned by an OCR engine."""

    text: str
    lines: list[str] = field(default_factory=list)
    tokens: list[OCRToken] = field(default_factory=list)
    confidence: float = 0.0
    engine_name: str = ""
    variant_used: str = ""


def _score_result(result: OCRResult) -> float:
    """Rank candidate OCR passes by confidence weighted by extracted text richness."""
    if not result.tokens:
        return 0.0
    char_count = sum(len(tok.text) for tok in result.tokens)
    if char_count <= 0:
        return 0.0
    return result.confidence * math.log1p(char_count)


def _compute_weighted_confidence(tokens: list[OCRToken]) -> float:
    """Compute character-length-weighted mean confidence clamped to [0.0, 1.0]."""
    if not tokens:
        return 0.0
    total_weight = 0
    weighted_sum = 0.0
    for tok in tokens:
        weight = max(1, len(tok.text))
        total_weight += weight
        weighted_sum += max(0.0, min(1.0, tok.confidence)) * weight
    if total_weight == 0:
        return 0.0
    return round(max(0.0, min(1.0, weighted_sum / total_weight)), 4)


def _group_boxes_into_lines(tokens: list[OCRToken]) -> list[str]:
    """Order tokens top-to-bottom and group overlapping y-bands into reading-order lines."""
    if not tokens:
        return []

    def _y_center(tok: OCRToken) -> float:
        _, y, _, h = tok.bbox
        return y + (h / 2.0)

    ordered = sorted(tokens, key=lambda t: (_y_center(t), t.bbox[0]))
    line_groups: list[list[OCRToken]] = []

    for tok in ordered:
        _, y, _, h = tok.bbox
        tok_mid = y + (h / 2.0)
        placed = False
        for group in line_groups:
            avg_mid = sum(_y_center(g) for g in group) / len(group)
            avg_h = max(10.0, sum(max(1, g.bbox[3]) for g in group) / len(group))
            if abs(tok_mid - avg_mid) <= avg_h * 0.65:
                group.append(tok)
                placed = True
                break
        if not placed:
            line_groups.append([tok])

    lines: list[str] = []
    for group in line_groups:
        group.sort(key=lambda t: t.bbox[0])
        line_text = " ".join(t.text for t in group if t.text).strip()
        if line_text:
            lines.append(line_text)
    return lines


class OCREngine(ABC):
    """Abstract interface for self-hosted OCR engines."""

    @property
    @abstractmethod
    def name(self) -> str:
        """Short identifier for this OCR engine."""

    @abstractmethod
    def is_available(self) -> bool:
        """Return True when the underlying OCR runtime is ready to execute."""

    @abstractmethod
    def extract_text(self, image: np.ndarray) -> OCRResult:
        """Run OCR over an in-memory image array and return normalized results."""


class TesseractOCREngine(OCREngine):
    """Self-hosted Tesseract OCR engine via pytesseract."""

    def __init__(
        self,
        tesseract_cmd: str | None = None,
        lang: str = "eng",
    ) -> None:
        self._configured_cmd = tesseract_cmd
        self._lang = lang or "eng"
        self._resolved_cmd = self._discover_tesseract_cmd(tesseract_cmd)

    @property
    def name(self) -> str:
        return "tesseract"

    @staticmethod
    def _discover_tesseract_cmd(configured_cmd: str | None) -> str | None:
        if configured_cmd:
            if Path(configured_cmd).is_file():
                return configured_cmd
            found = shutil.which(configured_cmd)
            if found:
                return found

        which_cmd = shutil.which("tesseract")
        if which_cmd:
            return which_cmd

        for candidate in _WINDOWS_TESSERACT_PATHS:
            if os.path.isfile(candidate):
                return candidate
        return None

    def is_available(self) -> bool:
        try:
            import pytesseract  # noqa: F401
        except ImportError:
            return False

        if not self._resolved_cmd:
            self._resolved_cmd = self._discover_tesseract_cmd(self._configured_cmd)
        if not self._resolved_cmd:
            return False
        return os.path.isfile(self._resolved_cmd) or shutil.which(self._resolved_cmd) is not None

    def _run_tesseract_pass(
        self,
        image: np.ndarray,
        variant_name: str,
        psm: int,
    ) -> OCRResult:
        import pytesseract
        from pytesseract import Output

        if self._resolved_cmd:
            pytesseract.pytesseract.tesseract_cmd = self._resolved_cmd

        config = f"--oem 3 --psm {psm}"
        data: dict[str, list[Any]] = pytesseract.image_to_data(
            image,
            lang=self._lang,
            config=config,
            output_type=Output.DICT,
        )

        texts = data.get("text", [])
        confs = data.get("conf", [])
        lefts = data.get("left", [])
        tops = data.get("top", [])
        widths = data.get("width", [])
        heights = data.get("height", [])
        blocks = data.get("block_num", [])
        pars = data.get("par_num", [])
        line_nums = data.get("line_num", [])

        tokens: list[OCRToken] = []
        grouped_lines: dict[tuple[int, int, int], list[tuple[int, str]]] = defaultdict(list)

        count = len(texts)
        for i in range(count):
            raw_text = str(texts[i]).strip()
            if not raw_text:
                continue
            try:
                raw_conf = float(confs[i])
            except (TypeError, ValueError):
                continue
            if raw_conf < 0.0:
                continue

            norm_conf = round(max(0.0, min(1.0, raw_conf / 100.0)), 4)
            x = int(lefts[i])
            y = int(tops[i])
            w = int(widths[i])
            h = int(heights[i])

            tokens.append(OCRToken(text=raw_text, confidence=norm_conf, bbox=(x, y, w, h)))
            line_key = (int(blocks[i]), int(pars[i]), int(line_nums[i]))
            grouped_lines[line_key].append((x, raw_text))

        lines: list[str] = []
        for line_key in sorted(grouped_lines.keys()):
            words = [word for _, word in sorted(grouped_lines[line_key], key=lambda item: item[0])]
            line_str = " ".join(words).strip()
            if line_str:
                lines.append(line_str)

        full_text = "\n".join(lines)
        confidence = _compute_weighted_confidence(tokens)
        return OCRResult(
            text=full_text,
            lines=lines,
            tokens=tokens,
            confidence=confidence,
            engine_name=self.name,
            variant_used=variant_name,
        )

    def extract_text(self, image: np.ndarray) -> OCRResult:
        if not self.is_available():
            raise RuntimeError("Tesseract OCR binary or pytesseract is not available.")

        variants = preprocess_variants(image)
        best_result: OCRResult | None = None
        best_score = -1.0

        for variant_name, variant_img in variants.items():
            candidate = self._run_tesseract_pass(variant_img, variant_name, psm=6)
            char_count = sum(len(tok.text) for tok in candidate.tokens)

            # Retry with alternate page segmentation modes when text is sparse.
            if len(candidate.tokens) < _EARLY_STOP_MIN_TOKENS or char_count < 20:
                for alt_psm in (3, 11):
                    alt_candidate = self._run_tesseract_pass(variant_img, variant_name, psm=alt_psm)
                    if _score_result(alt_candidate) > _score_result(candidate):
                        candidate = alt_candidate

            candidate_score = _score_result(candidate)
            if candidate_score > best_score:
                best_score = candidate_score
                best_result = candidate

            # Fast path: stop early when clean_gray produces high-confidence output.
            if (
                variant_name == "clean_gray"
                and candidate.confidence >= _EARLY_STOP_CONFIDENCE
                and len(candidate.tokens) >= _EARLY_STOP_MIN_TOKENS
            ):
                logger.debug(
                    "OCR early stop on engine=%s variant=%s tokens=%d confidence=%.3f",
                    self.name,
                    variant_name,
                    len(candidate.tokens),
                    candidate.confidence,
                )
                return candidate

        if best_result is None:
            return OCRResult(
                text="",
                lines=[],
                tokens=[],
                confidence=0.0,
                engine_name=self.name,
                variant_used="clean_gray",
            )

        logger.debug(
            "OCR completed on engine=%s variant=%s tokens=%d confidence=%.3f",
            self.name,
            best_result.variant_used,
            len(best_result.tokens),
            best_result.confidence,
        )
        return best_result


class RapidOCREngine(OCREngine):
    """Optional self-hosted open-source ONNX OCR engine (rapidocr v3 or rapidocr_onnxruntime)."""

    def __init__(self) -> None:
        self._engine: Any | None = None
        self._flavor: str | None = None

    @property
    def name(self) -> str:
        return "rapidocr"

    @staticmethod
    def _silence_rapidocr_logs() -> None:
        for logger_name in ("RapidOCR", "rapidocr", "rapidocr_onnxruntime", "onnxruntime"):
            logging.getLogger(logger_name).setLevel(logging.ERROR)

    @staticmethod
    def _detect_flavor() -> str | None:
        try:
            import rapidocr  # noqa: F401

            if hasattr(rapidocr, "RapidOCR"):
                return "rapidocr_v3"
        except ImportError:
            pass

        try:
            import rapidocr_onnxruntime  # noqa: F401

            if hasattr(rapidocr_onnxruntime, "RapidOCR"):
                return "rapidocr_onnxruntime"
        except ImportError:
            pass

        return None

    def is_available(self) -> bool:
        return self._detect_flavor() is not None

    def _get_backend(self) -> tuple[Any, str]:
        global _CACHED_RAPIDOCR_BACKEND, _CACHED_RAPIDOCR_FLAVOR

        if self._engine is not None and self._flavor is not None:
            return self._engine, self._flavor

        if _CACHED_RAPIDOCR_BACKEND is not None and _CACHED_RAPIDOCR_FLAVOR is not None:
            self._engine = _CACHED_RAPIDOCR_BACKEND
            self._flavor = _CACHED_RAPIDOCR_FLAVOR
            return self._engine, self._flavor

        with _RAPIDOCR_INIT_LOCK:
            if _CACHED_RAPIDOCR_BACKEND is not None and _CACHED_RAPIDOCR_FLAVOR is not None:
                self._engine = _CACHED_RAPIDOCR_BACKEND
                self._flavor = _CACHED_RAPIDOCR_FLAVOR
                return self._engine, self._flavor

            self._silence_rapidocr_logs()
            flavor = self._detect_flavor()
            if flavor == "rapidocr_v3":
                from rapidocr import RapidOCR

                backend = RapidOCR()
            elif flavor == "rapidocr_onnxruntime":
                from rapidocr_onnxruntime import RapidOCR

                backend = RapidOCR()
            else:
                raise RuntimeError("Neither rapidocr nor rapidocr_onnxruntime is installed.")

            self._silence_rapidocr_logs()
            self._engine = backend
            self._flavor = flavor
            _CACHED_RAPIDOCR_BACKEND = backend
            _CACHED_RAPIDOCR_FLAVOR = flavor
            return backend, flavor

    @staticmethod
    def _poly_to_bbox(poly: Any) -> tuple[int, int, int, int]:
        try:
            pts = np.asarray(poly, dtype=np.float32).reshape(-1, 2)
            x_min = int(round(float(np.min(pts[:, 0]))))
            y_min = int(round(float(np.min(pts[:, 1]))))
            x_max = int(round(float(np.max(pts[:, 0]))))
            y_max = int(round(float(np.max(pts[:, 1]))))
            return (x_min, y_min, max(0, x_max - x_min), max(0, y_max - y_min))
        except Exception:
            return (0, 0, 0, 0)

    def _parse_output(self, raw_output: Any, variant_name: str) -> OCRResult:
        tokens: list[OCRToken] = []

        # rapidocr v3 returns RapidOCROutput with .txts, .scores, .boxes
        if hasattr(raw_output, "txts"):
            txts = getattr(raw_output, "txts", None)
            scores = getattr(raw_output, "scores", None)
            boxes = getattr(raw_output, "boxes", None)
            if txts:
                for idx, raw_text in enumerate(txts):
                    clean_text = str(raw_text).strip()
                    if not clean_text:
                        continue
                    score_val = 0.0
                    if scores is not None and idx < len(scores):
                        try:
                            score_val = float(scores[idx])
                        except (TypeError, ValueError):
                            score_val = 0.0
                    norm_conf = round(max(0.0, min(1.0, score_val)), 4)
                    bbox = (
                        self._poly_to_bbox(boxes[idx])
                        if boxes is not None and idx < len(boxes)
                        else (0, 0, 0, 0)
                    )
                    tokens.append(OCRToken(text=clean_text, confidence=norm_conf, bbox=bbox))
        # Legacy rapidocr_onnxruntime returns (result_list, elapse)
        elif isinstance(raw_output, tuple) and len(raw_output) >= 1:
            result_list = raw_output[0]
            if result_list:
                for item in result_list:
                    if not isinstance(item, (list, tuple)) or len(item) < 3:
                        continue
                    poly, raw_text, raw_score = item[0], item[1], item[2]
                    clean_text = str(raw_text).strip()
                    if not clean_text:
                        continue
                    try:
                        norm_conf = round(max(0.0, min(1.0, float(raw_score))), 4)
                    except (TypeError, ValueError):
                        norm_conf = 0.0
                    bbox = self._poly_to_bbox(poly)
                    tokens.append(OCRToken(text=clean_text, confidence=norm_conf, bbox=bbox))

        lines = _group_boxes_into_lines(tokens)
        full_text = "\n".join(lines)
        confidence = _compute_weighted_confidence(tokens)
        return OCRResult(
            text=full_text,
            lines=lines,
            tokens=tokens,
            confidence=confidence,
            engine_name=self.name,
            variant_used=variant_name,
        )

    def _run_rapidocr_pass(
        self,
        backend: Any,
        variant_img: np.ndarray,
        variant_name: str,
    ) -> OCRResult:
        bgr_input = (
            cv2.cvtColor(variant_img, cv2.COLOR_GRAY2BGR)
            if variant_img.ndim == 2
            else variant_img
        )
        raw_output = backend(bgr_input)
        return self._parse_output(raw_output, variant_name)

    def extract_text(self, image: np.ndarray) -> OCRResult:
        backend, _ = self._get_backend()
        variants = preprocess_variants(image)

        best_result: OCRResult | None = None
        best_score = -1.0

        for variant_name in ("clean_gray", "clahe"):
            variant_img = variants[variant_name]
            candidate = self._run_rapidocr_pass(backend, variant_img, variant_name)
            candidate_score = _score_result(candidate)

            if candidate_score > best_score:
                best_score = candidate_score
                best_result = candidate

            char_count = sum(len(tok.text) for tok in candidate.tokens)
            if (
                variant_name == "clean_gray"
                and candidate.confidence >= _EARLY_STOP_CONFIDENCE
                and (len(candidate.tokens) >= _EARLY_STOP_MIN_TOKENS or char_count >= 25)
            ):
                logger.debug(
                    "OCR early stop on engine=%s variant=%s tokens=%d confidence=%.3f",
                    self.name,
                    variant_name,
                    len(candidate.tokens),
                    candidate.confidence,
                )
                return candidate

        if best_result is None:
            return OCRResult(
                text="",
                lines=[],
                tokens=[],
                confidence=0.0,
                engine_name=self.name,
                variant_used="clean_gray",
            )

        logger.debug(
            "OCR completed on engine=%s variant=%s tokens=%d confidence=%.3f",
            self.name,
            best_result.variant_used,
            len(best_result.tokens),
            best_result.confidence,
        )
        return best_result


def get_ocr_engine(settings: Settings) -> OCREngine:
    """Select and return the configured self-hosted OCR engine."""
    if settings.ocr_engine == "tesseract":
        return TesseractOCREngine(
            tesseract_cmd=settings.tesseract_cmd,
            lang=settings.tesseract_lang,
        )

    if settings.ocr_engine == "rapidocr":
        return RapidOCREngine()

    tesseract = TesseractOCREngine(
        tesseract_cmd=settings.tesseract_cmd,
        lang=settings.tesseract_lang,
    )
    if tesseract.is_available():
        return tesseract

    rapidocr = RapidOCREngine()
    if rapidocr.is_available():
        return rapidocr

    return tesseract
