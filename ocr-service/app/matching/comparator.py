"""Fuzzy and domain-aware field comparators for CAPSULE OCR verification."""

from __future__ import annotations

import calendar
import math
import re
from datetime import date
from typing import TYPE_CHECKING

from rapidfuzz import fuzz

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
    parse_concentration_numerator,
    parse_date_string,
)
from app.models.schemas import (
    ExpiryEvaluation,
    ExpiryStatus,
    FieldMatchStatus,
    FieldResult,
    PrescriptionValidityEvaluation,
    PrescriptionValidityStatus,
)

if TYPE_CHECKING:
    from app.core.catalog import MedicineCatalog

_SALT_SUFFIXES = (
    "mesylate",
    "mesilate",
    "hydrochloride",
    "hcl",
    "sodium",
    "potassium",
    "calcium",
    "sulfate",
    "sulphate",
    "maleate",
    "tartrate",
    "citrate",
    "acetate",
    "phosphate",
    "succinate",
    "fumarate",
    "besylate",
    "besilate",
    "tosylate",
    "bromide",
    "chloride",
    "nitrate",
    "monohydrate",
    "dihydrate",
    "trihydrate",
    "anhydrous",
    "disodium",
    "diphosphate",
    "trometamol",
)

_SALT_RE = re.compile(
    r"\b(?:" + "|".join(re.escape(s) for s in _SALT_SUFFIXES) + r")\b",
    re.IGNORECASE,
)

_OCR_CONFUSION_TABLE = str.maketrans(
    {
        "O": "0",
        "I": "1",
        "L": "1",
        "S": "5",
        "B": "8",
    }
)

_DOCTOR_TITLE_RE = re.compile(r"^(?:dr\.?|doctor|prof\.?|professor)\s+", re.IGNORECASE)


def _clamp_score(score: float) -> float:
    return round(max(0.0, min(1.0, score)), 4)


def _normalize_text(text: str) -> str:
    return re.sub(r"\s+", " ", re.sub(r"[^\w\s\-/]", " ", text.lower())).strip()


def _strip_salts(name: str) -> str:
    stripped = _SALT_RE.sub(" ", name)
    return re.sub(r"\s+", " ", stripped).strip()


def _normalize_alnum(code: str) -> str:
    return re.sub(r"[^A-Z0-9]", "", code.upper())


def _ocr_fold(code: str) -> str:
    return _normalize_alnum(code).translate(_OCR_CONFUSION_TABLE)


def _add_months(base_date: date, months: int) -> date:
    total_months = (base_date.year * 12 + (base_date.month - 1)) + months
    year = total_months // 12
    month = (total_months % 12) + 1
    day = min(base_date.day, calendar.monthrange(year, month)[1])
    return date(year, month, day)


def _best_window_match(
    query: str,
    ocr_text: str,
    lines: list[str],
) -> tuple[str | None, float]:
    """Find the highest-scoring substring window in OCR lines matching ``query``."""
    q_norm = _normalize_text(query)
    if not q_norm:
        return (None, 0.0)

    effective_lines = [ln.strip() for ln in (lines or ocr_text.splitlines()) if ln and ln.strip()]
    if not effective_lines:
        return (None, 0.0)

    q_words = q_norm.split()
    q_len = len(q_words)
    min_w = max(1, q_len - 1)
    max_w = q_len + 2

    best_sub: str | None = None
    best_score = 0.0

    for line in effective_lines:
        raw_tokens = [tok.strip(".,;:()[]{}") for tok in line.split()]
        raw_tokens = [tok for tok in raw_tokens if tok]
        if not raw_tokens:
            continue

        # Also check full short lines directly
        if len(raw_tokens) <= max_w:
            line_norm = _normalize_text(line)
            if line_norm:
                score = fuzz.ratio(q_norm, line_norm) / 100.0
                if q_len > 1:
                    score = max(score, fuzz.token_sort_ratio(q_norm, line_norm) / 100.0)
                if score > best_score:
                    best_score = score
                    best_sub = line.strip()

        for win_size in range(min_w, min(max_w, len(raw_tokens)) + 1):
            for idx in range(len(raw_tokens) - win_size + 1):
                candidate_raw = " ".join(raw_tokens[idx : idx + win_size])
                candidate_norm = _normalize_text(candidate_raw)
                if not candidate_norm:
                    continue
                score = fuzz.ratio(q_norm, candidate_norm) / 100.0
                if q_len > 1 and win_size > 1:
                    score = max(score, fuzz.token_sort_ratio(q_norm, candidate_norm) / 100.0)
                if score > best_score:
                    best_score = score
                    best_sub = candidate_raw

    return (best_sub, _clamp_score(best_score))


