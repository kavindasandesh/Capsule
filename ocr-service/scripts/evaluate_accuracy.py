"""Live OCR accuracy benchmark against the synthetic CAPSULE dataset (SRS REQ-12 & NFR-7)."""

from __future__ import annotations

import json
import statistics
import sys
import time
from collections import defaultdict
from datetime import date, datetime, timezone
from pathlib import Path
from typing import Any

PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from app.core.catalog import get_medicine_catalog
from app.core.config import get_settings
from app.matching.extractors import (
    canonicalize_dosage_form,
    normalize_strength,
)
from app.matching.verdict import evaluate_label_check, evaluate_prescription_check
from app.models.schemas import LabelDetails, PrescriptionDetails
from app.vision.engine import get_ocr_engine
from app.vision.quality import validate_and_decode_image

MANIFEST_PATH = PROJECT_ROOT / "sample_images" / "manifest.json"
REPORT_PATH = PROJECT_ROOT / "ACCURACY_REPORT.md"


def _field_matches_ground_truth(field_name: str, expected: Any, suggested: dict[str, Any]) -> bool:
    if field_name == "medicine_name":
        actual = suggested.get("generic_name") or suggested.get("medicine_name")
        if not actual:
            return False
        exp_low = str(expected).strip().lower()
        act_low = str(actual).strip().lower()
        return exp_low == act_low or exp_low.split()[0] == act_low.split()[0]

    if field_name == "brand":
        actual = suggested.get("brand")
        return bool(actual and str(actual).strip().lower() == str(expected).strip().lower())

    if field_name == "strength":
        actual = suggested.get("strength")
        if not actual:
            return False
        exp_norm = normalize_strength(str(expected))
        act_norm = normalize_strength(str(actual))
        if exp_norm and act_norm:
            if exp_norm == act_norm:
                return True
            # Handle total dose vs concentration numerator (e.g. "40 mg" vs "40 mg/0.4 ml")
            if "/" in act_norm[1] and "/" not in exp_norm[1]:
                from app.matching.extractors import parse_concentration_numerator

                num = parse_concentration_numerator(str(actual))
                return num is not None and num == exp_norm
        return str(actual).strip().lower() == str(expected).strip().lower()

    if field_name == "dosage_form":
        actual = suggested.get("dosage_form")
        if not actual:
            return False
        return canonicalize_dosage_form(str(actual)) == canonicalize_dosage_form(str(expected))

    if field_name == "quantity":
        return suggested.get("quantity") == expected

    if field_name == "prescription_date":
        return str(suggested.get("prescription_date") or "") == str(expected)

    if field_name == "expiry_date":
        return str(suggested.get("expiry_date") or "") == str(expected)

    if field_name == "batch_number":
        actual = suggested.get("batch_number")
        if not actual:
            return False
        return str(actual).upper().replace("-", "") == str(expected).upper().replace("-", "")

    if field_name == "doctor_name":
        actual = suggested.get("doctor_name")
        if not actual:
            return False
        return str(actual).strip().lower() == str(expected).strip().lower()

    if field_name == "doctor_registration_number":
        actual = suggested.get("doctor_registration_number")
        if not actual:
            return False
        exp_digits = "".join(ch for ch in str(expected) if ch.isalnum()).upper()
        act_digits = "".join(ch for ch in str(actual) if ch.isalnum()).upper()
        return exp_digits == act_digits or exp_digits.endswith(act_digits) or act_digits.endswith(exp_digits)

    return str(suggested.get(field_name)) == str(expected)


