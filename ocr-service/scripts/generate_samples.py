"""Generate 24 realistic synthetic prescription and medicine label test images for CAPSULE OCR."""

from __future__ import annotations

import json
import sys
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

PROJECT_ROOT = Path(__file__).resolve().parents[1]
OUTPUT_DIR = PROJECT_ROOT / "sample_images"
REFERENCE_DATE = "2026-06-15"

_FONT_CANDIDATES_BOLD = (
    r"C:\Windows\Fonts\arialbd.ttf",
    r"C:\Windows\Fonts\calibrib.ttf",
    r"C:\Windows\Fonts\segoeuib.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
)
_FONT_CANDIDATES_REGULAR = (
    r"C:\Windows\Fonts\arial.ttf",
    r"C:\Windows\Fonts\calibri.ttf",
    r"C:\Windows\Fonts\segoeui.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
)


def _load_font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    candidates = _FONT_CANDIDATES_BOLD if bold else _FONT_CANDIDATES_REGULAR
    for path in candidates:
        if Path(path).is_file():
            try:
                return ImageFont.truetype(path, size=size)
            except OSError:
                continue
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def _apply_effects(
    img: Image.Image,
    *,
    rotate_deg: float = 0.0,
    noise_sigma: float = 0.0,
    blur_radius: float = 0.0,
    seed: int = 42,
) -> Image.Image:
    out = img.convert("RGB")
    if abs(rotate_deg) > 0.01:
        out = out.rotate(
            rotate_deg,
            resample=Image.Resampling.BICUBIC,
            expand=False,
            fillcolor=(248, 248, 245),
        )
    if noise_sigma > 0.0:
        rng = np.random.default_rng(seed)
        arr = np.asarray(out, dtype=np.float32)
        noise = rng.normal(0.0, noise_sigma, size=arr.shape)
        arr = np.clip(arr + noise, 0, 255).astype(np.uint8)
        out = Image.fromarray(arr, mode="RGB")
    if blur_radius > 0.0:
        out = out.filter(ImageFilter.GaussianBlur(radius=blur_radius))
    return out


def _render_prescription(spec: dict[str, Any]) -> Image.Image:
    width, height = 1100, 820
    img = Image.new("RGB", (width, height), (252, 252, 249))
    draw = ImageDraw.Draw(img)

    # Outer border & clinic header
    draw.rectangle([(24, 24), (width - 24, height - 24)], outline=(60, 85, 115), width=3)
    draw.rectangle([(24, 24), (width - 24, 150)], fill=(235, 242, 248))
    draw.line([(24, 150), (width - 24, 150)], fill=(60, 85, 115), width=3)

    f_title = _load_font(34, bold=True)
    f_sub = _load_font(22, bold=False)
    f_rx = _load_font(44, bold=True)
    f_med = _load_font(32, bold=True)
    f_body = _load_font(26, bold=False)
    f_small = _load_font(22, bold=False)

    draw.text((55, 42), spec.get("clinic", "NATIONAL SPECIALIST CLINIC - COLOMBO"), fill=(20, 45, 75), font=f_title)
    draw.text((55, 92), "Rare & Specialty Medicine Outpatient Prescription", fill=(55, 75, 95), font=f_sub)

    # Patient & date row (synthetic non-real names)
    draw.text((55, 180), f"Patient: {spec.get('patient', 'Sample Patient A')}", fill=(25, 25, 25), font=f_body)
    draw.text((680, 180), f"Date: {spec['printed_date']}", fill=(25, 25, 25), font=f_body)
    draw.line([(45, 232), (width - 45, 232)], fill=(180, 190, 200), width=2)

    # Rx block
    draw.text((55, 260), "Rx:", fill=(20, 45, 75), font=f_rx)
    draw.text((155, 268), spec["printed_medicine_line"], fill=(15, 15, 15), font=f_med)
    draw.text((155, 330), f"Dosage Form: {spec['printed_dosage_form']}", fill=(30, 30, 30), font=f_body)
    draw.text((155, 382), f"Directions: {spec.get('directions', 'Take as directed by specialist')}", fill=(35, 35, 35), font=f_body)
    draw.text((155, 434), f"Quantity: {spec['printed_quantity']}", fill=(20, 20, 20), font=f_body)

    # Doctor footer
    draw.line([(45, 565), (width - 45, 565)], fill=(180, 190, 200), width=2)
    draw.text((55, 595), f"Prescribed by: {spec['printed_doctor']}", fill=(20, 20, 20), font=f_body)
    draw.text((55, 645), f"SLMC Reg No: {spec['printed_reg']}", fill=(20, 20, 20), font=f_body)
    draw.text((55, 710), "Note: Valid for 30 days from date of issue.", fill=(90, 90, 90), font=f_small)

    return _apply_effects(
        img,
        rotate_deg=spec.get("rotate_deg", 0.0),
        noise_sigma=spec.get("noise_sigma", 0.0),
        blur_radius=spec.get("blur_radius", 0.0),
        seed=spec.get("seed", 42),
    )