def _same_catalog_medicine(
    entered: str,
    detected_generic: str | None,
    detected_brand: str | None,
    catalog: MedicineCatalog,
) -> bool:
    """Return True if ``entered`` and the detected catalog names refer to the same entry."""
    entered_entry, entered_score = catalog.match_medicine_name(entered, threshold=0.80)
    if entered_entry is None:
        return False
    entered_generic_low = entered_entry.generic_name.lower()
    if detected_generic and detected_generic.lower() == entered_generic_low:
        return True
    if detected_brand:
        mapped = catalog.lookup_brand_to_generic(detected_brand)
        if mapped and mapped.lower() == entered_generic_low:
            return True
    return False


def compare_medicine_name(
    entered: str,
    ocr_text: str,
    lines: list[str],
    threshold: float,
    catalog: MedicineCatalog | None = None,
    field_name: str = "generic_name",
) -> FieldResult:
    """Compare entered medicine name against OCR text with salt-stripping and catalog awareness."""
    effective_lines = lines or ocr_text.splitlines()
    direct_sub, direct_score = _best_window_match(entered, ocr_text, effective_lines)

    # Also test salt-stripped version (e.g., "Imatinib Mesylate" vs "Imatinib")
    stripped_entered = _strip_salts(entered)
    salt_note: str | None = None
    if stripped_entered and stripped_entered.lower() != entered.strip().lower():
        salt_sub, salt_score = _best_window_match(stripped_entered, ocr_text, effective_lines)
        if salt_score > direct_score:
            direct_sub = salt_sub
            direct_score = salt_score
            salt_note = "Matched core medicine name (ignoring pharmaceutical salt suffix)."

    if direct_score >= threshold:
        return FieldResult(
            field=field_name,
            entered_value=entered,
            found_value=direct_sub,
            score=direct_score,
            match=True,
            status=FieldMatchStatus.MATCH,
            note=salt_note,
        )

    # Catalog-assisted equivalence (e.g., generic entered but brand printed, or vice versa)
    if catalog is not None:
        entered_entry, _ = catalog.match_medicine_name(entered, threshold=0.80)
        if entered_entry is not None:
            alt_names: list[str] = [entered_entry.generic_name]
            alt_names.extend(getattr(entered_entry, "example_brands", ()))
            alt_names.extend(getattr(entered_entry, "brands", ()))
            alt_names.extend(getattr(entered_entry, "aliases", ()))

            best_alt_sub: str | None = None
            best_alt_name: str | None = None
            best_alt_score = 0.0
            for alt in alt_names:
                if alt.lower() == entered.strip().lower():
                    continue
                sub, sc = _best_window_match(alt, ocr_text, effective_lines)
                if sc > best_alt_score:
                    best_alt_score = sc
                    best_alt_sub = sub
                    best_alt_name = alt

            if best_alt_score >= threshold and best_alt_sub is not None:
                return FieldResult(
                    field=field_name,
                    entered_value=entered,
                    found_value=best_alt_sub,
                    score=best_alt_score,
                    match=True,
                    status=FieldMatchStatus.MATCH,
                    note=(
                        f"Matched known catalog equivalent '{best_alt_name}' "
                        f"for '{entered}'."
                    ),
                )

        # Detect whether a DIFFERENT catalog medicine is clearly printed in OCR text
        detected_generic, detected_brand = extract_medicine_candidates(
            ocr_text, effective_lines, catalog
        )
        detected_label = detected_generic or detected_brand
        if detected_label is not None and not _same_catalog_medicine(
            entered, detected_generic, detected_brand, catalog
        ):
            # Confirm the detected medicine appears strongly in OCR text
            _, det_ocr_score = _best_window_match(detected_label, ocr_text, effective_lines)
            if det_ocr_score >= 0.85:
                sim_to_entered = fuzz.ratio(
                    _normalize_text(entered), _normalize_text(detected_label)
                ) / 100.0
                if sim_to_entered < threshold:
                    return FieldResult(
                        field=field_name,
                        entered_value=entered,
                        found_value=detected_label,
                        score=_clamp_score(min(direct_score, sim_to_entered)),
                        match=False,
                        status=FieldMatchStatus.MISMATCH,
                        note=(
                            f"Detected different medicine '{detected_label}' "
                            f"instead of '{entered}'."
                        ),
                    )

    partial_floor = max(0.55, threshold - 0.20)
    if direct_score >= partial_floor and direct_sub is not None:
        return FieldResult(
            field=field_name,
            entered_value=entered,
            found_value=direct_sub,
            score=direct_score,
            match=False,
            status=FieldMatchStatus.PARTIAL,
            note="Partial medicine name match; manual review recommended.",
        )

    # Without catalog (or unlisted drug), check if another prominent candidate name was extracted
    fallback_candidate, _ = extract_medicine_candidates(ocr_text, effective_lines, catalog=None)
    if fallback_candidate and len(fallback_candidate) >= 4:
        sim = fuzz.ratio(_normalize_text(entered), _normalize_text(fallback_candidate)) / 100.0
        if sim < partial_floor:
            return FieldResult(
                field=field_name,
                entered_value=entered,
                found_value=fallback_candidate,
                score=_clamp_score(direct_score),
                match=False,
                status=FieldMatchStatus.MISMATCH,
                note=(
                    f"OCR text appears to reference '{fallback_candidate}' "
                    f"instead of '{entered}'."
                ),
            )

    return FieldResult(
        field=field_name,
        entered_value=entered,
        found_value=None,
        score=_clamp_score(direct_score if direct_score > 0.30 else 0.0),
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Medicine name not clearly found in OCR text.",
    )


