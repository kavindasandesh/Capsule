# CAPSULE OCR Verification Service

Self-hosted, privacy-preserving Python (`FastAPI`) microservice for OCR-assisted verification of **prescriptions** and **medicine labels** in the **CAPSULE** Rare Medicine Sharing Platform (Group 4, CO2307).

> **Advisory Notice:** All verdicts (`PASS`, `WARN`, `FAIL`) are automated suggestions only to assist administrators. This service never approves or rejects any submission on its own — a human administrator always makes the final decision (SRS §4.12 REQ-7, §5.2 NFR-8).

---

## Architecture (Built by 3 Specialized Agents)

1. **Vision, Config & Catalog (`app/core/config.py`, `app/core/catalog.py`, `app/vision/`)**
   - Strictly in-memory image validation (JPEG/PNG magic bytes, `<= 5 MB`, resolution, Laplacian blur & brightness checks) — uploaded images are never written to disk.
   - Multi-variant OpenCV preprocessing (`clean_gray`, `clahe`, `otsu_thresh`, `adaptive_thresh`, automatic deskewing, smart scaling).
   - Pluggable self-hosted open-source OCR engines: **Tesseract OCR** (`pytesseract`) and **RapidOCR** (`rapidocr` / ONNX Runtime) with `OCR_OCR_ENGINE=auto` fallback. Zero cloud APIs.
   - Bundled Sri Lankan rare medicines catalog (`data/medicines_catalog.json`, 88 entries extracted from `Medicines_Data.xlsx` + `Imatinib mesylate`).
2. **Schemas, Extractors, Comparator & Verdict Engine (`app/models/`, `app/matching/`)**
   - Pharmaceutical strength normalization (e.g., `0.5 g` ≡ `500 mg`, `mcg`/`ug`/`µg`, `mg/ml`, `IU`, combination strengths).
   - Dosage form canonicalization (`Tab`/`Film-coated tablet` → `tablet`, `Pre-filled pen` → `injection`, etc.).
   - Expiry date extraction across `MM/YYYY`, `MM.YYYY`, `YYYY-MM`, `MON YYYY`, `MM/YY`, `DD/MM/YYYY` (prioritizing `EXP` over `MFG`) with **expired** and **minimum shelf life (default 6 months)** evaluation.
   - Prescription date validity checking (default 30 days), OCR-confusion-resilient batch matching (`0/O`, `1/I/L`, `5/S`, `8/B`), quantity, doctor name, and SLMC registration extraction.
   - RapidFuzz fuzzy matching + configurable `PASS` / `WARN` / `FAIL` verdict rules + pre-fill field suggestions (`suggested_fields`).
3. **FastAPI HTTP Layer, Security, Docker & QA (`app/api/`, `app/core/security.py`, `app/core/errors.py`, `app/main.py`, `tests/`, `scripts/`)**
   - Internal-only API key authentication via `X-API-Key` header (constant-time comparison).
   - Privacy-safe structured logging (metadata only — never logs personal data, images, or raw OCR text).
   - Consistent JSON error format (`code`, `message`, `timestamp`).
   - Graceful degradation (`verdict: "WARN"`, `ocr_available: false`) when images are unreadable or the OCR engine is unavailable.

---

## API Endpoints

Interactive OpenAPI (Swagger) documentation is available at `GET /docs` and `GET /openapi.json`.

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| `GET` | `/health` | None | Liveness check, active OCR engine, availability & catalog size |
| `POST` | `/ocr/prescription-check` | `X-API-Key` | Verify prescription image against patient-typed details |
| `POST` | `/ocr/label-check` | `X-API-Key` | Verify medicine box/label photo against donor-typed details + expiry/shelf life |
| `POST` | `/ocr/prescription-extract` | `X-API-Key` | Extract `suggested_fields` to pre-fill the prescription upload form (SRS REQ-11) |

### Request Format (`multipart/form-data`)

Both check endpoints accept:
- `image`: JPEG or PNG file (`<= 5 MB`)
- `details`: JSON string matching the schema below **OR** individual form fields (`generic_name`, `strength`, etc.)

**`POST /ocr/prescription-check` (`details` JSON):**
```json
{
  "generic_name": "Imatinib mesylate",
  "strength": "400 mg",
  "dosage_form": "Tablet",
  "quantity": 30,
  "prescription_date": "2026-06-10",
  "doctor_name": "Dr. N. Perera",
  "doctor_registration_number": "SLMC-24518"
}
```

**`POST /ocr/label-check` (`details` JSON):**
```json
{
  "medicine_name": "Imatinib mesylate",
  "brand": "Glivec",
  "strength": "400 mg",
  "dosage_form": "Tablet",
  "batch_number": "IM-2291",
  "expiry_date": "03/2028"
}
```

### Response Format (`OCRCheckResponse`)