def _render_blank_unreadable(seed: int = 99) -> Image.Image:
    width, height = 900, 650
    rng = np.random.default_rng(seed)
    base = np.full((height, width, 3), 232, dtype=np.float32)
    noise = rng.normal(0.0, 4.0, size=base.shape)
    arr = np.clip(base + noise, 210, 250).astype(np.uint8)
    img = Image.fromarray(arr, mode="RGB").filter(ImageFilter.GaussianBlur(radius=4.0))
    return img


def _render_label(spec: dict[str, Any]) -> Image.Image:
    width, height = 1100, 740
    img = Image.new("RGB", (width, height), (255, 255, 255))
    draw = ImageDraw.Draw(img)

    accent = tuple(spec.get("accent_rgb", (18, 92, 130)))

    # Box frame and top color stripe
    draw.rectangle([(20, 20), (width - 20, height - 20)], outline=(70, 70, 70), width=4)
    draw.rectangle([(20, 20), (width - 20, 135)], fill=accent)
    draw.rectangle([(20, 135), (width - 20, 152)], fill=(215, 230, 238))

    f_brand = _load_font(44, bold=True)
    f_generic = _load_font(34, bold=True)
    f_strength = _load_font(34, bold=True)
    f_body = _load_font(28, bold=False)
    f_code = _load_font(30, bold=True)
    f_small = _load_font(22, bold=False)

    draw.text((55, 48), spec["printed_brand"], fill=(255, 255, 255), font=f_brand)
    draw.text((760, 60), "Rx ONLY", fill=(235, 245, 255), font=f_code)

    draw.text((55, 190), spec["printed_generic"], fill=(20, 20, 20), font=f_generic)
    draw.text((55, 250), f"{spec['printed_strength']}  |  {spec['printed_dosage_form']}", fill=(15, 55, 85), font=f_strength)
    draw.text((55, 315), spec.get("pack_info", "30 Film-Coated Tablets  -  Oral Use"), fill=(55, 55, 55), font=f_body)

    # Regulatory & lot/expiry panel
    draw.rectangle([(48, 395), (width - 48, 610)], fill=(246, 248, 250), outline=(140, 155, 170), width=2)
    draw.text((78, 422), f"BATCH NO: {spec['printed_batch']}", fill=(15, 15, 15), font=f_code)
    if spec.get("printed_mfg"):
        draw.text((78, 482), f"MFG: {spec['printed_mfg']}", fill=(45, 45, 45), font=f_body)
        draw.text((520, 482), f"EXP: {spec['printed_exp']}", fill=(15, 15, 15), font=f_code)
    else:
        draw.text((78, 482), f"EXP: {spec['printed_exp']}", fill=(15, 15, 15), font=f_code)
    draw.text((78, 548), "Store below 30 C in a dry place. Keep out of reach of children.", fill=(75, 75, 75), font=f_small)

    draw.text((55, 650), spec.get("manufacturer", "Manufactured for CAPSULE Reference Testing"), fill=(90, 90, 90), font=f_small)

    return _apply_effects(
        img,
        rotate_deg=spec.get("rotate_deg", 0.0),
        noise_sigma=spec.get("noise_sigma", 0.0),
        blur_radius=spec.get("blur_radius", 0.0),
        seed=spec.get("seed", 100),
    )