def compare_brand(
    entered: str | None,
    ocr_text: str,
    lines: list[str],
    threshold: float,
) -> FieldResult:
    """Compare entered brand name against OCR text."""
    if not entered or not entered.strip():
        return FieldResult(
            field="brand",
            entered_value=None,
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Brand not provided in form.",
        )

    effective_lines = lines or ocr_text.splitlines()
    best_sub, best_score = _best_window_match(entered, ocr_text, effective_lines)
    if best_score >= threshold:
        return FieldResult(
            field="brand",
            entered_value=entered,
            found_value=best_sub,
            score=best_score,
            match=True,
            status=FieldMatchStatus.MATCH,
        )

    partial_floor = max(0.55, threshold - 0.20)
    if best_score >= partial_floor and best_sub is not None:
        return FieldResult(
            field="brand",
            entered_value=entered,
            found_value=best_sub,
            score=best_score,
            match=False,
            status=FieldMatchStatus.PARTIAL,
            note="Partial brand name match; manual review recommended.",
        )

    return FieldResult(
        field="brand",
        entered_value=entered,
        found_value=None,
        score=_clamp_score(best_score if best_score > 0.30 else 0.0),
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Brand name not found in OCR text.",
    )


def _strength_pair_score(
    entered_raw: str,
    entered_norm: tuple[float, str] | None,
    cand_raw: str,
    cand_norm: tuple[float, str] | None,
) -> tuple[float, str | None]:
    """Return ``(score, note)`` comparing normalized entered vs candidate strength."""
    if entered_norm is not None and cand_norm is not None:
        e_val, e_unit = entered_norm
        c_val, c_unit = cand_norm

        if e_unit == c_unit:
            if math.isclose(e_val, c_val, rel_tol=1e-4, abs_tol=1e-6):
                return (1.0, None)
            # Same unit, clearly different numeric strength (e.g. 400 mg vs 100 mg)
            ratio = min(e_val, c_val) / max(e_val, c_val) if max(e_val, c_val) > 0 else 0.0
            return (round(ratio * 0.4, 4), None)

        # Cross-unit mg <-> mcg equivalence (1 mg == 1000 mcg)
        if {e_unit, c_unit} == {"mg", "mcg"}:
            e_mg = e_val if e_unit == "mg" else e_val / 1000.0
            c_mg = c_val if c_unit == "mg" else c_val / 1000.0
            if math.isclose(e_mg, c_mg, rel_tol=1e-4, abs_tol=1e-6):
                return (1.0, "Matched equivalent mg/mcg units.")
            ratio = min(e_mg, c_mg) / max(e_mg, c_mg) if max(e_mg, c_mg) > 0 else 0.0
            return (round(ratio * 0.4, 4), None)

        # Total dose entered (e.g. "40 mg") matching concentration numerator (e.g. "40 mg/0.4 ml")
        if "/" in c_unit and "/" not in e_unit:
            num = parse_concentration_numerator(cand_raw)
            if num is not None and num[1] == e_unit and math.isclose(num[0], e_val, rel_tol=1e-4):
                return (0.95, "Matched total dose within concentration strength.")

        if "/" in e_unit and "/" not in c_unit:
            num = parse_concentration_numerator(entered_raw)
            if num is not None and num[1] == c_unit and math.isclose(num[0], c_val, rel_tol=1e-4):
                return (0.95, "Matched total dose component of entered concentration.")

        return (0.0, None)

    # Fallback string comparison if one side could not be canonically parsed
    return (
        _clamp_score(fuzz.ratio(_normalize_text(entered_raw), _normalize_text(cand_raw)) / 100.0),
        None,
    )


