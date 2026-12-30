"""FastAPI endpoint, security, error handling, privacy, and live E2E OCR tests."""

from __future__ import annotations

import json
import logging
from datetime import date, timedelta
from typing import Callable

import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings
from app.models.schemas import ADVISORY_NOTICE
from app.vision.engine import RapidOCREngine
from tests.conftest import FakeOCREngine, make_image_bytes

_API_HEADERS = {"X-API-Key": "test-secret-api-key"}


def _recent_iso_date() -> str:
    return (date.today() - timedelta(days=3)).isoformat()


def _recent_dmy_date() -> str:
    return (date.today() - timedelta(days=3)).strftime("%d/%m/%Y")


class TestHealthAndSecurity:
    def test_health_ok_and_no_api_key_required(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        client = client_factory(engine=FakeOCREngine(available=True))
        resp = client.get("/health")
        assert resp.status_code == 200
        data = resp.json()
        assert data["status"] == "ok"
        assert data["ocr_engine"] == "fake-ocr"
        assert data["ocr_engine_available"] is True
        assert data["catalog_size"] >= 80
        assert data["timestamp"].endswith("Z")

    def test_health_degraded_when_engine_unavailable(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        client = client_factory(engine=FakeOCREngine(available=False))
        resp = client.get("/health")
        assert resp.status_code == 200
        data = resp.json()
        assert data["status"] == "degraded"
        assert data["ocr_engine_available"] is False

    def test_missing_or_invalid_api_key_returns_401_error_response(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        client = client_factory(engine=FakeOCREngine(text="Imatinib 400 mg Tablets"))
        img = make_image_bytes()
        details = json.dumps(
            {"generic_name": "Imatinib", "strength": "400 mg", "dosage_form": "Tablet"}
        )

        # Missing header
        resp_missing = client.post(
            "/ocr/prescription-check",
            files={"image": ("rx.png", img, "image/png")},
            data={"details": details},
        )
        assert resp_missing.status_code == 401
        err1 = resp_missing.json()
        assert err1["code"] == "UNAUTHORIZED"
        assert "timestamp" in err1

        # Wrong key
        resp_wrong = client.post(
            "/ocr/label-check",
            headers={"X-API-Key": "wrong-key"},
            files={"image": ("lbl.png", img, "image/png")},
            data={
                "details": json.dumps(
                    {"medicine_name": "Imatinib", "strength": "400 mg", "dosage_form": "Tablet"}
                )
            },
        )
        assert resp_wrong.status_code == 401
        assert resp_wrong.json()["code"] == "UNAUTHORIZED"

    def test_api_key_disabled_allows_unauthenticated_request(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        open_settings = Settings(require_api_key=False)
        client = client_factory(
            engine=FakeOCREngine(text="Imatinib 400 mg Tablets"),
            settings=open_settings,
        )
        resp = client.post(
            "/ocr/prescription-extract",
            files={"image": ("rx.png", make_image_bytes(), "image/png")},
        )
        assert resp.status_code == 200
        assert resp.json()["ocr_available"] is True


class TestOCREndpointsAndErrorContracts:
    def test_prescription_check_with_json_details_and_individual_fields(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        rx_text = (
            f"Date: {_recent_dmy_date()}\n"
            "Rx: Imatinib mesylate 400 mg Film-Coated Tablets\n"
            "Quantity: 30 Tablets\n"
            "Dr. Nimal Perera\n"
            "SLMC Reg No: 18452"
        )
        client = client_factory(engine=FakeOCREngine(text=rx_text, confidence=0.93))
        img = make_image_bytes()

        # 1. JSON details payload (Spring Boot contract)
        details_json = json.dumps(
            {
                "generic_name": "Imatinib mesylate",
                "strength": "400 mg",
                "dosage_form": "Tablet",
                "quantity": 30,
                "prescription_date": _recent_iso_date(),
                "doctor_name": "Dr. Nimal Perera",
                "doctor_registration_number": "SLMC 18452",
            }
        )
        resp = client.post(
            "/ocr/prescription-check",
            headers=_API_HEADERS,
            files={"image": ("rx.png", img, "image/png")},
            data={"details": details_json},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert body["check_type"] == "prescription"
        assert body["verdict"] == "PASS"
        assert body["ocr_available"] is True
        assert body["advisory_notice"] == ADVISORY_NOTICE

        # 2. Individual form fields (Swagger UI testing)
        resp2 = client.post(
            "/ocr/prescription-check",
            headers=_API_HEADERS,
            files={"image": ("rx.png", img, "image/png")},
            data={
                "generic_name": "Imatinib mesylate",
                "strength": "400 mg",
                "dosage_form": "Tablet",
                "quantity": "30",
            },
        )
        assert resp2.status_code == 200
        assert resp2.json()["verdict"] == "PASS"

    def test_label_check_pass_and_expired_fail(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        valid_text = (
            "GLIVEC\nImatinib mesylate 400 mg Film-Coated Tablets\n"
            "BATCH NO: BN2026A41\nMFG: 01/2025\nEXP: 03/2029"
        )
        client = client_factory(engine=FakeOCREngine(text=valid_text, confidence=0.94))
        img = make_image_bytes()

        resp = client.post(
            "/ocr/label-check",
            headers=_API_HEADERS,
            files={"image": ("label.png", img, "image/png")},
            data={
                "details": json.dumps(
                    {
                        "medicine_name": "Imatinib mesylate",
                        "brand": "Glivec",
                        "strength": "400 mg",
                        "dosage_form": "Tablet",
                        "batch_number": "BN2026A41",
                        "expiry_date": "03/2029",
                    }
                )
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["check_type"] == "label"
        assert data["verdict"] == "PASS"
        assert data["expiry_evaluation"]["status"] == "VALID"

        # Individual form fields with expired label
        exp_text = "EXJADE\nDeferasirox 500 mg Tablets\nBATCH: EX10294A\nEXP: 01/2024"
        client_exp = client_factory(engine=FakeOCREngine(text=exp_text, confidence=0.92))
        resp_exp = client_exp.post(
            "/ocr/label-check",
            headers=_API_HEADERS,
            files={"image": ("label.png", img, "image/png")},
            data={
                "medicine_name": "Deferasirox",
                "brand": "Exjade",
                "strength": "500 mg",
                "dosage_form": "Tablet",
                "expiry_date": "01/2024",
            },
        )
        assert resp_exp.status_code == 200
        assert resp_exp.json()["verdict"] == "FAIL"
        assert resp_exp.json()["expiry_evaluation"]["status"] == "EXPIRED"

    def test_prescription_extract_returns_prefill_suggestions(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        rx_text = (
            "Date: 05/06/2026\n"
            "Rx: Palbociclib 125 mg Hard Capsules\n"
            "Quantity: 21 Capsules\n"
            "Dr. Sanduni Fernando\n"
            "SLMC Reg No: 22310"
        )
        client = client_factory(engine=FakeOCREngine(text=rx_text, confidence=0.90))
        resp = client.post(
            "/ocr/prescription-extract",
            headers=_API_HEADERS,
            files={"image": ("rx.png", make_image_bytes(), "image/png")},
        )
        assert resp.status_code == 200
        body = resp.json()
        assert body["ocr_available"] is True
        assert body["advisory_notice"] == ADVISORY_NOTICE
        assert body["suggested_fields"]["generic_name"] == "Palbociclib"
        assert body["suggested_fields"]["strength"] == "125 mg"
        assert body["suggested_fields"]["dosage_form"] == "capsule"
        assert body["suggested_fields"]["quantity"] == 21

    def test_validation_and_file_error_responses(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        client = client_factory(engine=FakeOCREngine(text="Imatinib 400 mg"))
        img = make_image_bytes()

        # 415 Unsupported media type
        resp_415 = client.post(
            "/ocr/prescription-extract",
            headers=_API_HEADERS,
            files={"image": ("doc.pdf", b"%PDF-1.7 fake", "application/pdf")},
        )
        assert resp_415.status_code == 415
        assert resp_415.json()["code"] == "UNSUPPORTED_MEDIA_TYPE"

        # 413 Image too large (> 5 MB)
        oversized = b"\x89PNG\r\n\x1a\n" + (b"\x00" * (5 * 1024 * 1024 + 100))
        resp_413 = client.post(
            "/ocr/prescription-extract",
            headers=_API_HEADERS,
            files={"image": ("huge.png", oversized, "image/png")},
        )
        assert resp_413.status_code == 413
        assert resp_413.json()["code"] == "IMAGE_TOO_LARGE"

        # 400 Empty image
        resp_400 = client.post(
            "/ocr/prescription-extract",
            headers=_API_HEADERS,
            files={"image": ("empty.png", b"", "image/png")},
        )
        assert resp_400.status_code == 400
        assert resp_400.json()["code"] == "EMPTY_IMAGE"

        # 422 Malformed details JSON
        resp_bad_json = client.post(
            "/ocr/prescription-check",
            headers=_API_HEADERS,
            files={"image": ("rx.png", img, "image/png")},
            data={"details": "{not-valid-json"},
        )
        assert resp_bad_json.status_code == 422
        assert resp_bad_json.json()["code"] == "INVALID_DETAILS"

        # 422 Non-object details JSON
        resp_list_json = client.post(
            "/ocr/label-check",
            headers=_API_HEADERS,
            files={"image": ("lbl.png", img, "image/png")},
            data={"details": "[1, 2, 3]"},
        )
        assert resp_list_json.status_code == 422
        assert resp_list_json.json()["code"] == "INVALID_DETAILS"

        # 422 Missing required fields
        resp_missing_fields = client.post(
            "/ocr/prescription-check",
            headers=_API_HEADERS,
            files={"image": ("rx.png", img, "image/png")},
            data={"details": json.dumps({"generic_name": "Imatinib"})},
        )
        assert resp_missing_fields.status_code == 422
        assert resp_missing_fields.json()["code"] == "INVALID_DETAILS"

        # 404 Consistent ErrorResponse
        resp_404 = client.get("/does-not-exist")
        assert resp_404.status_code == 404
        assert resp_404.json()["code"] == "NOT_FOUND"
        assert "timestamp" in resp_404.json()

    def test_engine_unavailable_graceful_warn_fallback(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        img = make_image_bytes()
        for engine in (
            FakeOCREngine(available=False),
            FakeOCREngine(available=True, raise_runtime_error=True),
        ):
            client = client_factory(engine=engine)

            r_rx = client.post(
                "/ocr/prescription-check",
                headers=_API_HEADERS,
                files={"image": ("rx.png", img, "image/png")},
                data={
                    "generic_name": "Imatinib mesylate",
                    "strength": "400 mg",
                    "dosage_form": "Tablet",
                },
            )
            assert r_rx.status_code == 200
            assert r_rx.json()["verdict"] == "WARN"
            assert r_rx.json()["ocr_available"] is False
            assert r_rx.json()["confidence"] == 0.0

            r_lbl = client.post(
                "/ocr/label-check",
                headers=_API_HEADERS,
                files={"image": ("lbl.png", img, "image/png")},
                data={
                    "medicine_name": "Imatinib mesylate",
                    "strength": "400 mg",
                    "dosage_form": "Tablet",
                },
            )
            assert r_lbl.status_code == 200
            assert r_lbl.json()["verdict"] == "WARN"
            assert r_lbl.json()["ocr_available"] is False

            r_ext = client.post(
                "/ocr/prescription-extract",
                headers=_API_HEADERS,
                files={"image": ("rx.png", img, "image/png")},
            )
            assert r_ext.status_code == 200
            assert r_ext.json()["ocr_available"] is False
            assert r_ext.json()["suggested_fields"] == {}

    def test_no_pii_or_raw_ocr_text_logged(
        self,
        client_factory: Callable[..., TestClient],
        caplog: pytest.LogCaptureFixture,
    ) -> None:
        secret_patient = "SuperSecretPatientNameXYZ"
        secret_doctor = "Dr. ConfidentialSpecialistABC"
        ocr_text = (
            f"Patient: {secret_patient}\n"
            f"Date: {_recent_dmy_date()}\n"
            "Rx: Imatinib mesylate 400 mg Tablets\n"
            f"Prescribed by: {secret_doctor}\n"
            "SLMC Reg No: 99887"
        )
        client = client_factory(engine=FakeOCREngine(text=ocr_text, confidence=0.91))

        with caplog.at_level(logging.DEBUG):
            resp = client.post(
                "/ocr/prescription-check",
                headers=_API_HEADERS,
                files={"image": ("rx.png", make_image_bytes(), "image/png")},
                data={
                    "details": json.dumps(
                        {
                            "generic_name": "Imatinib mesylate",
                            "strength": "400 mg",
                            "dosage_form": "Tablet",
                            "doctor_name": secret_doctor,
                        }
                    )
                },
            )

        assert resp.status_code == 200
        combined_logs = "\n".join(rec.getMessage() for rec in caplog.records)
        assert "endpoint=/ocr/prescription-check" in combined_logs
        assert secret_patient not in combined_logs
        assert secret_doctor not in combined_logs
        assert "Imatinib mesylate" not in combined_logs
        assert "99887" not in combined_logs


class TestRealRapidOCREndToEnd:
    def test_live_e2e_prescription_check_and_extract(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        engine = RapidOCREngine()
        if not engine.is_available():
            pytest.skip("RapidOCR is not installed in this environment.")

        client = client_factory(engine=engine)
        rx_png = make_image_bytes(
            width=1050,
            height=700,
            font_size=34,
            text_lines=[
                "NATIONAL SPECIALIST CLINIC",
                f"Date: {_recent_dmy_date()}",
                "Rx: Imatinib mesylate 400 mg",
                "Dosage Form: Film-Coated Tablets",
                "Quantity: 30 Tablets",
                "Dr. Nimal Perera",
                "SLMC Reg No: 18452",
            ],
        )

        resp = client.post(
            "/ocr/prescription-check",
            headers=_API_HEADERS,
            files={"image": ("rx.png", rx_png, "image/png")},
            data={
                "details": json.dumps(
                    {
                        "generic_name": "Imatinib mesylate",
                        "strength": "400 mg",
                        "dosage_form": "Tablet",
                        "quantity": 30,
                        "prescription_date": _recent_iso_date(),
                        "doctor_name": "Dr. Nimal Perera",
                        "doctor_registration_number": "SLMC 18452",
                    }
                )
            },
        )
        assert resp.status_code == 200
        body = resp.json()
        assert body["ocr_available"] is True
        assert body["verdict"] == "PASS"
        assert body["processing_time_ms"] < 10000

        ext_resp = client.post(
            "/ocr/prescription-extract",
            headers=_API_HEADERS,
            files={"image": ("rx.png", rx_png, "image/png")},
        )
        assert ext_resp.status_code == 200
        assert ext_resp.json()["suggested_fields"]["generic_name"] == "Imatinib mesylate"

    def test_live_e2e_label_check_pass_and_expired_fail(
        self, client_factory: Callable[..., TestClient]
    ) -> None:
        engine = RapidOCREngine()
        if not engine.is_available():
            pytest.skip("RapidOCR is not installed in this environment.")

        client = client_factory(engine=engine)
        valid_lbl_png = make_image_bytes(
            width=1050,
            height=680,
            font_size=34,
            text_lines=[
                "IBRANCE",
                "Palbociclib 125 mg Hard Capsules",
                "BATCH NO: LOT78421B",
                "MFG: 06/2025",
                "EXP: 08.2029",
            ],
        )
        resp = client.post(
            "/ocr/label-check",
            headers=_API_HEADERS,
            files={"image": ("lbl.png", valid_lbl_png, "image/png")},
            data={
                "details": json.dumps(
                    {
                        "medicine_name": "Palbociclib",
                        "brand": "Ibrance",
                        "strength": "125 mg",
                        "dosage_form": "Capsule",
                        "batch_number": "LOT78421B",
                        "expiry_date": "08.2029",
                    }
                )
            },
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["ocr_available"] is True
        assert data["verdict"] == "PASS"
        assert data["expiry_evaluation"]["status"] == "VALID"

        expired_lbl_png = make_image_bytes(
            width=1050,
            height=680,
            font_size=34,
            text_lines=[
                "EXJADE",
                "Deferasirox 500 mg Dispersible Tablets",
                "BATCH NO: EX10294A",
                "MFG: 01/2023",
                "EXP: 01/2025",
            ],
        )
        resp_exp = client.post(
            "/ocr/label-check",
            headers=_API_HEADERS,
            files={"image": ("expired.png", expired_lbl_png, "image/png")},
            data={
                "details": json.dumps(
                    {
                        "medicine_name": "Deferasirox",
                        "brand": "Exjade",
                        "strength": "500 mg",
                        "dosage_form": "Tablet",
                        "batch_number": "EX10294A",
                        "expiry_date": "01/2025",
                    }
                )
            },
        )
        assert resp_exp.status_code == 200
        exp_data = resp_exp.json()
        assert exp_data["verdict"] == "FAIL"
        assert exp_data["expiry_evaluation"]["status"] == "EXPIRED"