def build_sample_specs() -> list[dict[str, Any]]:
    """Return the 24 synthetic test cases (12 prescriptions + 12 medicine labels)."""
    prescriptions: list[dict[str, Any]] = [
        {
            "id": "rx_01",
            "filename": "rx_01_imatinib_pass.png",
            "type": "prescription",
            "scenario": "Clean printed prescription (Imatinib mesylate 400 mg Tablet)",
            "is_printed_readable": True,
            "printed_medicine_line": "Imatinib mesylate 400 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "printed_quantity": "30 Tablets",
            "printed_date": "05/06/2026",
            "printed_doctor": "Dr. Nimal Perera",
            "printed_reg": "18452",
            "details": {
                "generic_name": "Imatinib mesylate",
                "strength": "400 mg",
                "dosage_form": "Tablet",
                "quantity": 30,
                "prescription_date": "2026-06-05",
                "doctor_name": "Dr. Nimal Perera",
                "doctor_registration_number": "SLMC 18452",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Imatinib mesylate",
                "strength": "400 mg",
                "dosage_form": "tablet",
                "quantity": 30,
                "prescription_date": "2026-06-05",
                "doctor_name": "Dr. Nimal Perera",
                "doctor_registration_number": "SLMC 18452",
            },
            "seed": 101,
        },
        {
            "id": "rx_02",
            "filename": "rx_02_palbociclib_pass.png",
            "type": "prescription",
            "scenario": "Clean printed prescription (Palbociclib 125 mg Capsule)",
            "is_printed_readable": True,
            "printed_medicine_line": "Palbociclib 125 mg",
            "printed_dosage_form": "Hard Capsules",
            "printed_quantity": "21 Capsules",
            "printed_date": "10/06/2026",
            "printed_doctor": "Dr. Sanduni Fernando",
            "printed_reg": "22310",
            "details": {
                "generic_name": "Palbociclib",
                "strength": "125 mg",
                "dosage_form": "Capsule",
                "quantity": 21,
                "prescription_date": "2026-06-10",
                "doctor_name": "Dr. Sanduni Fernando",
                "doctor_registration_number": "SLMC 22310",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Palbociclib",
                "strength": "125 mg",
                "dosage_form": "capsule",
                "quantity": 21,
                "prescription_date": "2026-06-10",
                "doctor_name": "Dr. Sanduni Fernando",
                "doctor_registration_number": "SLMC 22310",
            },
            "seed": 102,
        },
        {
            "id": "rx_03",
            "filename": "rx_03_osimertinib_pass.png",
            "type": "prescription",
            "scenario": "Slightly rotated (2.5 deg) prescription (Osimertinib 80 mg Tablet)",
            "is_printed_readable": True,
            "printed_medicine_line": "Osimertinib 80 mg",
            "printed_dosage_form": "Oral Tablets",
            "printed_quantity": "30 Tablets",
            "printed_date": "01/06/2026",
            "printed_doctor": "Dr. Kamal Wijesinghe",
            "printed_reg": "19844",
            "rotate_deg": 2.5,
            "details": {
                "generic_name": "Osimertinib",
                "strength": "80 mg",
                "dosage_form": "Tablet",
                "quantity": 30,
                "prescription_date": "2026-06-01",
                "doctor_name": "Dr. Kamal Wijesinghe",
                "doctor_registration_number": "SLMC 19844",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Osimertinib",
                "strength": "80 mg",
                "dosage_form": "tablet",
                "quantity": 30,
                "prescription_date": "2026-06-01",
                "doctor_name": "Dr. Kamal Wijesinghe",
                "doctor_registration_number": "SLMC 19844",
            },
            "seed": 103,
        },
        {
            "id": "rx_04",
            "filename": "rx_04_abiraterone_pass.png",
            "type": "prescription",
            "scenario": "ISO-dated prescription (Abiraterone 250 mg Tablet)",
            "is_printed_readable": True,
            "printed_medicine_line": "Abiraterone 250 mg",
            "printed_dosage_form": "Tablets",
            "printed_quantity": "120 Tablets",
            "printed_date": "2026-06-12",
            "printed_doctor": "Dr. Dilhani Jayawardena",
            "printed_reg": "24115",
            "details": {
                "generic_name": "Abiraterone",
                "strength": "250 mg",
                "dosage_form": "Tablet",
                "quantity": 120,
                "prescription_date": "2026-06-12",
                "doctor_name": "Dr. Dilhani Jayawardena",
                "doctor_registration_number": "SLMC 24115",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Abiraterone",
                "strength": "250 mg",
                "dosage_form": "tablet",
                "quantity": 120,
                "prescription_date": "2026-06-12",
                "doctor_name": "Dr. Dilhani Jayawardena",
                "doctor_registration_number": "SLMC 24115",
            },
            "seed": 104,
        },
        {
            "id": "rx_05",
            "filename": "rx_05_rivaroxaban_pass.png",
            "type": "prescription",
            "scenario": "Mild camera noise prescription (Rivaroxaban 20 mg Tablet)",
            "is_printed_readable": True,
            "printed_medicine_line": "Rivaroxaban 20 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "printed_quantity": "28 Tablets",
            "printed_date": "08/06/2026",
            "printed_doctor": "Dr. Ruwan Bandara",
            "printed_reg": "17620",
            "noise_sigma": 6.0,
            "details": {
                "generic_name": "Rivaroxaban",
                "strength": "20 mg",
                "dosage_form": "Tablet",
                "quantity": 28,
                "prescription_date": "2026-06-08",
                "doctor_name": "Dr. Ruwan Bandara",
                "doctor_registration_number": "SLMC 17620",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Rivaroxaban",
                "strength": "20 mg",
                "dosage_form": "tablet",
                "quantity": 28,
                "prescription_date": "2026-06-08",
                "doctor_name": "Dr. Ruwan Bandara",
                "doctor_registration_number": "SLMC 17620",
            },
            "seed": 105,
        },
        {
            "id": "rx_06",
            "filename": "rx_06_apixaban_pass.png",
            "type": "prescription",
            "scenario": "Clean printed prescription (Apixaban 5 mg Tablet)",
            "is_printed_readable": True,
            "printed_medicine_line": "Apixaban 5 mg",
            "printed_dosage_form": "Tablets",
            "printed_quantity": "60 Tablets",
            "printed_date": "14/06/2026",
            "printed_doctor": "Dr. Tharushi Silva",
            "printed_reg": "25901",
            "details": {
                "generic_name": "Apixaban",
                "strength": "5 mg",
                "dosage_form": "Tablet",
                "quantity": 60,
                "prescription_date": "2026-06-14",
                "doctor_name": "Dr. Tharushi Silva",
                "doctor_registration_number": "SLMC 25901",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Apixaban",
                "strength": "5 mg",
                "dosage_form": "tablet",
                "quantity": 60,
                "prescription_date": "2026-06-14",
                "doctor_name": "Dr. Tharushi Silva",
                "doctor_registration_number": "SLMC 25901",
            },
            "seed": 106,
        },
        {
            "id": "rx_07",
            "filename": "rx_07_deferasirox_gram_pass.png",
            "type": "prescription",
            "scenario": "Unit equivalence 0.5 g vs 500 mg (Deferasirox)",
            "is_printed_readable": True,
            "printed_medicine_line": "Deferasirox 0.5 g",
            "printed_dosage_form": "Dispersible Tablets",
            "printed_quantity": "30 Tablets",
            "printed_date": "02/06/2026",
            "printed_doctor": "Dr. Mahesh Gunasekara",
            "printed_reg": "21048",
            "details": {
                "generic_name": "Deferasirox",
                "strength": "500 mg",
                "dosage_form": "Tablet",
                "quantity": 30,
                "prescription_date": "2026-06-02",
                "doctor_name": "Dr. Mahesh Gunasekara",
                "doctor_registration_number": "SLMC 21048",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Deferasirox",
                "strength": "500 mg",
                "dosage_form": "tablet",
                "quantity": 30,
                "prescription_date": "2026-06-02",
                "doctor_name": "Dr. Mahesh Gunasekara",
                "doctor_registration_number": "SLMC 21048",
            },
            "seed": 107,
        },
        {
            "id": "rx_08",
            "filename": "rx_08_adalimumab_pass.png",
            "type": "prescription",
            "scenario": "Rotated (-2.5 deg) concentration strength 40 mg/0.4 ml (Adalimumab)",
            "is_printed_readable": True,
            "printed_medicine_line": "Adalimumab 40 mg/0.4 ml",
            "printed_dosage_form": "Pre-filled Syringe",
            "printed_quantity": "2 Syringes",
            "printed_date": "11/06/2026",
            "printed_doctor": "Dr. Anushka Rajapaksha",
            "printed_reg": "20319",
            "rotate_deg": -2.5,
            "details": {
                "generic_name": "Adalimumab",
                "strength": "40 mg",
                "dosage_form": "Injection",
                "quantity": 2,
                "prescription_date": "2026-06-11",
                "doctor_name": "Dr. Anushka Rajapaksha",
                "doctor_registration_number": "SLMC 20319",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Adalimumab",
                "strength": "40 mg",
                "dosage_form": "injection",
                "quantity": 2,
                "prescription_date": "2026-06-11",
                "doctor_name": "Dr. Anushka Rajapaksha",
                "doctor_registration_number": "SLMC 20319",
            },
            "seed": 108,
        },
        {
            "id": "rx_09",
            "filename": "rx_09_expired_rx_fail.png",
            "type": "prescription",
            "scenario": "Expired prescription (>30 days old, Semaglutide 1 mg)",
            "is_printed_readable": True,
            "printed_medicine_line": "Semaglutide 1 mg",
            "printed_dosage_form": "Pre-filled Pen",
            "printed_quantity": "1 Pen",
            "printed_date": "01/03/2026",
            "printed_doctor": "Dr. Pradeep Senanayake",
            "printed_reg": "16402",
            "details": {
                "generic_name": "Semaglutide",
                "strength": "1 mg",
                "dosage_form": "Injection",
                "quantity": 1,
                "prescription_date": "2026-03-01",
                "doctor_name": "Dr. Pradeep Senanayake",
                "doctor_registration_number": "SLMC 16402",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Semaglutide",
                "strength": "1 mg",
                "dosage_form": "injection",
                "quantity": 1,
                "prescription_date": "2026-03-01",
                "doctor_name": "Dr. Pradeep Senanayake",
                "doctor_registration_number": "SLMC 16402",
            },
            "seed": 109,
        },
        {
            "id": "rx_10",
            "filename": "rx_10_strength_mismatch_fail.png",
            "type": "prescription",
            "scenario": "Strength mismatch (150 mg printed vs 100 mg entered, Olaparib)",
            "is_printed_readable": True,
            "printed_medicine_line": "Olaparib 150 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "printed_quantity": "56 Tablets",
            "printed_date": "09/06/2026",
            "printed_doctor": "Dr. Chaminda De Silva",
            "printed_reg": "19112",
            "details": {
                "generic_name": "Olaparib",
                "strength": "100 mg",
                "dosage_form": "Tablet",
                "quantity": 56,
                "prescription_date": "2026-06-09",
                "doctor_name": "Dr. Chaminda De Silva",
                "doctor_registration_number": "SLMC 19112",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Olaparib",
                "strength": "150 mg",
                "dosage_form": "tablet",
                "quantity": 56,
                "prescription_date": "2026-06-09",
                "doctor_name": "Dr. Chaminda De Silva",
                "doctor_registration_number": "SLMC 19112",
            },
            "seed": 110,
        },
        {
            "id": "rx_11",
            "filename": "rx_11_blurry_warn.png",
            "type": "prescription",
            "scenario": "Severely blurry low-quality prescription photo (Enzalutamide)",
            "is_printed_readable": False,
            "printed_medicine_line": "Enzalutamide 40 mg",
            "printed_dosage_form": "Soft Capsules",
            "printed_quantity": "112 Capsules",
            "printed_date": "07/06/2026",
            "printed_doctor": "Dr. Lakshman Peris",
            "printed_reg": "14820",
            "blur_radius": 9.5,
            "details": {
                "generic_name": "Enzalutamide",
                "strength": "40 mg",
                "dosage_form": "Capsule",
                "quantity": 112,
                "prescription_date": "2026-06-07",
                "doctor_name": "Dr. Lakshman Peris",
                "doctor_registration_number": "SLMC 14820",
            },
            "expected_verdict": "WARN",
            "expected_ocr_available": None,  # May be False or True with low confidence/blur
            "ground_truth": {},
            "seed": 111,
        },
        {
            "id": "rx_12",
            "filename": "rx_12_blank_unreadable_warn.png",
            "type": "prescription",
            "scenario": "Blank/unreadable prescription photo (manual review fallback)",
            "is_printed_readable": False,
            "blank": True,
            "details": {
                "generic_name": "Imatinib mesylate",
                "strength": "400 mg",
                "dosage_form": "Tablet",
            },
            "expected_verdict": "WARN",
            "expected_ocr_available": False,
            "ground_truth": {},
            "seed": 112,
        },
    ]

    labels: list[dict[str, Any]] = [
        {
            "id": "lbl_01",
            "filename": "lbl_01_imatinib_pass.png",
            "type": "label",
            "scenario": "Clean box label with MM/YYYY expiry + MFG (Imatinib / Glivec)",
            "is_printed_readable": True,
            "printed_brand": "GLIVEC",
            "printed_generic": "Imatinib mesylate",
            "printed_strength": "400 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "printed_batch": "BN2026A41",
            "printed_mfg": "01/2025",
            "printed_exp": "03/2028",
            "accent_rgb": [22, 88, 128],
            "details": {
                "medicine_name": "Imatinib mesylate",
                "brand": "Glivec",
                "strength": "400 mg",
                "dosage_form": "Tablet",
                "batch_number": "BN2026A41",
                "expiry_date": "03/2028",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Imatinib mesylate",
                "brand": "Glivec",
                "strength": "400 mg",
                "dosage_form": "tablet",
                "batch_number": "BN2026A41",
                "expiry_date": "2028-03",
            },
            "seed": 201,
        },
        {
            "id": "lbl_02",
            "filename": "lbl_02_palbociclib_pass.png",
            "type": "label",
            "scenario": "Dot expiry format MM.YYYY + MFG (Palbociclib / Ibrance)",
            "is_printed_readable": True,
            "printed_brand": "IBRANCE",
            "printed_generic": "Palbociclib",
            "printed_strength": "125 mg",
            "printed_dosage_form": "Hard Capsules",
            "pack_info": "21 Hard Capsules  -  Oral Use",
            "printed_batch": "LOT78421B",
            "printed_mfg": "06/2025",
            "printed_exp": "08.2028",
            "accent_rgb": [98, 42, 118],
            "details": {
                "medicine_name": "Palbociclib",
                "brand": "Ibrance",
                "strength": "125 mg",
                "dosage_form": "Capsule",
                "batch_number": "LOT78421B",
                "expiry_date": "08.2028",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Palbociclib",
                "brand": "Ibrance",
                "strength": "125 mg",
                "dosage_form": "capsule",
                "batch_number": "LOT78421B",
                "expiry_date": "2028-08",
            },
            "seed": 202,
        },
        {
            "id": "lbl_03",
            "filename": "lbl_03_osimertinib_pass.png",
            "type": "label",
            "scenario": "Rotated (3 deg) ISO YYYY-MM expiry (Osimertinib / Tagrisso)",
            "is_printed_readable": True,
            "printed_brand": "TAGRISSO",
            "printed_generic": "Osimertinib",
            "printed_strength": "80 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "printed_batch": "OS802609",
            "printed_mfg": "05/2025",
            "printed_exp": "2028-11",
            "rotate_deg": 3.0,
            "accent_rgb": [15, 108, 102],
            "details": {
                "medicine_name": "Osimertinib",
                "brand": "Tagrisso",
                "strength": "80 mg",
                "dosage_form": "Tablet",
                "batch_number": "OS802609",
                "expiry_date": "2028-11",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Osimertinib",
                "brand": "Tagrisso",
                "strength": "80 mg",
                "dosage_form": "tablet",
                "batch_number": "OS802609",
                "expiry_date": "2028-11",
            },
            "seed": 203,
        },
        {
            "id": "lbl_04",
            "filename": "lbl_04_abiraterone_pass.png",
            "type": "label",
            "scenario": "Noisy photo with MON YYYY expiry (Abiraterone / Zytiga)",
            "is_printed_readable": True,
            "printed_brand": "ZYTIGA",
            "printed_generic": "Abiraterone",
            "printed_strength": "250 mg",
            "printed_dosage_form": "Oral Tablets",
            "pack_info": "120 Tablets  -  Oral Use",
            "printed_batch": "ZT44910K",
            "printed_mfg": "02/2025",
            "printed_exp": "MAR 2029",
            "noise_sigma": 6.5,
            "accent_rgb": [30, 74, 122],
            "details": {
                "medicine_name": "Abiraterone",
                "brand": "Zytiga",
                "strength": "250 mg",
                "dosage_form": "Tablet",
                "batch_number": "ZT44910K",
                "expiry_date": "MAR 2029",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Abiraterone",
                "brand": "Zytiga",
                "strength": "250 mg",
                "dosage_form": "tablet",
                "batch_number": "ZT44910K",
                "expiry_date": "2029-03",
            },
            "seed": 204,
        },
        {
            "id": "lbl_05",
            "filename": "lbl_05_rivaroxaban_pass.png",
            "type": "label",
            "scenario": "Short MM/YY expiry format (Rivaroxaban / Xarelto)",
            "is_printed_readable": True,
            "printed_brand": "XARELTO",
            "printed_generic": "Rivaroxaban",
            "printed_strength": "20 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "pack_info": "28 Film-Coated Tablets  -  Oral Use",
            "printed_batch": "XR90124M",
            "printed_mfg": "04/2025",
            "printed_exp": "06/28",
            "accent_rgb": [140, 32, 46],
            "details": {
                "medicine_name": "Rivaroxaban",
                "brand": "Xarelto",
                "strength": "20 mg",
                "dosage_form": "Tablet",
                "batch_number": "XR90124M",
                "expiry_date": "06/2028",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Rivaroxaban",
                "brand": "Xarelto",
                "strength": "20 mg",
                "dosage_form": "tablet",
                "batch_number": "XR90124M",
                "expiry_date": "2028-06",
            },
            "seed": 205,
        },
        {
            "id": "lbl_06",
            "filename": "lbl_06_apixaban_pass.png",
            "type": "label",
            "scenario": "Rotated (-2 deg) clean label (Apixaban / Eliquis)",
            "is_printed_readable": True,
            "printed_brand": "ELIQUIS",
            "printed_generic": "Apixaban",
            "printed_strength": "5 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "pack_info": "60 Tablets  -  Oral Use",
            "printed_batch": "EQ55102C",
            "printed_mfg": "07/2025",
            "printed_exp": "12/2027",
            "rotate_deg": -2.0,
            "accent_rgb": [36, 70, 140],
            "details": {
                "medicine_name": "Apixaban",
                "brand": "Eliquis",
                "strength": "5 mg",
                "dosage_form": "Tablet",
                "batch_number": "EQ55102C",
                "expiry_date": "12/2027",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Apixaban",
                "brand": "Eliquis",
                "strength": "5 mg",
                "dosage_form": "tablet",
                "batch_number": "EQ55102C",
                "expiry_date": "2027-12",
            },
            "seed": 206,
        },
        {
            "id": "lbl_07",
            "filename": "lbl_07_dapagliflozin_pass.png",
            "type": "label",
            "scenario": "Clean box label (Dapagliflozin / Farxiga)",
            "is_printed_readable": True,
            "printed_brand": "FARXIGA",
            "printed_generic": "Dapagliflozin",
            "printed_strength": "10 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "pack_info": "28 Tablets  -  Oral Use",
            "printed_batch": "FX30918D",
            "printed_mfg": "01/2026",
            "printed_exp": "09/2028",
            "accent_rgb": [20, 110, 74],
            "details": {
                "medicine_name": "Dapagliflozin",
                "brand": "Farxiga",
                "strength": "10 mg",
                "dosage_form": "Tablet",
                "batch_number": "FX30918D",
                "expiry_date": "09/2028",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Dapagliflozin",
                "brand": "Farxiga",
                "strength": "10 mg",
                "dosage_form": "tablet",
                "batch_number": "FX30918D",
                "expiry_date": "2028-09",
            },
            "seed": 207,
        },
        {
            "id": "lbl_08",
            "filename": "lbl_08_enzalutamide_pass.png",
            "type": "label",
            "scenario": "Clean box label (Enzalutamide / Xtandi)",
            "is_printed_readable": True,
            "printed_brand": "XTANDI",
            "printed_generic": "Enzalutamide",
            "printed_strength": "40 mg",
            "printed_dosage_form": "Soft Capsules",
            "pack_info": "112 Soft Capsules  -  Oral Use",
            "printed_batch": "XT61204P",
            "printed_mfg": "03/2025",
            "printed_exp": "11/2027",
            "accent_rgb": [112, 54, 24],
            "details": {
                "medicine_name": "Enzalutamide",
                "brand": "Xtandi",
                "strength": "40 mg",
                "dosage_form": "Capsule",
                "batch_number": "XT61204P",
                "expiry_date": "11/2027",
            },
            "expected_verdict": "PASS",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Enzalutamide",
                "brand": "Xtandi",
                "strength": "40 mg",
                "dosage_form": "capsule",
                "batch_number": "XT61204P",
                "expiry_date": "2027-11",
            },
            "seed": 208,
        },
        {
            "id": "lbl_09",
            "filename": "lbl_09_expired_fail.png",
            "type": "label",
            "scenario": "Expired medicine label EXP 01/2025 (Deferasirox / Exjade)",
            "is_printed_readable": True,
            "printed_brand": "EXJADE",
            "printed_generic": "Deferasirox",
            "printed_strength": "500 mg",
            "printed_dosage_form": "Dispersible Tablets",
            "pack_info": "28 Dispersible Tablets  -  Oral Use",
            "printed_batch": "EX10294A",
            "printed_mfg": "01/2023",
            "printed_exp": "01/2025",
            "accent_rgb": [145, 42, 34],
            "details": {
                "medicine_name": "Deferasirox",
                "brand": "Exjade",
                "strength": "500 mg",
                "dosage_form": "Tablet",
                "batch_number": "EX10294A",
                "expiry_date": "01/2025",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Deferasirox",
                "brand": "Exjade",
                "strength": "500 mg",
                "dosage_form": "tablet",
                "batch_number": "EX10294A",
                "expiry_date": "2025-01",
            },
            "seed": 209,
        },
        {
            "id": "lbl_10",
            "filename": "lbl_10_below_shelf_life_fail.png",
            "type": "label",
            "scenario": "Below 6-month minimum shelf life EXP 09/2026 (Olaparib / Lynparza)",
            "is_printed_readable": True,
            "printed_brand": "LYNPARZA",
            "printed_generic": "Olaparib",
            "printed_strength": "150 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "pack_info": "56 Tablets  -  Oral Use",
            "printed_batch": "LY50211R",
            "printed_mfg": "09/2024",
            "printed_exp": "09/2026",
            "accent_rgb": [150, 88, 22],
            "details": {
                "medicine_name": "Olaparib",
                "brand": "Lynparza",
                "strength": "150 mg",
                "dosage_form": "Tablet",
                "batch_number": "LY50211R",
                "expiry_date": "09/2026",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Olaparib",
                "brand": "Lynparza",
                "strength": "150 mg",
                "dosage_form": "tablet",
                "batch_number": "LY50211R",
                "expiry_date": "2026-09",
            },
            "seed": 210,
        },
        {
            "id": "lbl_11",
            "filename": "lbl_11_strength_mismatch_fail.png",
            "type": "label",
            "scenario": "Strength mismatch (100 mg on box vs 400 mg entered, Imatinib)",
            "is_printed_readable": True,
            "printed_brand": "GLIVEC",
            "printed_generic": "Imatinib mesylate",
            "printed_strength": "100 mg",
            "printed_dosage_form": "Film-Coated Tablets",
            "pack_info": "60 Tablets  -  Oral Use",
            "printed_batch": "IM10088Z",
            "printed_mfg": "05/2025",
            "printed_exp": "05/2028",
            "accent_rgb": [22, 88, 128],
            "details": {
                "medicine_name": "Imatinib mesylate",
                "brand": "Glivec",
                "strength": "400 mg",
                "dosage_form": "Tablet",
                "batch_number": "IM10088Z",
                "expiry_date": "05/2028",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Imatinib mesylate",
                "brand": "Glivec",
                "strength": "100 mg",
                "dosage_form": "tablet",
                "batch_number": "IM10088Z",
                "expiry_date": "2028-05",
            },
            "seed": 211,
        },
        {
            "id": "lbl_12",
            "filename": "lbl_12_medicine_mismatch_fail.png",
            "type": "label",
            "scenario": "Medicine mismatch (Semaglutide on box vs Adalimumab entered)",
            "is_printed_readable": True,
            "printed_brand": "OZEMPIC",
            "printed_generic": "Semaglutide",
            "printed_strength": "1 mg",
            "printed_dosage_form": "Pre-filled Pen",
            "pack_info": "1 Pre-filled Pen  -  Subcutaneous Use",
            "printed_batch": "OZ77312N",
            "printed_mfg": "02/2025",
            "printed_exp": "08/2028",
            "accent_rgb": [28, 96, 120],
            "details": {
                "medicine_name": "Semaglutide",
                "brand": "Ozempic",
                "strength": "1 mg",
                "dosage_form": "Injection",
                "batch_number": "OZ77312N",
                "expiry_date": "08/2028",
            },
            "override_entered_details": {
                "medicine_name": "Adalimumab",
                "brand": "Humira",
                "strength": "40 mg",
                "dosage_form": "Injection",
                "batch_number": "OZ77312N",
                "expiry_date": "08/2028",
            },
            "expected_verdict": "FAIL",
            "expected_ocr_available": True,
            "ground_truth": {
                "medicine_name": "Semaglutide",
                "brand": "Ozempic",
                "strength": "1 mg",
                "dosage_form": "injection",
                "batch_number": "OZ77312N",
                "expiry_date": "2028-08",
            },
            "seed": 212,
        },
    ]

    return prescriptions + labels