def compare_strength(entered: str, ocr_text: str, threshold: float) -> FieldResult:
    """Compare entered pharmaceutical strength against all strengths extracted from OCR text."""
    entered_norm = normalize_strength(entered)
    found_strengths = extract_strengths(ocr_text)

    if not found_strengths:
        sub, fuzzy_score = _best_window_match(entered, ocr_text, ocr_text.splitlines())
        if fuzzy_score >= threshold:
            return FieldResult(
                field="strength",
                entered_value=entered,
                found_value=sub,
                score=fuzzy_score,
                match=True,
                status=FieldMatchStatus.MATCH,
            )
        if fuzzy_score >= 0.65 and sub is not None:
            return FieldResult(
                field="strength",
                entered_value=entered,
                found_value=sub,
                score=fuzzy_score,
                match=False,
                status=FieldMatchStatus.PARTIAL,
                note="Strength partially matched; manual verification recommended.",
            )
        return FieldResult(
            field="strength",
            entered_value=entered,
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_FOUND,
            note="Strength not found in OCR text.",
        )

    best_cand: str = found_strengths[0]
    best_score = -1.0
    best_note: str | None = None
    same_unit_fallback: str | None = None

    for cand in found_strengths:
        cand_norm = normalize_strength(cand)
        if (
            same_unit_fallback is None
            and entered_norm is not None
            and cand_norm is not None
            and entered_norm[1] == cand_norm[1]
        ):
            same_unit_fallback = cand
        sc, note = _strength_pair_score(entered, entered_norm, cand, cand_norm)
        if sc > best_score:
            best_score = sc
            best_cand = cand
            best_note = note

    if best_score >= threshold:
        return FieldResult(
            field="strength",
            entered_value=entered,
            found_value=best_cand,
            score=_clamp_score(best_score),
            match=True,
            status=FieldMatchStatus.MATCH,
            note=best_note,
        )

    reported_found = same_unit_fallback or best_cand
    return FieldResult(
        field="strength",
        entered_value=entered,
        found_value=reported_found,
        score=_clamp_score(max(0.0, best_score)),
        match=False,
        status=FieldMatchStatus.MISMATCH,
        note=f"Strength mismatch: expected '{entered}', found '{reported_found}'.",
    )


def compare_dosage_form(entered: str, ocr_text: str, threshold: float) -> FieldResult:
    """Compare entered dosage form against canonical dosage forms extracted from OCR text."""
    entered_canon = canonicalize_dosage_form(entered)
    found_forms = extract_dosage_forms(ocr_text)

    if entered_canon is not None and entered_canon in found_forms:
        return FieldResult(
            field="dosage_form",
            entered_value=entered,
            found_value=entered_canon,
            score=1.0,
            match=True,
            status=FieldMatchStatus.MATCH,
        )

    if entered_canon is not None and found_forms:
        return FieldResult(
            field="dosage_form",
            entered_value=entered,
            found_value=found_forms[0],
            score=0.0,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=f"Dosage form mismatch: expected '{entered_canon}', found '{found_forms[0]}'.",
        )

    # Fallback fuzzy search if entered form is non-standard or OCR yielded no canonical forms
    sub, fuzzy_score = _best_window_match(entered, ocr_text, ocr_text.splitlines())
    if fuzzy_score >= threshold:
        return FieldResult(
            field="dosage_form",
            entered_value=entered,
            found_value=sub,
            score=fuzzy_score,
            match=True,
            status=FieldMatchStatus.MATCH,
        )
    if fuzzy_score >= max(0.55, threshold - 0.20) and sub is not None:
        return FieldResult(
            field="dosage_form",
            entered_value=entered,
            found_value=sub,
            score=fuzzy_score,
            match=False,
            status=FieldMatchStatus.PARTIAL,
            note="Dosage form partially matched; manual verification recommended.",
        )
    return FieldResult(
        field="dosage_form",
        entered_value=entered,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Dosage form not found in OCR text.",
    )


