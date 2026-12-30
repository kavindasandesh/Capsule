"""FastAPI application factory for the CAPSULE OCR microservice."""

from __future__ import annotations

from fastapi import FastAPI

from app.api.routes import router
from app.core.config import Settings, get_settings
from app.core.errors import register_exception_handlers
from app.core.security import configure_logging

_OPENAPI_TAGS = [
    {
        "name": "Health",
        "description": "Service liveness and OCR runtime diagnostics.",
    },
    {
        "name": "OCR Verification",
        "description": (
            "In-memory OCR verification for prescriptions and medicine labels, "
            "plus prescription pre-fill extraction. Requires X-API-Key authentication."
        ),
    },
]

_APP_DESCRIPTION = (
    "Self-hosted OCR advisory verification microservice for the CAPSULE Rare Medicine "
    "Sharing Platform. Processes uploaded prescription and medicine label images strictly "
    "in memory without writing images or PII to disk or logs. All verdicts are advisory "
    "suggestions only; final approval decisions are always made by a human administrator."
)


_FORBIDDEN_PROD_API_KEYS = frozenset(
    {
        "capsule-ocr-dev-key",
        "change-me-in-production",
        "secret",
        "changeme",
        "password",
    }
)


def validate_production_settings(settings: Settings) -> None:
    """Fail fast on insecure OCR service configuration when running in production."""
    if settings.environment != "prod":
        return
    if not settings.require_api_key:
        raise RuntimeError(
            "Production startup failed: OCR_REQUIRE_API_KEY must be true in prod."
        )
    key = (settings.api_key or "").strip()
    if len(key) < 16 or key.lower() in _FORBIDDEN_PROD_API_KEYS:
        raise RuntimeError(
            "Production startup failed: OCR_API_KEY must be a non-default secret "
            "of at least 16 characters in prod."
        )


def create_app(settings: Settings | None = None) -> FastAPI:
    """Create and configure a FastAPI application instance."""
    configure_logging()
    effective_settings = settings or get_settings()
    validate_production_settings(effective_settings)

    application = FastAPI(
        title=effective_settings.service_name,
        version=effective_settings.service_version,
        description=_APP_DESCRIPTION,
        openapi_tags=_OPENAPI_TAGS,
    )

    if settings is not None:
        application.dependency_overrides[get_settings] = lambda: settings

    register_exception_handlers(application)
    application.include_router(router)
    return application


app = create_app()
