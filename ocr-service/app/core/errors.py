"""Consistent JSON error handling for the CAPSULE OCR microservice."""

from __future__ import annotations

import logging
from datetime import datetime, timezone

from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.models.schemas import ErrorResponse
from app.vision.quality import ImageValidationError

logger = logging.getLogger("capsule_ocr.errors")

_HTTP_STATUS_CODES: dict[int, str] = {
    400: "BAD_REQUEST",
    401: "UNAUTHORIZED",
    403: "FORBIDDEN",
    404: "NOT_FOUND",
    405: "METHOD_NOT_ALLOWED",
    413: "PAYLOAD_TOO_LARGE",
    415: "UNSUPPORTED_MEDIA_TYPE",
    422: "VALIDATION_ERROR",
    429: "TOO_MANY_REQUESTS",
    500: "INTERNAL_ERROR",
    503: "SERVICE_UNAVAILABLE",
}


def utc_now_iso() -> str:
    """Return the current UTC timestamp in ISO-8601 format with a trailing ``Z``."""
    return datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")


class APIError(Exception):
    """Structured domain or HTTP error converted into an ``ErrorResponse``."""

    def __init__(self, code: str, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code


def _error_json(code: str, message: str, status_code: int) -> JSONResponse:
    payload = ErrorResponse(
        code=code,
        message=message,
        timestamp=utc_now_iso(),
    )
    return JSONResponse(status_code=status_code, content=payload.model_dump())


def _format_validation_error(exc: RequestValidationError) -> str:
    """Build a privacy-safe validation summary without echoing raw request values."""
    parts: list[str] = []
    for err in exc.errors():
        loc = ".".join(str(segment) for segment in err.get("loc", ()) if segment != "body")
        msg = str(err.get("msg", "Invalid value"))
        if loc:
            parts.append(f"{loc}: {msg}")
        else:
            parts.append(msg)
    return "; ".join(parts) if parts else "Request validation failed."


def register_exception_handlers(app: FastAPI) -> None:
    """Attach consistent JSON exception handlers to the FastAPI application."""

    @app.exception_handler(APIError)
    async def handle_api_error(_request: Request, exc: APIError) -> JSONResponse:
        return _error_json(
            code=exc.code,
            message=exc.message,
            status_code=exc.status_code,
        )

    @app.exception_handler(ImageValidationError)
    async def handle_image_validation_error(
        _request: Request,
        exc: ImageValidationError,
    ) -> JSONResponse:
        return _error_json(
            code=exc.code,
            message=exc.message,
            status_code=exc.status_code,
        )

    @app.exception_handler(RequestValidationError)
    async def handle_request_validation_error(
        _request: Request,
        exc: RequestValidationError,
    ) -> JSONResponse:
        return _error_json(
            code="VALIDATION_ERROR",
            message=_format_validation_error(exc),
            status_code=422,
        )

    @app.exception_handler(HTTPException)
    @app.exception_handler(StarletteHTTPException)
    async def handle_http_exception(
        _request: Request,
        exc: StarletteHTTPException,
    ) -> JSONResponse:
        code = _HTTP_STATUS_CODES.get(exc.status_code, f"HTTP_{exc.status_code}")
        detail = exc.detail if isinstance(exc.detail, str) else "Request could not be processed."
        return _error_json(
            code=code,
            message=detail,
            status_code=exc.status_code,
        )

    @app.exception_handler(Exception)
    async def handle_unexpected_exception(
        request: Request,
        exc: Exception,
    ) -> JSONResponse:
        # Privacy-safe: log endpoint and exception type only; never log raw inputs or stack traces to clients.
        logger.error(
            "Unhandled error endpoint=%s status_code=500 error_type=%s",
            request.url.path,
            type(exc).__name__,
        )
        return _error_json(
            code="INTERNAL_ERROR",
            message="An unexpected internal error occurred.",
            status_code=500,
        )