def compare_quantity(entered: int | None, ocr_text: str) -> FieldResult:
    """Compare entered integer quantity against quantity extracted from OCR text."""
    found_qty = extract_quantity(ocr_text)
    if entered is None:
        return FieldResult(
            field="quantity",
            entered_value=None,
            found_value=str(found_qty) if found_qty is not None else None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Quantity not provided in form.",
        )

    if found_qty is None:
        return FieldResult(
            field="quantity",
            entered_value=str(entered),
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_FOUND,
            note="Quantity not found in OCR text.",
        )

    if found_qty == entered:
        return FieldResult(
            field="quantity",
            entered_value=str(entered),
            found_value=str(found_qty),
            score=1.0,
            match=True,
            status=FieldMatchStatus.MATCH,
        )

    return FieldResult(
        field="quantity",
        entered_value=str(entered),
        found_value=str(found_qty),
        score=0.0,
        match=False,
        status=FieldMatchStatus.MISMATCH,
        note=f"Quantity mismatch: expected {entered}, found {found_qty}.",
    )


def compare_batch_number(
    entered: str | None,
    ocr_text: str,
    threshold: float,
) -> FieldResult:
    """Compare entered batch/lot number against OCR text with OCR-confusion resilience."""
    found_batch = extract_batch_number(ocr_text)
    if not entered or not entered.strip():
        return FieldResult(
            field="batch_number",
            entered_value=None,
            found_value=found_batch,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Batch number not provided in form.",
        )

    norm_entered = _normalize_alnum(entered)
    fold_entered = _ocr_fold(entered)

    # 1. Check extracted batch code first
    if found_batch is not None:
        norm_found = _normalize_alnum(found_batch)
        fold_found = _ocr_fold(found_batch)

        if norm_entered == norm_found:
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=found_batch,
                score=1.0,
                match=True,
                status=FieldMatchStatus.MATCH,
            )

        if fold_entered == fold_found:
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=found_batch,
                score=0.95,
                match=True,
                status=FieldMatchStatus.MATCH,
                note="Matched accounting for common OCR character confusion (0/O, 1/I/L, 5/S, 8/B).",
            )

    # 2. Check if the entered batch code appears directly as a token in OCR text
    ocr_tokens = re.findall(r"[A-Za-z0-9][A-Za-z0-9\-/]{2,22}", ocr_text)
    for tok in ocr_tokens:
        if _normalize_alnum(tok) == norm_entered:
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=tok,
                score=1.0,
                match=True,
                status=FieldMatchStatus.MATCH,
            )
    for tok in ocr_tokens:
        if _ocr_fold(tok) == fold_entered and any(ch.isdigit() for ch in tok):
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=tok,
                score=0.95,
                match=True,
                status=FieldMatchStatus.MATCH,
                note="Matched accounting for common OCR character confusion (0/O, 1/I/L, 5/S, 8/B).",
            )

    # 3. Fuzzy compare against extracted batch number if one was found
    if found_batch is not None:
        raw_ratio = fuzz.ratio(norm_entered, _normalize_alnum(found_batch)) / 100.0
        fold_ratio = (fuzz.ratio(fold_entered, _ocr_fold(found_batch)) / 100.0) * 0.95
        score = _clamp_score(max(raw_ratio, fold_ratio))

        if score >= threshold:
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=found_batch,
                score=score,
                match=True,
                status=FieldMatchStatus.MATCH,
            )
        if score >= max(0.60, threshold - 0.20):
            return FieldResult(
                field="batch_number",
                entered_value=entered,
                found_value=found_batch,
                score=score,
                match=False,
                status=FieldMatchStatus.PARTIAL,
                note="Partial batch number match; manual verification recommended.",
            )
        return FieldResult(
            field="batch_number",
            entered_value=entered,
            found_value=found_batch,
            score=score,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=f"Batch number mismatch: expected '{entered}', found '{found_batch}'.",
        )

    return FieldResult(
        field="batch_number",
        entered_value=entered,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Batch number not found in OCR text.",
    )


