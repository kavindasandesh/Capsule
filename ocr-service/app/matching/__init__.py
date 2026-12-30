"""Field extractors, fuzzy comparators, and verdict engine for CAPSULE OCR."""

from app.matching.comparator import (
    compare_batch_number,
    compare_brand,
    compare_doctor_name,
    compare_doctor_reg,
    compare_dosage_form,
    compare_expiry_date,
    compare_medicine_name,
    compare_prescription_date,
    compare_quantity,
    compare_strength,
)
from app.matching.extractors import (
    canonicalize_dosage_form,
    extract_batch_number,
    extract_doctor_info,
    extract_dosage_forms,
    extract_expiry_date,
    extract_medicine_candidates,
    extract_prescription_date,
    extract_quantity,
    extract_strengths,
    normalize_strength,
    parse_date_string,
)
from app.matching.verdict import (
    evaluate_label_check,
    evaluate_prescription_check,
    extract_prescription_suggestions,
)

__all__ = [
    "canonicalize_dosage_form",
    "compare_batch_number",
    "compare_brand",
    "compare_doctor_name",
    "compare_doctor_reg",
    "compare_dosage_form",
    "compare_expiry_date",
    "compare_medicine_name",
    "compare_prescription_date",
    "compare_quantity",
    "compare_strength",
    "evaluate_label_check",
    "evaluate_prescription_check",
    "extract_batch_number",
    "extract_doctor_info",
    "extract_dosage_forms",
    "extract_expiry_date",
    "extract_medicine_candidates",
    "extract_prescription_date",
    "extract_prescription_suggestions",
    "extract_quantity",
    "extract_strengths",
    "normalize_strength",
    "parse_date_string",
]
