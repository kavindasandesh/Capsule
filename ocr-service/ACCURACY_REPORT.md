# CAPSULE OCR Service — Live Accuracy & Performance Report

- **Generated:** 2026-11-22 12:20:38 UTC
- **OCR Engine:** `rapidocr` (self-hosted, strictly in-memory)
- **Reference Evaluation Date:** `2026-06-15`
- **Dataset Size:** 24 synthetic test images (12 prescriptions + 12 medicine labels; SRS REQ-12 minimum: 20)

## Executive Summary

| Metric | Measured | Target (SRS) | Status |
| --- | --- | --- | --- |
| Key-Field Extraction Accuracy (printed text) | **99.3%** (141/142) | >= 80.0% (REQ-12) | PASS |
| Overall Verdict Accuracy (all 24 samples) | **100.0%** (24/24) | Advisory verification | PASS |
| Average Processing Time | **1734 ms** | < 10,000 ms (NFR-7) | PASS |
| Median Processing Time | **1666 ms** | < 10,000 ms (NFR-7) | PASS |
| Max / Min Processing Time | **5266 ms** / 825 ms | < 10,000 ms (NFR-7) | PASS |

## Per-Field Extraction Accuracy (Printed Readable Samples)

| Field | Correct | Total | Accuracy |
| --- | ---: | ---: | ---: |
| `batch_number` | 12 | 12 | 100.0% |
| `brand` | 12 | 12 | 100.0% |
| `doctor_name` | 10 | 10 | 100.0% |
| `doctor_registration_number` | 10 | 10 | 100.0% |
| `dosage_form` | 22 | 22 | 100.0% |
| `expiry_date` | 12 | 12 | 100.0% |
| `medicine_name` | 22 | 22 | 100.0% |
| `prescription_date` | 10 | 10 | 100.0% |
| `quantity` | 10 | 10 | 100.0% |
| `strength` | 21 | 22 | 95.5% |

## Per-Sample Breakdown

| ID | Type | Scenario | Expected | Actual | OCR Avail | Conf | Fields | Time (ms) | Result |
| --- | --- | --- | :---: | :---: | :---: | ---: | :---: | ---: | :---: |
| `rx_01` | prescription | Clean printed prescription (Imatinib mesylate 400 mg Tablet) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 5266 | **PASS** |
| `rx_02` | prescription | Clean printed prescription (Palbociclib 125 mg Capsule) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 1686 | **PASS** |
| `rx_03` | prescription | Slightly rotated (2.5 deg) prescription (Osimertinib 80 mg Tablet) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 1798 | **PASS** |
| `rx_04` | prescription | ISO-dated prescription (Abiraterone 250 mg Tablet) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 1765 | **PASS** |
| `rx_05` | prescription | Mild camera noise prescription (Rivaroxaban 20 mg Tablet) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 1735 | **PASS** |
| `rx_06` | prescription | Clean printed prescription (Apixaban 5 mg Tablet) | `PASS` | `PASS` | Yes | 1.00 | 7/7 | 1690 | **PASS** |
| `rx_07` | prescription | Unit equivalence 0.5 g vs 500 mg (Deferasirox) | `PASS` | `PASS` | Yes | 0.99 | 7/7 | 1513 | **PASS** |
| `rx_08` | prescription | Rotated (-2.5 deg) concentration strength 40 mg/0.4 ml (Adalimumab) | `PASS` | `PASS` | Yes | 1.00 | 7/7 | 1647 | **PASS** |
| `rx_09` | prescription | Expired prescription (>30 days old, Semaglutide 1 mg) | `FAIL` | `FAIL` | Yes | 1.00 | 7/7 | 1676 | **PASS** |
| `rx_10` | prescription | Strength mismatch (150 mg printed vs 100 mg entered, Olaparib) | `FAIL` | `FAIL` | Yes | 0.99 | 7/7 | 1648 | **PASS** |
| `rx_11` | prescription | Severely blurry low-quality prescription photo (Enzalutamide) | `WARN` | `WARN` | No | 0.00 | N/A (edge) | 1106 | **PASS** |
| `rx_12` | prescription | Blank/unreadable prescription photo (manual review fallback) | `WARN` | `WARN` | No | 0.00 | N/A (edge) | 825 | **PASS** |
| `lbl_01` | label | Clean box label with MM/YYYY expiry + MFG (Imatinib / Glivec) | `PASS` | `PASS` | Yes | 0.99 | 6/6 | 1488 | **PASS** |
| `lbl_02` | label | Dot expiry format MM.YYYY + MFG (Palbociclib / Ibrance) | `PASS` | `PASS` | Yes | 0.99 | 6/6 | 1748 | **PASS** |
| `lbl_03` | label | Rotated (3 deg) ISO YYYY-MM expiry (Osimertinib / Tagrisso) | `PASS` | `PASS` | Yes | 0.99 | 6/6 | 1693 | **PASS** |
| `lbl_04` | label | Noisy photo with MON YYYY expiry (Abiraterone / Zytiga) | `PASS` | `PASS` | Yes | 0.98 | 6/6 | 1670 | **PASS** |
| `lbl_05` | label | Short MM/YY expiry format (Rivaroxaban / Xarelto) | `PASS` | `PASS` | Yes | 0.98 | 6/6 | 1662 | **PASS** |
| `lbl_06` | label | Rotated (-2 deg) clean label (Apixaban / Eliquis) | `PASS` | `PASS` | Yes | 0.99 | 6/6 | 1685 | **PASS** |
| `lbl_07` | label | Clean box label (Dapagliflozin / Farxiga) | `PASS` | `PASS` | Yes | 0.99 | 6/6 | 1683 | **PASS** |
| `lbl_08` | label | Clean box label (Enzalutamide / Xtandi) | `PASS` | `PASS` | Yes | 0.98 | 6/6 | 1575 | **PASS** |
| `lbl_09` | label | Expired medicine label EXP 01/2025 (Deferasirox / Exjade) | `FAIL` | `FAIL` | Yes | 0.99 | 5/6 | 1459 | **PASS** |
| `lbl_10` | label | Below 6-month minimum shelf life EXP 09/2026 (Olaparib / Lynparza) | `FAIL` | `FAIL` | Yes | 0.99 | 6/6 | 1603 | **PASS** |
| `lbl_11` | label | Strength mismatch (100 mg on box vs 400 mg entered, Imatinib) | `FAIL` | `FAIL` | Yes | 0.99 | 6/6 | 1374 | **PASS** |
| `lbl_12` | label | Medicine mismatch (Semaglutide on box vs Adalimumab entered) | `FAIL` | `FAIL` | Yes | 0.99 | 6/6 | 1624 | **PASS** |

## Notes & Advisory Disclaimer

- All test images were processed strictly in memory; no uploaded image data or raw OCR text was logged.
- Edge cases (`rx_11_blurry_warn.png` and `rx_12_blank_unreadable_warn.png`) validate graceful `WARN` / manual-review routing under degraded or blank inputs per SRS REQ-8.
- Automated OCR verdicts are advisory suggestions only; final verification decisions are always made by a human administrator.
