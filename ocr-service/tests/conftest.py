"""Shared pytest fixtures and synthetic image helpers for CAPSULE OCR tests."""

from __future__ import annotations

import io
from pathlib import Path
from typing import Callable

import numpy as np
import pytest
from fastapi.testclient import TestClient
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from app.api.routes import get_catalog_dep, get_engine_dep
from app.core.catalog import MedicineCatalog, get_medicine_catalog
from app.core.config import Settings
from app.main import create_app
from app.vision.engine import OCREngine, OCRResult, OCRToken

_FONT_PATHS = (
    r"C:\Windows\Fonts\arial.ttf",
    r"C:\Windows\Fonts\calibri.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
)


def _get_font(size: int = 28) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    for p in _FONT_PATHS:
        if Path(p).is_file():
            try:
                return ImageFont.truetype(p, size=size)
            except OSError:
                continue
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


class FakeOCREngine(OCREngine):
    """Deterministic in-memory mock OCR engine for fast unit and API tests."""

    def __init__(
        self,
        text: str = "",
        confidence: float = 0.92,
        available: bool = True,
        raise_runtime_error: bool = False,
        engine_name: str = "fake-ocr",
    ) -> None:
        self._text = text
        self._confidence = confidence
        self._available = available
        self._raise_runtime_error = raise_runtime_error
        self._engine_name = engine_name

    @property
    def name(self) -> str:
        return self._engine_name

    def is_available(self) -> bool:
        return self._available

    def extract_text(self, image: np.ndarray) -> OCRResult:
        if self._raise_runtime_error:
            raise RuntimeError("Simulated OCR runtime failure")
        lines = [ln.strip() for ln in self._text.splitlines() if ln.strip()]
        tokens = [
            OCRToken(text=tok, confidence=self._confidence, bbox=(10, 10, 40, 20))
            for tok in self._text.split()
        ]
        return OCRResult(
            text=self._text,
            lines=lines,
            tokens=tokens,
            confidence=self._confidence if tokens else 0.0,
            engine_name=self.name,
            variant_used="clean_gray",
        )


def make_image_bytes(
    *,
    width: int = 900,
    height: int = 600,
    fmt: str = "PNG",
    bg: tuple[int, int, int] = (255, 255, 255),
    text_lines: list[str] | None = None,
    blur_radius: float = 0.0,
    font_size: int = 30,
) -> bytes:
    """Synthesize a PNG or JPEG image strictly in memory and return raw bytes."""
    img = Image.new("RGB", (width, height), bg)
    draw = ImageDraw.Draw(img)

    if text_lines:
        font = _get_font(size=font_size)
        y = 50
        for line in text_lines:
            draw.text((50, y), line, fill=(15, 15, 15), font=font)
            y += font_size + 22
    else:
        # Draw sharp high-contrast geometric lines so default images are non-blurry
        for idx in range(6):
            y = 70 + idx * 75
            draw.rectangle([(60, y), (width - 60, y + 14)], fill=(20, 20, 20))

    if blur_radius > 0.0:
        img = img.filter(ImageFilter.GaussianBlur(radius=blur_radius))

    buf = io.BytesIO()
    img.save(buf, format=fmt)
    return buf.getvalue()


@pytest.fixture
def test_settings() -> Settings:
    return Settings(
        api_key="test-secret-api-key",
        require_api_key=True,
        ocr_engine="rapidocr",
        max_image_size_mb=5,
        min_shelf_life_months=6,
        prescription_validity_days=30,
    )


@pytest.fixture
def catalog() -> MedicineCatalog:
    return get_medicine_catalog()


@pytest.fixture
def client_factory(
    test_settings: Settings,
    catalog: MedicineCatalog,
) -> Callable[..., TestClient]:
    def _factory(
        *,
        engine: OCREngine | None = None,
        settings: Settings | None = None,
    ) -> TestClient:
        eff_settings = settings or test_settings
        app = create_app(settings=eff_settings)
        if engine is not None:
            app.dependency_overrides[get_engine_dep] = lambda: engine
        app.dependency_overrides[get_catalog_dep] = lambda: catalog
        return TestClient(app, raise_server_exceptions=False)

    return _factory