def compare_expiry_date(
    entered: str | None,
    ocr_text: str,
    min_shelf_life_months: int,
    reference_date: date | None = None,
) -> tuple[FieldResult, ExpiryEvaluation]:
    """Compare entered expiry date with OCR text and evaluate minimum shelf life."""
    ref = reference_date or date.today()
    found_raw, found_date = extract_expiry_date(ocr_text)
    entered_date = parse_date_string(entered, is_expiry=True) if entered else None

    # Evaluate shelf life on OCR-extracted date first, falling back to entered date if OCR missed it
    eval_date = found_date or entered_date
    if eval_date is None:
        evaluation = ExpiryEvaluation(
            status=ExpiryStatus.NOT_FOUND,
            parsed_expiry_date=None,
            days_remaining=None,
            months_remaining=None,
            min_shelf_life_months=min_shelf_life_months,
        )
    else:
        days_remaining = (eval_date - ref).days
        months_remaining = round(days_remaining / 30.4375, 2)
        min_required_date = _add_months(ref, min_shelf_life_months)
        if eval_date < ref:
            exp_status = ExpiryStatus.EXPIRED
        elif eval_date < min_required_date:
            exp_status = ExpiryStatus.BELOW_MIN_SHELF_LIFE
        else:
            exp_status = ExpiryStatus.VALID

        evaluation = ExpiryEvaluation(
            status=exp_status,
            parsed_expiry_date=eval_date.isoformat(),
            days_remaining=days_remaining,
            months_remaining=months_remaining,
            min_shelf_life_months=min_shelf_life_months,
        )

    found_display = found_date.strftime("%Y-%m") if found_date else found_raw

    if not entered or not entered.strip():
        field_result = FieldResult(
            field="expiry_date",
            entered_value=None,
            found_value=found_display,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Expiry date not provided in form.",
        )
        return (field_result, evaluation)

    if found_date is None:
        note = (
            "Expiry date not found in OCR text; shelf life evaluated using entered expiry date."
            if entered_date is not None
            else "Expiry date not found in OCR text."
        )
        field_result = FieldResult(
            field="expiry_date",
            entered_value=entered,
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_FOUND,
            note=note,
        )
        return (field_result, evaluation)

    if entered_date is None:
        score = _clamp_score(
            fuzz.ratio(_normalize_text(entered), _normalize_text(found_raw or "")) / 100.0
        )
        status = FieldMatchStatus.MATCH if score >= 0.85 else FieldMatchStatus.PARTIAL
        field_result = FieldResult(
            field="expiry_date",
            entered_value=entered,
            found_value=found_display,
            score=score,
            match=status == FieldMatchStatus.MATCH,
            status=status,
            note="Entered expiry date format could not be parsed cleanly.",
        )
        return (field_result, evaluation)

    if (entered_date.year, entered_date.month) == (found_date.year, found_date.month):
        field_result = FieldResult(
            field="expiry_date",
            entered_value=entered,
            found_value=found_display,
            score=1.0,
            match=True,
            status=FieldMatchStatus.MATCH,
        )
    else:
        field_result = FieldResult(
            field="expiry_date",
            entered_value=entered,
            found_value=found_display,
            score=0.0,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=(
                f"Expiry date mismatch: expected {entered_date.strftime('%Y-%m')}, "
                f"found {found_date.strftime('%Y-%m')}."
            ),
        )
    return (field_result, evaluation)