```json
{
  "check_type": "label",
  "verdict": "PASS",
  "ocr_available": true,
  "confidence": 0.985,
  "advisory_notice": "Automated OCR suggestion only. Final decision must be made by a human administrator.",
  "fields": [
    {
      "field": "medicine_name",
      "entered_value": "Imatinib mesylate",
      "found_value": "Imatinib mesylate",
      "score": 1.0,
      "match": true,
      "status": "MATCH",
      "note": null
    }
  ],
  "expiry_evaluation": {
    "status": "VALID",
    "parsed_expiry_date": "2028-03-31",
    "days_remaining": 655,
    "months_remaining": 21.5,
    "min_shelf_life_months": 6
  },
  "prescription_validity": null,
  "image_quality": {
    "width": 1100,
    "height": 760,
    "format": "PNG",
    "blur_score": 412.5,
    "is_blurry": false,
    "is_low_resolution": false,
    "warnings": []
  },
  "suggested_fields": {
    "medicine_name": "Imatinib mesylate",
    "brand": "Glivec",
    "strength": "400 mg",
    "dosage_form": "tablet",
    "batch_number": "IM-2291",
    "expiry_date": "2028-03-31"
  },
  "reasons": [
    "All required medicine label fields matched above configured thresholds."
  ],
  "processing_time_ms": 1488,
  "timestamp": "2026-11-22T12:20:38Z"
}
```

### Error Format (`ErrorResponse`)

```json
{
  "code": "UNSUPPORTED_MEDIA_TYPE",
  "message": "Only JPEG and PNG images are supported.",
  "timestamp": "2026-11-22T12:20:38Z"
}
```

---

## Running Locally

```powershell
cd capsule-ocr

# 1. Create and activate virtual environment (or use existing .venv)
python -m venv .venv
.\.venv\Scripts\Activate.ps1

# 2. Install dependencies
pip install -r requirements.txt

# 3. Copy and edit configuration (optional — sensible dev defaults are built in)
copy .env.example .env

# 4. Start the FastAPI server
uvicorn app.main:app --host 0.0.0.0 --port 8001 --reload
```

Quick `curl` test:
```bash
curl http://localhost:8001/health

curl -X POST http://localhost:8001/ocr/label-check \
  -H "X-API-Key: capsule-ocr-dev-key" \
  -F "image=@sample_images/lbl_01_imatinib_pass.png" \
  -F 'details={"medicine_name":"Imatinib mesylate","brand":"Glivec","strength":"400 mg","dosage_form":"Tablet","batch_number":"BN2026A41","expiry_date":"03/2028"}'
```

## Running with Docker

```bash
docker build -t capsule-ocr:latest .
docker run --rm -p 8001:8001 -e OCR_API_KEY=your-internal-secret capsule-ocr:latest
```

---

## Future Spring Boot Integration Example

When the Spring Boot backend is ready, call the service over the internal Docker network with a 15-second timeout (SRS §3.4) and fall back to manual review if unreachable:

```java
MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
body.add("image", new ByteArrayResource(imageBytes) {
    @Override public String getFilename() { return "label.jpg"; }
});
body.add("details", objectMapper.writeValueAsString(labelDetailsDto));

OcrCheckResponse response = ocrWebClient.post()
    .uri("/ocr/label-check")
    .header("X-API-Key", ocrApiKey)
    .contentType(MediaType.MULTIPART_FORM_DATA)
    .body(BodyInserters.fromMultipartData(body))
    .retrieve()
    .bodyToMono(OcrCheckResponse.class)
    .timeout(Duration.ofSeconds(15))
    .onErrorReturn(OcrCheckResponse.unavailableFallback())
    .block();
```

---

## Testing & Accuracy Evaluation

```powershell
# Run full unit + API + real-OCR integration test suite with coverage
.\.venv\Scripts\python.exe -m pytest -v --cov=app --cov-report=term-missing

# Regenerate the 24 synthetic prescription & medicine label sample images
.\.venv\Scripts\python.exe scripts/generate_samples.py

# Re-run the live OCR accuracy benchmark and regenerate ACCURACY_REPORT.md
.\.venv\Scripts\python.exe scripts/evaluate_accuracy.py
```

See [ACCURACY_REPORT.md](ACCURACY_REPORT.md) for the full 24-sample evaluation breakdown (**99.3% key-field extraction accuracy** on printed text vs. 80% SRS target, **100% verdict accuracy**, **1.73 s average processing time** vs. 10 s SRS NFR-7 target).

---

## Configuration Reference

All settings are configurable via environment variables prefixed with `OCR_` (see `.env.example`):

| Variable | Default | Description |
| --- | --- | --- |
| `OCR_API_KEY` | `capsule-ocr-dev-key` | Shared secret expected in `X-API-Key` header |
| `OCR_REQUIRE_API_KEY` | `true` | Enforce `X-API-Key` on `/ocr/*` endpoints |
| `OCR_OCR_ENGINE` | `auto` | `auto`, `tesseract`, or `rapidocr` |
| `OCR_MAX_IMAGE_SIZE_MB` | `5` | Max upload size in MB |
| `OCR_NAME_MATCH_THRESHOLD` | `0.80` | Minimum fuzzy match score for medicine name |
| `OCR_STRENGTH_MATCH_THRESHOLD` | `0.90` | Minimum match score for strength |
| `OCR_DOSAGE_FORM_MATCH_THRESHOLD` | `0.80` | Minimum match score for dosage form |
| `OCR_OCR_CONFIDENCE_THRESHOLD` | `0.60` | Minimum OCR confidence for `PASS` |
| `OCR_MIN_SHELF_LIFE_MONTHS` | `6` | Minimum remaining shelf life for medicine listings |
| `OCR_PRESCRIPTION_VALIDITY_DAYS` | `30` | Maximum prescription age in days |
| `OCR_FAIL_ON_BELOW_MIN_SHELF_LIFE` | `true` | Return `FAIL` (vs `WARN`) when shelf life < minimum |