def generate_all(output_dir: Path = OUTPUT_DIR) -> Path:
    """Generate all 24 synthetic test images and write ``manifest.json``."""
    output_dir.mkdir(parents=True, exist_ok=True)
    specs = build_sample_specs()
    manifest_samples: list[dict[str, Any]] = []

    for spec in specs:
        out_path = output_dir / spec["filename"]
        if spec.get("blank"):
            image = _render_blank_unreadable(seed=spec.get("seed", 99))
        elif spec["type"] == "prescription":
            image = _render_prescription(spec)
        else:
            image = _render_label(spec)

        image.save(out_path, format="PNG")

        entered_details = spec.get("override_entered_details", spec["details"])
        manifest_samples.append(
            {
                "id": spec["id"],
                "filename": spec["filename"],
                "type": spec["type"],
                "scenario": spec["scenario"],
                "is_printed_readable": spec["is_printed_readable"],
                "details": entered_details,
                "expected_verdict": spec["expected_verdict"],
                "expected_ocr_available": spec["expected_ocr_available"],
                "ground_truth": spec["ground_truth"],
            }
        )

    manifest = {
        "reference_date": REFERENCE_DATE,
        "total_samples": len(manifest_samples),
        "samples": manifest_samples,
    }
    manifest_path = output_dir / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    return manifest_path


def main() -> int:
    manifest_path = generate_all()
    print(f"Generated 24 synthetic sample images and manifest at: {manifest_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