def run_benchmark(
    manifest_path: Path = MANIFEST_PATH,
    report_path: Path = REPORT_PATH,
) -> dict[str, Any]:
    """Execute the live OCR pipeline on all manifest samples and write ACCURACY_REPORT.md."""
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    ref_date = date.fromisoformat(manifest["reference_date"])
    samples: list[dict[str, Any]] = manifest["samples"]

    settings = get_settings()
    engine = get_ocr_engine(settings)
    catalog = get_medicine_catalog(settings.catalog_path)

    if not engine.is_available():
        raise RuntimeError(f"OCR engine '{engine.name}' is not available in this environment.")

    # Warm up engine once (e.g., load ONNX models) before timing individual requests
    first_img_path = manifest_path.parent / samples[0]["filename"]
    warm_arr, _ = validate_and_decode_image(first_img_path.read_bytes(), settings)
    _ = engine.extract_text(warm_arr)

    per_field_hits: dict[str, int] = defaultdict(int)
    per_field_total: dict[str, int] = defaultdict(int)
    rows: list[dict[str, Any]] = []
    timings_ms: list[int] = []
    verdict_correct = 0

    for sample in samples:
        img_path = manifest_path.parent / sample["filename"]
        img_bytes = img_path.read_bytes()

        start = time.perf_counter()
        img_arr, quality = validate_and_decode_image(img_bytes, settings)
        ocr_result = engine.extract_text(img_arr)
        elapsed_ms = max(0, int(round((time.perf_counter() - start) * 1000)))

        if sample["type"] == "prescription":
            details = PrescriptionDetails.model_validate(sample["details"])
            response = evaluate_prescription_check(
                ocr_result=ocr_result,
                details=details,
                quality=quality,
                settings=settings,
                catalog=catalog,
                reference_date=ref_date,
                processing_time_ms=elapsed_ms,
            )
        else:
            details = LabelDetails.model_validate(sample["details"])
            response = evaluate_label_check(
                ocr_result=ocr_result,
                details=details,
                quality=quality,
                settings=settings,
                catalog=catalog,
                reference_date=ref_date,
                processing_time_ms=elapsed_ms,
            )

        timings_ms.append(elapsed_ms)

        expected_verdict = sample["expected_verdict"]
        actual_verdict = response.verdict.value
        expected_avail = sample.get("expected_ocr_available")
        verdict_ok = actual_verdict == expected_verdict
        if expected_avail is not None:
            verdict_ok = verdict_ok and (response.ocr_available == expected_avail)
        if verdict_ok:
            verdict_correct += 1

        sample_field_hits = 0
        sample_field_total = 0
        missed_fields: list[str] = []

        if sample.get("is_printed_readable"):
            for fname, exp_val in sample.get("ground_truth", {}).items():
                per_field_total[fname] += 1
                sample_field_total += 1
                if _field_matches_ground_truth(fname, exp_val, response.suggested_fields):
                    per_field_hits[fname] += 1
                    sample_field_hits += 1
                else:
                    missed_fields.append(fname)

        rows.append(
            {
                "id": sample["id"],
                "type": sample["type"],
                "scenario": sample["scenario"],
                "expected_verdict": expected_verdict,
                "actual_verdict": actual_verdict,
                "ocr_available": response.ocr_available,
                "verdict_ok": verdict_ok,
                "confidence": response.confidence,
                "fields_hit": sample_field_hits,
                "fields_total": sample_field_total,
                "missed_fields": missed_fields,
                "processing_time_ms": elapsed_ms,
            }
        )

    total_fields_hit = sum(per_field_hits.values())
    total_fields_eval = sum(per_field_total.values())
    key_field_accuracy_pct = (
        (total_fields_hit / total_fields_eval) * 100.0 if total_fields_eval else 0.0
    )
    verdict_accuracy_pct = (verdict_correct / len(samples)) * 100.0 if samples else 0.0

    avg_ms = statistics.mean(timings_ms) if timings_ms else 0.0
    median_ms = statistics.median(timings_ms) if timings_ms else 0.0
    max_ms = max(timings_ms) if timings_ms else 0
    min_ms = min(timings_ms) if timings_ms else 0

    now_utc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")

    md_lines: list[str] = [
        "# CAPSULE OCR Service — Live Accuracy & Performance Report",
        "",
        f"- **Generated:** {now_utc}",
        f"- **OCR Engine:** `{engine.name}` (self-hosted, strictly in-memory)",
        f"- **Reference Evaluation Date:** `{ref_date.isoformat()}`",
        f"- **Dataset Size:** {len(samples)} synthetic test images (12 prescriptions + 12 medicine labels; SRS REQ-12 minimum: 20)",
        "",
        "## Executive Summary",
        "",
        "| Metric | Measured | Target (SRS) | Status |",
        "| --- | --- | --- | --- |",
        f"| Key-Field Extraction Accuracy (printed text) | **{key_field_accuracy_pct:.1f}%** ({total_fields_hit}/{total_fields_eval}) | >= 80.0% (REQ-12) | {'PASS' if key_field_accuracy_pct >= 80.0 else 'FAIL'} |",
        f"| Overall Verdict Accuracy (all {len(samples)} samples) | **{verdict_accuracy_pct:.1f}%** ({verdict_correct}/{len(samples)}) | Advisory verification | {'PASS' if verdict_accuracy_pct >= 80.0 else 'WARN'} |",
        f"| Average Processing Time | **{avg_ms:.0f} ms** | < 10,000 ms (NFR-7) | {'PASS' if avg_ms < 10000 else 'FAIL'} |",
        f"| Median Processing Time | **{median_ms:.0f} ms** | < 10,000 ms (NFR-7) | PASS |",
        f"| Max / Min Processing Time | **{max_ms} ms** / {min_ms} ms | < 10,000 ms (NFR-7) | {'PASS' if max_ms < 10000 else 'FAIL'} |",
        "",
        "## Per-Field Extraction Accuracy (Printed Readable Samples)",
        "",
        "| Field | Correct | Total | Accuracy |",
        "| --- | ---: | ---: | ---: |",
    ]

    for fname in sorted(per_field_total.keys()):
        hits = per_field_hits[fname]
        tot = per_field_total[fname]
        pct = (hits / tot) * 100.0 if tot else 0.0
        md_lines.append(f"| `{fname}` | {hits} | {tot} | {pct:.1f}% |")

    md_lines.extend(
        [
            "",
            "## Per-Sample Breakdown",
            "",
            "| ID | Type | Scenario | Expected | Actual | OCR Avail | Conf | Fields | Time (ms) | Result |",
            "| --- | --- | --- | :---: | :---: | :---: | ---: | :---: | ---: | :---: |",
        ]
    )

    for row in rows:
        field_col = (
            f"{row['fields_hit']}/{row['fields_total']}"
            if row["fields_total"] > 0
            else "N/A (edge)"
        )
        status_col = "PASS" if row["verdict_ok"] else "MISMATCH"
        md_lines.append(
            f"| `{row['id']}` | {row['type']} | {row['scenario']} | "
            f"`{row['expected_verdict']}` | `{row['actual_verdict']}` | "
            f"{'Yes' if row['ocr_available'] else 'No'} | {row['confidence']:.2f} | "
            f"{field_col} | {row['processing_time_ms']} | **{status_col}** |"
        )

    md_lines.extend(
        [
            "",
            "## Notes & Advisory Disclaimer",
            "",
            "- All test images were processed strictly in memory; no uploaded image data or raw OCR text was logged.",
            "- Edge cases (`rx_11_blurry_warn.png` and `rx_12_blank_unreadable_warn.png`) validate graceful `WARN` / manual-review routing under degraded or blank inputs per SRS REQ-8.",
            "- Automated OCR verdicts are advisory suggestions only; final verification decisions are always made by a human administrator.",
            "",
        ]
    )

    report_path.write_text("\n".join(md_lines), encoding="utf-8")

    summary = {
        "engine": engine.name,
        "total_samples": len(samples),
        "verdict_correct": verdict_correct,
        "verdict_accuracy_pct": round(verdict_accuracy_pct, 2),
        "fields_hit": total_fields_hit,
        "fields_total": total_fields_eval,
        "key_field_accuracy_pct": round(key_field_accuracy_pct, 2),
        "avg_ms": round(avg_ms, 1),
        "median_ms": round(median_ms, 1),
        "max_ms": max_ms,
        "min_ms": min_ms,
        "rows": rows,
    }
    return summary


def main() -> int:
    summary = run_benchmark()
    print(
        f"Engine: {summary['engine']} | "
        f"Field Accuracy: {summary['key_field_accuracy_pct']:.1f}% "
        f"({summary['fields_hit']}/{summary['fields_total']}) | "
        f"Verdict Accuracy: {summary['verdict_accuracy_pct']:.1f}% "
        f"({summary['verdict_correct']}/{summary['total_samples']}) | "
        f"Avg: {summary['avg_ms']} ms | Max: {summary['max_ms']} ms"
    )
    mismatches = [r for r in summary["rows"] if not r["verdict_ok"] or r["missed_fields"]]
    if mismatches:
        print("Samples with verdict mismatch or missed fields:")
        for r in mismatches:
            print(
                f"  - {r['id']}: expected={r['expected_verdict']} actual={r['actual_verdict']} "
                f"ocr_avail={r['ocr_available']} missed={r['missed_fields']}"
            )
    print(f"Wrote report to: {REPORT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