def compare_prescription_date(
    entered: str | None,
    ocr_text: str,
    validity_days: int,
    reference_date: date | None = None,
) -> tuple[FieldResult, PrescriptionValidityEvaluation]:
    """Compare entered prescription date with OCR text and evaluate validity window."""
    ref = reference_date or date.today()
    found_raw, found_date = extract_prescription_date(ocr_text)
    entered_date = parse_date_string(entered, is_expiry=False) if entered else None

    eval_date = found_date or entered_date
    if eval_date is None:
        evaluation = PrescriptionValidityEvaluation(
            status=PrescriptionValidityStatus.NOT_FOUND,
            parsed_prescription_date=None,
            days_old=None,
            validity_period_days=validity_days,
        )
    else:
        days_old = (ref - eval_date).days
        val_status = (
            PrescriptionValidityStatus.EXPIRED
            if days_old > validity_days
            else PrescriptionValidityStatus.VALID
        )
        evaluation = PrescriptionValidityEvaluation(
            status=val_status,
            parsed_prescription_date=eval_date.isoformat(),
            days_old=days_old,
            validity_period_days=validity_days,
        )

    found_display = found_date.isoformat() if found_date else found_raw

    if not entered or not entered.strip():
        field_result = FieldResult(
            field="prescription_date",
            entered_value=None,
            found_value=found_display,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Prescription date not provided in form.",
        )
        return (field_result, evaluation)

    if found_date is None:
        note = (
            "Prescription date not found in OCR text; validity evaluated using entered date."
            if entered_date is not None
            else "Prescription date not found in OCR text."
        )
        field_result = FieldResult(
            field="prescription_date",
            entered_value=entered,
            found_value=None,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_FOUND,
            note=note,
        )
        return (field_result, evaluation)

    if entered_date is None:
        score = _clamp_score(
            fuzz.ratio(_normalize_text(entered), _normalize_text(found_raw or "")) / 100.0
        )
        status = FieldMatchStatus.MATCH if score >= 0.85 else FieldMatchStatus.PARTIAL
        field_result = FieldResult(
            field="prescription_date",
            entered_value=entered,
            found_value=found_display,
            score=score,
            match=status == FieldMatchStatus.MATCH,
            status=status,
            note="Entered prescription date format could not be parsed cleanly.",
        )
        return (field_result, evaluation)

    if entered_date == found_date:
        field_result = FieldResult(
            field="prescription_date",
            entered_value=entered,
            found_value=found_display,
            score=1.0,
            match=True,
            status=FieldMatchStatus.MATCH,
        )
    elif abs((entered_date - found_date).days) <= 1:
        field_result = FieldResult(
            field="prescription_date",
            entered_value=entered,
            found_value=found_display,
            score=0.75,
            match=False,
            status=FieldMatchStatus.PARTIAL,
            note="Minor 1-day difference in prescription date; please verify.",
        )
    else:
        field_result = FieldResult(
            field="prescription_date",
            entered_value=entered,
            found_value=found_display,
            score=0.0,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=(
                f"Prescription date mismatch: expected {entered_date.isoformat()}, "
                f"found {found_date.isoformat()}."
            ),
        )
    return (field_result, evaluation)


def _clean_doctor_name(name: str) -> str:
    no_title = _DOCTOR_TITLE_RE.sub("", name.strip())
    return _normalize_text(no_title)


def compare_doctor_name(
    entered: str | None,
    ocr_text: str,
    lines: list[str],
    threshold: float,
) -> FieldResult:
    """Compare entered doctor name against OCR text."""
    extracted_name, _ = extract_doctor_info(ocr_text)
    if not entered or not entered.strip():
        return FieldResult(
            field="doctor_name",
            entered_value=None,
            found_value=extracted_name,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Doctor name not provided in form.",
        )

    entered_clean = _clean_doctor_name(entered)
    best_found: str | None = None
    best_score = 0.0

    if extracted_name:
        ext_clean = _clean_doctor_name(extracted_name)
        sc = max(
            fuzz.ratio(entered_clean, ext_clean),
            fuzz.token_sort_ratio(entered_clean, ext_clean),
        ) / 100.0
        best_found = extracted_name
        best_score = sc

    # Also search sliding windows in OCR lines (in case "Dr." was missed by OCR)
    win_sub, win_score = _best_window_match(
        entered_clean, ocr_text, lines or ocr_text.splitlines()
    )
    if win_score > best_score:
        best_score = win_score
        best_found = win_sub

    best_score = _clamp_score(best_score)

    if best_score >= threshold:
        return FieldResult(
            field="doctor_name",
            entered_value=entered,
            found_value=best_found,
            score=best_score,
            match=True,
            status=FieldMatchStatus.MATCH,
        )

    partial_floor = max(0.55, threshold - 0.20)
    if best_score >= partial_floor and best_found is not None:
        return FieldResult(
            field="doctor_name",
            entered_value=entered,
            found_value=best_found,
            score=best_score,
            match=False,
            status=FieldMatchStatus.PARTIAL,
            note="Partial doctor name match; manual verification recommended.",
        )

    if extracted_name is not None and best_score < 0.45:
        return FieldResult(
            field="doctor_name",
            entered_value=entered,
            found_value=extracted_name,
            score=best_score,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=f"Doctor name mismatch: expected '{entered}', found '{extracted_name}'.",
        )

    return FieldResult(
        field="doctor_name",
        entered_value=entered,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Doctor name not found in OCR text.",
    )


