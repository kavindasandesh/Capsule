"""Application configuration for the CAPSULE OCR service."""

from functools import lru_cache
from typing import Literal

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Runtime settings loaded from environment variables with the ``OCR_`` prefix."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_prefix="OCR_",
        extra="ignore",
    )

    service_name: str = "CAPSULE OCR Service"
    service_version: str = "1.0.0"
    environment: Literal["dev", "demo", "prod", "test"] = "dev"
    api_key: str = "capsule-ocr-dev-key"
    require_api_key: bool = True

    ocr_engine: Literal["auto", "tesseract", "rapidocr"] = "auto"
    tesseract_cmd: str | None = None
    tesseract_lang: str = "eng"

    max_image_size_mb: int = 5
    min_image_width: int = 300
    min_image_height: int = 200
    blur_laplacian_threshold: float = 60.0

    name_match_threshold: float = 0.80
    brand_match_threshold: float = 0.80
    strength_match_threshold: float = 0.90
    dosage_form_match_threshold: float = 0.80
    batch_match_threshold: float = 0.85
    doctor_match_threshold: float = 0.75
    ocr_confidence_threshold: float = 0.60

    min_shelf_life_months: int = 6
    prescription_validity_days: int = 30
    fail_on_below_min_shelf_life: bool = True

    catalog_path: str | None = None


@lru_cache
def get_settings() -> Settings:
    """Return a cached Settings instance."""
    return Settings()