def _strip_reg_prefix(code: str) -> str:
    norm = _normalize_alnum(code)
    return re.sub(r"^(?:SLMC|REGNO|REG|MC)", "", norm) or norm


def compare_doctor_reg(entered: str | None, ocr_text: str) -> FieldResult:
    """Compare entered doctor registration number against OCR text."""
    _, found_reg = extract_doctor_info(ocr_text)
    if not entered or not entered.strip():
        return FieldResult(
            field="doctor_registration_number",
            entered_value=None,
            found_value=found_reg,
            score=0.0,
            match=False,
            status=FieldMatchStatus.NOT_PROVIDED,
            note="Doctor registration number not provided in form.",
        )

    entered_full = _normalize_alnum(entered)
    entered_core = _strip_reg_prefix(entered)
    entered_fold = _ocr_fold(entered_core)

    if found_reg is not None:
        found_full = _normalize_alnum(found_reg)
        found_core = _strip_reg_prefix(found_reg)
        if entered_full == found_full or entered_core == found_core:
            return FieldResult(
                field="doctor_registration_number",
                entered_value=entered,
                found_value=found_reg,
                score=1.0,
                match=True,
                status=FieldMatchStatus.MATCH,
            )
        if entered_fold == _ocr_fold(found_core):
            return FieldResult(
                field="doctor_registration_number",
                entered_value=entered,
                found_value=found_reg,
                score=0.95,
                match=True,
                status=FieldMatchStatus.MATCH,
                note="Matched accounting for common OCR character confusion.",
            )

    # Check direct token occurrence in OCR text (handles unlabelled registration numbers)
    for tok in re.findall(r"[A-Za-z0-9][A-Za-z0-9\-/]{2,18}", ocr_text):
        tok_norm = _normalize_alnum(tok)
        tok_core = _strip_reg_prefix(tok)
        if tok_norm == entered_full or (len(entered_core) >= 4 and tok_core == entered_core):
            return FieldResult(
                field="doctor_registration_number",
                entered_value=entered,
                found_value=tok,
                score=1.0,
                match=True,
                status=FieldMatchStatus.MATCH,
            )

    if found_reg is not None:
        found_core = _strip_reg_prefix(found_reg)
        score = _clamp_score(fuzz.ratio(entered_core, found_core) / 100.0)
        if score >= 0.85:
            return FieldResult(
                field="doctor_registration_number",
                entered_value=entered,
                found_value=found_reg,
                score=score,
                match=True,
                status=FieldMatchStatus.MATCH,
            )
        if score >= 0.65:
            return FieldResult(
                field="doctor_registration_number",
                entered_value=entered,
                found_value=found_reg,
                score=score,
                match=False,
                status=FieldMatchStatus.PARTIAL,
                note="Partial registration number match; manual verification recommended.",
            )
        return FieldResult(
            field="doctor_registration_number",
            entered_value=entered,
            found_value=found_reg,
            score=score,
            match=False,
            status=FieldMatchStatus.MISMATCH,
            note=f"Registration number mismatch: expected '{entered}', found '{found_reg}'.",
        )

    return FieldResult(
        field="doctor_registration_number",
        entered_value=entered,
        found_value=None,
        score=0.0,
        match=False,
        status=FieldMatchStatus.NOT_FOUND,
        note="Doctor registration number not found in OCR text.",
    )
