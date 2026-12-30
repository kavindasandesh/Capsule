"""Pharmaceutical field extractors and normalizers for OCR text."""

from __future__ import annotations

import calendar
import re
from datetime import date
from typing import TYPE_CHECKING

from rapidfuzz import fuzz

if TYPE_CHECKING:
    from app.core.catalog import MedicineCatalog

# ---------------------------------------------------------------------------
# Strength normalization & extraction
# ---------------------------------------------------------------------------

_MASS_OR_ACTIVITY_UNITS = {
    "mg": ("mg", 1.0),
    "g": ("mg", 1000.0),
    "gm": ("mg", 1000.0),
    "gms": ("mg", 1000.0),
    "mcg": ("mcg", 1.0),
    "ug": ("mcg", 1.0),
    "iu": ("iu", 1.0),
    "i.u.": ("iu", 1.0),
    "i.u": ("iu", 1.0),
    "unit": ("iu", 1.0),
    "units": ("iu", 1.0),
    "mmol": ("mmol", 1.0),
    "meq": ("meq", 1.0),
}

_VOLUME_UNITS = {
    "ml": ("ml", 1.0),
    "l": ("ml", 1000.0),
}

_ALL_SIMPLE_UNITS: dict[str, tuple[str, float]] = {
    **_MASS_OR_ACTIVITY_UNITS,
    **_VOLUME_UNITS,
    "%": ("%", 1.0),
}

_NUM_PAT = r"\d+(?:,\d{3})*(?:\.\d+)?"
_MASS_UNIT_PAT = r"(?:mg|mcg|ug|µg|μg|gms?|g|i\.?u\.?|mmol|meq)"
_VOL_UNIT_PAT = r"(?:ml|l)"
_SIMPLE_UNIT_PAT = r"(?:mg|mcg|ug|µg|μg|gms?|g|i\.?u\.?|units?|ml|l|mmol|meq|%)"

# Combination with shared unit: e.g. "24/26 mg", "49/51 mg", "50/12.5/200 mg"
_COMBO_SHARED_RE = re.compile(
    rf"^\s*({_NUM_PAT}(?:\s*/\s*{_NUM_PAT})+)\s*({_MASS_UNIT_PAT})\s*$",
    re.IGNORECASE,
)

# Combination with unit per component: e.g. "24 mg / 26 mg", "0.5 g / 125 mg", "500mg/125mg"
_COMBO_SPLIT_RE = re.compile(
    rf"^\s*({_NUM_PAT})\s*({_MASS_UNIT_PAT})\s*/\s*({_NUM_PAT})\s*({_MASS_UNIT_PAT})"
    rf"(?:\s*/\s*({_NUM_PAT})\s*({_MASS_UNIT_PAT}))?\s*$",
    re.IGNORECASE,
)

# Ratio / concentration: e.g. "10 mg/ml", "100 mg/5 ml", "40 mg/0.4 ml", "1 g/10 ml"
_RATIO_RE = re.compile(
    rf"^\s*({_NUM_PAT})\s*({_MASS_UNIT_PAT})\s*/\s*({_NUM_PAT})?\s*({_VOL_UNIT_PAT})\s*$",
    re.IGNORECASE,
)

# Simple strength: e.g. "400 mg", "0.5 g", "500 mcg", "100 IU", "2.5%", "5 ml"
_SIMPLE_STRENGTH_RE = re.compile(
    rf"^\s*({_NUM_PAT})\s*({_SIMPLE_UNIT_PAT})(?:\s*w/[vw])?\s*$",
    re.IGNORECASE,
)

# Combined extraction regex ordered most-specific -> least-specific
_EXTRACT_STRENGTH_RE = re.compile(
    rf"(?<![A-Za-z0-9/])("
    # 1. Combination with unit on each part (mass/mass, e.g., 24mg/26mg, 0.5 g / 125 mg)
    rf"{_NUM_PAT}\s*{_MASS_UNIT_PAT}\s*/\s*{_NUM_PAT}\s*{_MASS_UNIT_PAT}(?:\s*/\s*{_NUM_PAT}\s*{_MASS_UNIT_PAT})?"
    rf"|"
    # 2. Concentration / ratio (mass/volume, e.g., 100 mg/5 ml, 10 mg/ml, 40 mg/0.4 ml)
    rf"{_NUM_PAT}\s*{_MASS_UNIT_PAT}\s*/\s*(?:{_NUM_PAT}\s*)?{_VOL_UNIT_PAT}"
    rf"|"
    # 3. Combination with shared trailing unit (e.g., 24/26 mg, 49/51 mg)
    rf"{_NUM_PAT}(?:\s*/\s*{_NUM_PAT})+\s*{_MASS_UNIT_PAT}"
    rf"|"
    # 4. Simple strength (e.g., 400 mg, 0.5 g, 500 mcg, 100 IU, 5 ml, 2.5% w/v)
    rf"{_NUM_PAT}\s*(?:mg|mcg|ug|µg|μg|gms?|g|i\.?u\.?|ml|mmol|meq|%)(?:\s*w/[vw])?"
    rf")(?![A-Za-z])",
    re.IGNORECASE,
)


def _clean_unit_token(unit: str) -> str:
    return unit.strip().lower().replace("µ", "u").replace("μ", "u")


def _parse_float(num_str: str) -> float:
    return float(num_str.replace(",", "").strip())


def _fmt_num(val: float) -> str:
    if abs(val - round(val)) < 1e-6:
        return str(int(round(val)))
    return f"{val:.6f}".rstrip("0").rstrip(".")


def _normalize_single_strength(text: str) -> tuple[float, str] | None:
    """Normalize a standalone strength expression to (canonical_value, canonical_unit)."""
    cleaned = text.strip().replace("µ", "u").replace("μ", "u")
    if not cleaned:
        return None

    # 1. Explicit per-part combination (e.g., 24mg/26mg, 0.5 g / 125 mg)
    m = _COMBO_SPLIT_RE.match(cleaned)
    if m:
        raw_pairs: list[tuple[str, str]] = [
            (m.group(1), m.group(2)),
            (m.group(3), m.group(4)),
        ]
        if m.group(5) and m.group(6):
            raw_pairs.append((m.group(5), m.group(6)))
        vals: list[float] = []
        units: list[str] = []
        for n_str, u_str in raw_pairs:
            u_info = _MASS_OR_ACTIVITY_UNITS.get(_clean_unit_token(u_str))
            if not u_info:
                return None
            base_u, factor = u_info
            vals.append(_parse_float(n_str) * factor)
            units.append(base_u)
        if len(set(units)) == 1:
            unit = units[0]
            sig = "/".join(_fmt_num(v) for v in vals)
            return (round(sum(vals), 6), f"combo:{sig}:{unit}")
        # Mixed units in combination (rare, e.g., 100 mg / 50 mcg)
        sig = "/".join(f"{_fmt_num(v)}{u}" for v, u in zip(vals, units))
        return (round(sum(vals), 6), f"combo:{sig}")

    # 2. Ratio / concentration (e.g., 10 mg/ml, 100 mg/5 ml, 40 mg/0.4 ml)
    m = _RATIO_RE.match(cleaned)
    if m:
        num_val = _parse_float(m.group(1))
        num_info = _MASS_OR_ACTIVITY_UNITS.get(_clean_unit_token(m.group(2)))
        denom_val = _parse_float(m.group(3)) if m.group(3) else 1.0
        denom_info = _VOLUME_UNITS.get(_clean_unit_token(m.group(4)))
        if not num_info or not denom_info or denom_val <= 0:
            return None
        num_canon_unit, num_factor = num_info
        denom_canon_unit, denom_factor = denom_info
        total_num = num_val * num_factor
        total_denom = denom_val * denom_factor
        return (round(total_num / total_denom, 6), f"{num_canon_unit}/{denom_canon_unit}")

    # 3. Combination with shared trailing unit (e.g., 24/26 mg, 49/51 mg)
    m = _COMBO_SHARED_RE.match(cleaned)
    if m:
        u_info = _MASS_OR_ACTIVITY_UNITS.get(_clean_unit_token(m.group(2)))
        if not u_info:
            return None
        base_u, factor = u_info
        raw_nums = [part.strip() for part in m.group(1).split("/")]
        vals = [_parse_float(n) * factor for n in raw_nums]
        sig = "/".join(_fmt_num(v) for v in vals)
        return (round(sum(vals), 6), f"combo:{sig}:{base_u}")

    # 4. Simple strength (e.g., 400 mg, 0.5 g, 500 mcg, 100 IU, 2.5%)
    m = _SIMPLE_STRENGTH_RE.match(cleaned)
    if m:
        val = _parse_float(m.group(1))
        u_info = _ALL_SIMPLE_UNITS.get(_clean_unit_token(m.group(2)))
        if not u_info:
            return None
        base_u, factor = u_info
        return (round(val * factor, 6), base_u)

    return None


def parse_concentration_numerator(raw: str) -> tuple[float, str] | None:
    """Return the numerator (total dose, unit) if ``raw`` is a concentration like ``40 mg/0.4 ml``."""
    cleaned = raw.strip().replace("µ", "u").replace("μ", "u")
    m = _RATIO_RE.match(cleaned)
    if not m:
        return None
    num_info = _MASS_OR_ACTIVITY_UNITS.get(_clean_unit_token(m.group(2)))
    if not num_info:
        return None
    base_u, factor = num_info
    return (round(_parse_float(m.group(1)) * factor, 6), base_u)


def normalize_strength(raw: str) -> tuple[float, str] | None:
    """Normalize a pharmaceutical strength string into a canonical ``(value, unit)`` tuple.

    Examples:
        - ``"400 mg"`` / ``"400mg"`` -> ``(400.0, "mg")``
        - ``"0.5 g"`` -> ``(500.0, "mg")``
        - ``"500 mcg"`` / ``"500 ug"`` / ``"500 µg"`` -> ``(500.0, "mcg")``
        - ``"100 mg/5 ml"`` -> ``(20.0, "mg/ml")``
        - ``"24/26 mg"`` -> ``(50.0, "combo:24/26:mg")``
    """
    if not raw or not isinstance(raw, str):
        return None
    direct = _normalize_single_strength(raw)
    if direct is not None:
        return direct
    extracted = extract_strengths(raw)
    if extracted:
        return _normalize_single_strength(extracted[0])
    return None


def extract_strengths(text: str) -> list[str]:
    """Extract all pharmaceutical strength strings found in OCR text, preserving order."""
    if not text:
        return []
    results: list[str] = []
    seen: set[str] = set()
    for match in _EXTRACT_STRENGTH_RE.finditer(text):
        raw = re.sub(r"\s+", " ", match.group(1)).strip()
        # Verify it normalizes cleanly (filters stray artifacts)
        if _normalize_single_strength(raw) is None:
            continue
        key = raw.lower()
        if key not in seen:
            seen.add(key)
            results.append(raw)
    return results


# ---------------------------------------------------------------------------
# Dosage form canonicalization & extraction
# ---------------------------------------------------------------------------

DOSAGE_FORM_ALIASES: dict[str, tuple[str, ...]] = {
    "tablet": (
        "film-coated tablets",
        "film-coated tablet",
        "film coated tablets",
        "film coated tablet",
        "dispersible tablets",
        "dispersible tablet",
        "chewable tablets",
        "chewable tablet",
        "effervescent tablets",
        "effervescent tablet",
        "extended-release tablets",
        "extended-release tablet",
        "sustained-release tablets",
        "sustained-release tablet",
        "oral tablets",
        "oral tablet",
        "coated tablets",
        "coated tablet",
        "fc tabs",
        "fc tab",
        "caplets",
        "caplet",
        "tablets",
        "tablet",
        "tabs",
        "tab",
    ),
    "capsule": (
        "hard gelatin capsules",
        "hard gelatin capsule",
        "hard capsules",
        "hard capsule",
        "soft capsules",
        "soft capsule",
        "oral capsules",
        "oral capsule",
        "softgels",
        "softgel",
        "capsules",
        "capsule",
        "caps",
        "cap",
    ),
    "injection": (
        "pre-filled syringes",
        "pre-filled syringe",
        "prefilled syringes",
        "prefilled syringe",
        "pre filled syringes",
        "pre filled syringe",
        "pre-filled pens",
        "pre-filled pen",
        "prefilled pens",
        "prefilled pen",
        "pre filled pens",
        "pre filled pen",
        "subcutaneous injection",
        "intravenous injection",
        "intramuscular injection",
        "iv infusion",
        "sc injection",
        "im injection",
        "iv injection",
        "injectables",
        "injectable",
        "injections",
        "injection",
        "infusions",
        "infusion",
        "syringes",
        "syringe",
        "cartridges",
        "cartridge",
        "ampoules",
        "ampoule",
        "ampules",
        "ampule",
        "vials",
        "vial",
        "amps",
        "amp",
        "inj",
        "pens",
        "pen",
        "iv",
        "sc",
        "im",
    ),
    "solution": (
        "oral solution",
        "oral suspension",
        "solutions",
        "solution",
        "suspensions",
        "suspension",
        "syrups",
        "syrup",
        "elixir",
        "drops",
        "liquid",
    ),
    "inhaler": (
        "nasal spray",
        "inhalers",
        "inhaler",
        "nebulisers",
        "nebuliser",
        "nebulizers",
        "nebulizer",
        "inhalation",
        "inhaled",
        "sprays",
        "spray",
    ),
    "powder": (
        "powder for injection",
        "powder for solution",
        "powder for suspension",
        "oral powder",
        "powders",
        "powder",
        "granules",
        "granule",
        "sachets",
        "sachet",
    ),
    "implant": (
        "depot implant",
        "implants",
        "implant",
    ),
    "cream": (
        "transdermal patch",
        "ointments",
        "ointment",
        "creams",
        "cream",
        "gels",
        "gel",
        "patches",
        "patch",
    ),
}

_ALIAS_TO_CANONICAL: dict[str, str] = {}
for _canon, _aliases in DOSAGE_FORM_ALIASES.items():
    _ALIAS_TO_CANONICAL[_canon] = _canon
    for _alias in _aliases:
        _ALIAS_TO_CANONICAL[_alias.lower()] = _canon

_SORTED_ALIASES = sorted(_ALIAS_TO_CANONICAL.keys(), key=len, reverse=True)
_DOSAGE_FORM_EXTRACT_RE = re.compile(
    r"(?<![A-Za-z'])(" + "|".join(re.escape(a) for a in _SORTED_ALIASES) + r")(?![A-Za-z])",
    re.IGNORECASE,
)


def canonicalize_dosage_form(raw: str) -> str | None:
    """Map a dosage form string or synonym to its canonical CAPSULE dosage form."""
    if not raw or not isinstance(raw, str):
        return None
    normalized = re.sub(r"[\s.]+", " ", raw.strip().lower()).strip()
    if normalized in _ALIAS_TO_CANONICAL:
        return _ALIAS_TO_CANONICAL[normalized]
    hyphen_norm = normalized.replace("-", " ")
    if hyphen_norm in _ALIAS_TO_CANONICAL:
        return _ALIAS_TO_CANONICAL[hyphen_norm]
    # Substring word-bounded lookup (longest alias wins)
    match = _DOSAGE_FORM_EXTRACT_RE.search(normalized)
    if match:
        return _ALIAS_TO_CANONICAL.get(match.group(1).lower())
    return None


def extract_dosage_forms(text: str) -> list[str]:
    """Extract unique canonical dosage forms detected in OCR text, preserving order."""
    if not text:
        return []
    found: list[str] = []
    seen: set[str] = set()
    for match in _DOSAGE_FORM_EXTRACT_RE.finditer(text):
        canonical = _ALIAS_TO_CANONICAL.get(match.group(1).lower())
        if canonical and canonical not in seen:
            seen.add(canonical)
            found.append(canonical)
    return found


# ---------------------------------------------------------------------------
# Date parsing & extraction (expiry dates and prescription dates)
# ---------------------------------------------------------------------------

_MONTH_MAP: dict[str, int] = {
    "jan": 1,
    "january": 1,
    "feb": 2,
    "february": 2,
    "mar": 3,
    "march": 3,
    "apr": 4,
    "april": 4,
    "may": 5,
    "jun": 6,
    "june": 6,
    "jul": 7,
    "july": 7,
    "aug": 8,
    "august": 8,
    "sep": 9,
    "sept": 9,
    "september": 9,
    "oct": 10,
    "october": 10,
    "nov": 11,
    "november": 11,
    "dec": 12,
    "december": 12,
}

_MONTH_NAMES_PAT = (
    r"(?:january|february|march|april|may|june|july|august|"
    r"september|sept|october|november|december|"
    r"jan|feb|mar|apr|jun|jul|aug|sep|oct|nov|dec)"
)

_LEADING_DATE_LABEL_RE = re.compile(
    r"^\s*(?:expiry\s*date|expiration\s*date|exp\.?\s*date|expiry|expiration|"
    r"exp\.?|use\s*by|use\s*before|best\s*before|valid\s*(?:until|to|thru)|"
    r"rx\s*date|prescription\s*date|prescribed\s*(?:on|date)|dated|date|e)\s*[:.\-#]?\s*",
    re.IGNORECASE,
)

# Specific full-string date patterns for parse_date_string
_RE_YMD = re.compile(r"^(\d{4})\s*[-/.]\s*(\d{1,2})\s*[-/.]\s*(\d{1,2})$")
_RE_DMY = re.compile(r"^(\d{1,2})\s*[-/.]\s*(\d{1,2})\s*[-/.]\s*(\d{2}|\d{4})$")
_RE_D_MON_Y = re.compile(
    rf"^(\d{{1,2}})\s*[-/.\s]+\s*({_MONTH_NAMES_PAT})\.?\s*[-/.,\s]+\s*(\d{{2}}|\d{{4}})$",
    re.IGNORECASE,
)
_RE_MON_D_Y = re.compile(
    rf"^({_MONTH_NAMES_PAT})\.?\s+(\d{{1,2}})\s*,?\s+(\d{{2}}|\d{{4}})$",
    re.IGNORECASE,
)
_RE_YM = re.compile(r"^(\d{4})\s*[-/.]\s*(\d{1,2})$")
_RE_MY = re.compile(r"^(\d{1,2})\s*[-/.]\s*(\d{2}|\d{4})$")
_RE_MON_Y = re.compile(
    rf"^({_MONTH_NAMES_PAT})\.?\s*[-/.\s]+\s*(\d{{2}}|\d{{4}})$",
    re.IGNORECASE,
)

# Regex for scanning date candidates inside free OCR text
_DATE_TOKEN_PAT = (
    rf"(?:"
    # YYYY-MM-DD / YYYY/MM/DD / YYYY.MM.DD
    rf"(?:19|20)\d{{2}}\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*(?:0?[1-9]|[12]\d|3[01])"
    rf"|"
    # DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*(?:19|20)\d{{2}}"
    rf"|"
    # DD MON YYYY / DD-MON-YYYY / DD MON YY
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.\s]+{_MONTH_NAMES_PAT}\.?\s*[-/.,\s]+(?:(?:19|20)\d{{2}}|\d{{2}})"
    rf"|"
    # MON DD, YYYY
    rf"{_MONTH_NAMES_PAT}\.?\s+(?:0?[1-9]|[12]\d|3[01])\s*,?\s+(?:(?:19|20)\d{{2}}|\d{{2}})"
    rf"|"
    # MON YYYY / MON-YYYY / MON/YYYY / MON YY
    rf"{_MONTH_NAMES_PAT}\.?\s*[-/.\s]+(?:(?:19|20)\d{{2}}|\d{{2}})"
    rf"|"
    # YYYY-MM / YYYY/MM / YYYY.MM
    rf"(?:19|20)\d{{2}}\s*[-/.]\s*(?:0?[1-9]|1[0-2])"
    rf"|"
    # MM/YYYY / MM / YYYY / MM.YYYY / MM-YYYY
    rf"(?:0?[1-9]|1[0-2])\s*[-/.]\s*(?:19|20)\d{{2}}"
    rf"|"
    # DD/MM/YY
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*\d{{2}}"
    rf"|"
    # MM/YY / MM-YY / MM.YY
    rf"(?:0?[1-9]|1[0-2])\s*[-/.]\s*\d{{2}}"
    rf")"
)

_FULL_DATE_TOKEN_PAT = (
    rf"(?:"
    rf"(?:19|20)\d{{2}}\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*(?:0?[1-9]|[12]\d|3[01])"
    rf"|"
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*(?:19|20)\d{{2}}"
    rf"|"
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.\s]+{_MONTH_NAMES_PAT}\.?\s*[-/.,\s]+(?:(?:19|20)\d{{2}}|\d{{2}})"
    rf"|"
    rf"{_MONTH_NAMES_PAT}\.?\s+(?:0?[1-9]|[12]\d|3[01])\s*,?\s+(?:(?:19|20)\d{{2}}|\d{{2}})"
    rf"|"
    rf"(?:0?[1-9]|[12]\d|3[01])\s*[-/.]\s*(?:0?[1-9]|1[0-2])\s*[-/.]\s*\d{{2}}"
    rf")"
)

_DATE_CANDIDATE_RE = re.compile(
    rf"(?<![A-Za-z0-9])({_DATE_TOKEN_PAT})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

_FULL_DATE_CANDIDATE_RE = re.compile(
    rf"(?<![A-Za-z0-9])({_FULL_DATE_TOKEN_PAT})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

_TRAILING_UNIT_RE = re.compile(
    r"^\s*(?:mg|mcg|ug|µg|μg|gms?|g|ml|l|iu|i\.u\.|mmol|meq|%)\b",
    re.IGNORECASE,
)

_EXPIRY_TAGGED_RE = re.compile(
    rf"(?<![A-Za-z])(?:EXPIRY\s*DATE|EXPIRATION\s*DATE|EXP\.?\s*DATE|"
    rf"EXPIRY|EXPIRATION|USE\s*BY|USE\s*BEFORE|BEST\s*BEFORE|"
    rf"VALID\s*(?:UNTIL|TO|THRU)|EXP\.?|E\s*:)\s*[:.\-#\t ]{{0,6}}(?:\r?\n\s*)?"
    rf"({_DATE_TOKEN_PAT})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

_MFG_OR_NON_EXPIRY_PREFIX_RE = re.compile(
    r"(?:MFG|MFD|MANUF(?:ACTURED)?|PROD(?:UCTION)?|DOM|DOB|DATE\s+OF\s+BIRTH|"
    r"BIRTH\s*DATE|RX\s*DATE|PRESCRIBED|DATED|ISSUED)\s*[:.\-#\s]*$",
    re.IGNORECASE,
)

_RX_DATE_TAGGED_RE = re.compile(
    rf"(?<![A-Za-z])(?:RX\s*DATE|PRESCRIPTION\s*DATE|PRESCRIBED\s*(?:ON|DATE)|"
    rf"DATE\s*OF\s*ISSUE|ISSUE\s*DATE|ISSUED\s*ON|DATED|DATE)\s*[:.\-#\t ]{{0,6}}"
    rf"(?:\r?\n\s*)?({_DATE_TOKEN_PAT})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

_NON_RX_DATE_BEFORE_KEYWORD_RE = re.compile(
    r"(?:EXPIRY|EXPIRATION|EXP\.?|MFG\.?|MFD\.?|MANUF|PROD|BIRTH|DOB)\s*$",
    re.IGNORECASE,
)

_NON_RX_DATE_PREFIX_RE = re.compile(
    r"(?:EXPIRY|EXPIRATION|EXP\.?|USE\s*BY|BEST\s*BEFORE|VALID\s*(?:UNTIL|TO)|"
    r"MFG\.?|MFD\.?|DOB|DATE\s+OF\s+BIRTH|BIRTH\s*DATE)\s*[:.\-#\s]*$",
    re.IGNORECASE,
)


def _expand_year(year_str: str) -> int:
    year = int(year_str)
    if len(year_str) == 2:
        return 2000 + year if year <= 79 else 1900 + year
    return year


def _safe_date(year: int, month: int, day: int) -> date | None:
    if year < 1990 or year > 2100 or not (1 <= month <= 12):
        return None
    max_day = calendar.monthrange(year, month)[1]
    if not (1 <= day <= max_day):
        return None
    return date(year, month, day)


def _month_only_date(year: int, month: int, is_expiry: bool) -> date | None:
    if year < 1990 or year > 2100 or not (1 <= month <= 12):
        return None
    day = calendar.monthrange(year, month)[1] if is_expiry else 1
    return date(year, month, day)


def parse_date_string(raw: str, is_expiry: bool = False) -> date | None:
    """Parse common pharmaceutical and prescription date formats into a ``datetime.date``.

    When the day component is omitted (month/year only) and ``is_expiry=True``,
    resolves to the last day of that month per pharmaceutical expiry convention.
    """
    if not raw or not isinstance(raw, str):
        return None
    cleaned = _LEADING_DATE_LABEL_RE.sub("", raw).strip().rstrip(",.;:")
    cleaned = re.sub(r"\s+", " ", cleaned)
    if not cleaned:
        return None

    # 1. YYYY-MM-DD
    m = _RE_YMD.match(cleaned)
    if m:
        return _safe_date(int(m.group(1)), int(m.group(2)), int(m.group(3)))

    # 2. DD/MM/YYYY or DD/MM/YY (with MM/DD/YYYY fallback if middle > 12)
    m = _RE_DMY.match(cleaned)
    if m:
        first, second, yr = int(m.group(1)), int(m.group(2)), _expand_year(m.group(3))
        if second <= 12:
            parsed = _safe_date(yr, second, first)
            if parsed is not None:
                return parsed
        if first <= 12 and second > 12:
            return _safe_date(yr, first, second)
        return None

    # 3. DD MON YYYY / DD-MON-YY
    m = _RE_D_MON_Y.match(cleaned)
    if m:
        day = int(m.group(1))
        month = _MONTH_MAP.get(m.group(2).lower())
        yr = _expand_year(m.group(3))
        if month:
            return _safe_date(yr, month, day)

    # 4. MON DD, YYYY
    m = _RE_MON_D_Y.match(cleaned)
    if m:
        month = _MONTH_MAP.get(m.group(1).lower())
        day = int(m.group(2))
        yr = _expand_year(m.group(3))
        if month:
            return _safe_date(yr, month, day)

    # 5. YYYY-MM / YYYY/MM / YYYY.MM
    m = _RE_YM.match(cleaned)
    if m:
        return _month_only_date(int(m.group(1)), int(m.group(2)), is_expiry=is_expiry)

    # 6. MM/YYYY / MM-YYYY / MM.YYYY / MM/YY
    m = _RE_MY.match(cleaned)
    if m:
        month = int(m.group(1))
        yr = _expand_year(m.group(2))
        return _month_only_date(yr, month, is_expiry=is_expiry)

    # 7. MON YYYY / MON-YYYY / MON/YYYY / MON YY
    m = _RE_MON_Y.match(cleaned)
    if m:
        month = _MONTH_MAP.get(m.group(1).lower())
        yr = _expand_year(m.group(2))
        if month:
            return _month_only_date(yr, month, is_expiry=is_expiry)

    return None


def extract_expiry_date(text: str) -> tuple[str | None, date | None]:
    """Extract the medicine expiry date from OCR text, prioritizing EXP keywords over MFG."""
    if not text:
        return (None, None)

    # Priority 1: Explicit expiry keywords (EXP, EXPIRY, USE BY, BEST BEFORE, VALID UNTIL, E:)
    for match in _EXPIRY_TAGGED_RE.finditer(text):
        trailing = text[match.end() : match.end() + 12]
        if _TRAILING_UNIT_RE.match(trailing):
            continue
        raw_date = re.sub(r"\s+", " ", match.group(1)).strip()
        parsed = parse_date_string(raw_date, is_expiry=True)
        if parsed is not None:
            return (raw_date, parsed)

    # Priority 2: Fallback to untagged dates, excluding MFG/MFD/PROD/DOB/RX dates
    candidates: list[tuple[str, date]] = []
    for match in _DATE_CANDIDATE_RE.finditer(text):
        trailing = text[match.end() : match.end() + 12]
        if _TRAILING_UNIT_RE.match(trailing):
            continue
        prefix = text[max(0, match.start() - 32) : match.start()]
        if _MFG_OR_NON_EXPIRY_PREFIX_RE.search(prefix):
            continue
        raw_date = re.sub(r"\s+", " ", match.group(1)).strip()
        # Reject suspiciously ambiguous 2-digit MM/YY outside plausible pharma range (2015..2050)
        parsed = parse_date_string(raw_date, is_expiry=True)
        if parsed is None:
            continue
        if _RE_MY.match(raw_date) and len(raw_date.split()[-1]) <= 5:
            if not (2015 <= parsed.year <= 2050):
                continue
        candidates.append((raw_date, parsed))

    if not candidates:
        return (None, None)

    # When both MFG and EXP appear untagged, expiry is the later date
    best_raw, best_date = max(candidates, key=lambda item: item[1])
    return (best_raw, best_date)


def extract_prescription_date(text: str) -> tuple[str | None, date | None]:
    """Extract the prescription issue date from OCR text, excluding DOB and EXP dates."""
    if not text:
        return (None, None)

    # Priority 1: Explicit prescription date keywords
    for match in _RX_DATE_TAGGED_RE.finditer(text):
        before_kw = text[max(0, match.start() - 20) : match.start()]
        if _NON_RX_DATE_BEFORE_KEYWORD_RE.search(before_kw):
            continue
        trailing = text[match.end() : match.end() + 12]
        if _TRAILING_UNIT_RE.match(trailing):
            continue
        raw_date = re.sub(r"\s+", " ", match.group(1)).strip()
        parsed = parse_date_string(raw_date, is_expiry=False)
        if parsed is not None:
            return (raw_date, parsed)

    # Priority 2: First full date (with day, month, year) not preceded by DOB/EXP/MFG
    for match in _FULL_DATE_CANDIDATE_RE.finditer(text):
        trailing = text[match.end() : match.end() + 12]
        if _TRAILING_UNIT_RE.match(trailing):
            continue
        prefix = text[max(0, match.start() - 32) : match.start()]
        if _NON_RX_DATE_PREFIX_RE.search(prefix):
            continue
        raw_date = re.sub(r"\s+", " ", match.group(1)).strip()
        parsed = parse_date_string(raw_date, is_expiry=False)
        if parsed is not None:
            return (raw_date, parsed)

    return (None, None)


# ---------------------------------------------------------------------------
# Batch / lot number extraction
# ---------------------------------------------------------------------------

_BATCH_TAGGED_RE = re.compile(
    r"(?<![A-Za-z])(?:BATCH\s*(?:NO\.?|NUMBER|#)?|B\.?\s*NO\.?|B\s*/\s*N|"
    r"LOT\s*(?:NO\.?|NUMBER|#)?|L\.?\s*NO\.?|L\s*/\s*N|BN|LN)"
    r"\s*(?:[:.#\-]\s*|\s+)([A-Z0-9][A-Z0-9\-/]{2,22})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

# Standalone prefix-attached batch codes like "BN2026A1" or "LOT44819X"
_BATCH_ATTACHED_RE = re.compile(
    r"(?<![A-Za-z0-9])((?:BN|LOT)\d[A-Z0-9\-/]{2,18})(?![A-Za-z0-9])",
    re.IGNORECASE,
)

_BATCH_STOPWORDS = {
    "EXP",
    "EXPIRY",
    "DATE",
    "MFG",
    "MFD",
    "NO",
    "NUMBER",
    "QTY",
    "LOT",
    "BATCH",
    "TAB",
    "TABS",
    "CAP",
    "CAPS",
}


def extract_batch_number(text: str) -> str | None:
    """Extract a medicine batch or lot number from OCR text."""
    if not text:
        return None

    for match in _BATCH_TAGGED_RE.finditer(text):
        code = match.group(1).strip().rstrip(".,;:")
        upper = code.upper()
        if upper in _BATCH_STOPWORDS:
            continue
        if not any(ch.isdigit() for ch in code):
            continue
        return code

    for match in _BATCH_ATTACHED_RE.finditer(text):
        code = match.group(1).strip().rstrip(".,;:")
        if any(ch.isdigit() for ch in code):
            return code

    return None


# ---------------------------------------------------------------------------
# Quantity extraction
# ---------------------------------------------------------------------------

_QTY_LABEL_RE = re.compile(
    r"(?<![A-Za-z])(?:QTY|QUANTITY|DISPENSE|DISP\.?|SUPPLY|TOTAL\s*QTY)"
    r"\s*[:.#\-]?\s*(\d{1,4})(?!\s*(?:mg|mcg|ug|µg|μg|gms?|g|ml|l|iu|i\.u\.|%)\b)\b",
    re.IGNORECASE,
)

_QTY_PACK_RE = re.compile(
    r"(?<![A-Za-z])(?:PACK|BOX|STRIP|BOTTLE|BLISTER)\s+OF\s+(\d{1,4})"
    r"(?!\s*(?:mg|mcg|ug|µg|μg|gms?|g|ml|l|iu|i\.u\.|%)\b)\b",
    re.IGNORECASE,
)

_QTY_COUNT_UNIT_RE = re.compile(
    r"(?<![A-Za-z0-9./])(\d{1,4})\s*(?:tablets?|tabs?\.?|capsules?|caps?\.?|"
    r"vials?|ampoules?|ampules?|amps?\.?|syringes?|pens?|sachets?|"
    r"inhalers?|patches?|cartridges?|packs?|strips?|bottles?|nos?\.?)\b",
    re.IGNORECASE,
)

_QTY_SHORTHAND_RE = re.compile(
    r"(?:(?:^|[\s,(])[xX×#]\s*(\d{1,4})\b|"
    r"(?<!REG\s)(?<!BATCH\s)(?<!LOT\s)(?<!SLMC\s)(?<!MC\s)(?<!TEL\s)(?<!PHONE\s)"
    r"(?<!REF\s)(?<!CASE\s)(?<!BHT\s)(?<!WARD\s)\bNo\.?\s*(\d{1,4})\b)"
    r"(?!\s*(?:mg|mcg|ug|µg|μg|gms?|g|ml|l|iu|i\.u\.|%)\b)",
    re.IGNORECASE,
)


def _valid_qty(val: int) -> bool:
    return 1 <= val <= 5000


def extract_quantity(text: str) -> int | None:
    """Extract prescribed or package medicine quantity without confusing strength values."""
    if not text:
        return None

    for pattern in (_QTY_LABEL_RE, _QTY_PACK_RE, _QTY_COUNT_UNIT_RE):
        for match in pattern.finditer(text):
            qty = int(match.group(1))
            if _valid_qty(qty):
                return qty

    for match in _QTY_SHORTHAND_RE.finditer(text):
        raw_num = match.group(1) or match.group(2)
        if not raw_num:
            continue
        # Guard against preceding ID keywords separated by punctuation
        prefix = text[max(0, match.start() - 16) : match.start()]
        if re.search(
            r"(?:REG|BATCH|LOT|SLMC|MC|TEL|PHONE|REF|ID|CASE|BHT|CLINIC|WARD)\s*\.?\s*$",
            prefix,
            re.IGNORECASE,
        ):
            continue
        qty = int(raw_num)
        if _valid_qty(qty):
            return qty

    return None


# ---------------------------------------------------------------------------
# Doctor name & registration number extraction
# ---------------------------------------------------------------------------

_DOCTOR_NAME_RE = re.compile(
    r"(?<![A-Za-z])(?:Dr\.?|Doctor)\s+([A-Za-z][A-Za-z.\s'-]{1,60})",
    re.IGNORECASE,
)

_DOCTOR_TRAILING_CUT_RE = re.compile(
    r"(?:,|\s+(?:MBBS|MD|MS|FRCP|MRCP|FRCS|PhD|Consultant|Specialist|Oncologist|"
    r"Physician|Haematologist|Hematologist|Cardiologist|Neurologist|SLMC|Reg\.?|MC|"
    r"Tel|Phone|Date|Hospital|Clinic)\b).*$",
    re.IGNORECASE,
)

_DOCTOR_REG_RE = re.compile(
    r"(?<![A-Za-z])(SLMC\s*(?:REG\.?\s*)?(?:NO\.?|#)?|REG(?:ISTRATION)?\.?\s*(?:NO\.?|#)|"
    r"MC\s*(?:REG\.?\s*)?(?:NO\.?|#)?|SLMC)\s*[:.\-#]?\s*([A-Z0-9][A-Z0-9\-/]{2,18})(?![A-Za-z0-9])",
    re.IGNORECASE,
)


def extract_doctor_info(text: str) -> tuple[str | None, str | None]:
    """Extract ``(doctor_name, doctor_registration_number)`` from prescription OCR text."""
    if not text:
        return (None, None)

    doctor_name: str | None = None
    for line in text.splitlines():
        m = _DOCTOR_NAME_RE.search(line)
        if not m:
            continue
        raw_name = m.group(1)
        raw_name = _DOCTOR_TRAILING_CUT_RE.sub("", raw_name)
        raw_name = re.sub(r"\s+", " ", raw_name).strip(" ,.;:-")
        if len(raw_name) >= 2 and any(ch.isalpha() for ch in raw_name):
            doctor_name = f"Dr. {raw_name}"
            break

    reg_number: str | None = None
    for m in _DOCTOR_REG_RE.finditer(text):
        label = m.group(1).strip().upper()
        code = m.group(2).strip().rstrip(".,;:")
        if not any(ch.isdigit() for ch in code):
            continue
        if label.startswith("SLMC") and not code.upper().startswith("SLMC"):
            reg_number = f"SLMC {code}"
        else:
            reg_number = code
        break

    return (doctor_name, reg_number)


# ---------------------------------------------------------------------------
# Medicine candidate extraction (catalog-assisted + heuristic fallback)
# ---------------------------------------------------------------------------

_NON_MEDICINE_WORDS = {
    "patient",
    "name",
    "age",
    "sex",
    "male",
    "female",
    "doctor",
    "hospital",
    "clinic",
    "pharmacy",
    "prescription",
    "date",
    "dated",
    "batch",
    "lot",
    "exp",
    "expiry",
    "mfg",
    "mfd",
    "qty",
    "quantity",
    "dose",
    "dosage",
    "daily",
    "once",
    "twice",
    "thrice",
    "oral",
    "take",
    "after",
    "before",
    "food",
    "meals",
    "morning",
    "night",
    "store",
    "keep",
    "away",
    "children",
    "below",
    "room",
    "temperature",
    "warning",
    "caution",
    "slmc",
    "reg",
    "registration",
    "signature",
    "address",
    "phone",
    "tel",
    "capsule",
    "capsules",
    "tablet",
    "tablets",
    "injection",
    "solution",
    "syrup",
    "suspension",
    "powder",
    "inhaler",
    "cream",
    "ointment",
    "vial",
    "syringe",
    "pack",
    "strip",
    "box",
    "months",
    "days",
    "weeks",
    "years",
    "for",
    "use",
    "only",
    "each",
    "contains",
    "film",
    "coated",
    "hard",
    "soft",
    "manufactured",
    "marketed",
    "imported",
    "distributed",
    "sri",
    "lanka",
    "colombo",
    "kandy",
    "national",
    "cancer",
    "institute",
}

_RX_PREFIX_RE = re.compile(r"^\s*(?:Rx|R/)\s*[:.\-]?\s*", re.IGNORECASE)


def _generate_candidate_phrases(lines: list[str]) -> list[str]:
    """Generate clean 1- to 3-word candidate phrases from OCR lines for catalog lookup."""
    phrases: list[str] = []
    seen: set[str] = set()

    def _add(phrase: str) -> None:
        cleaned = re.sub(r"\s+", " ", phrase).strip(" -.,:;()[]{}")
        alpha_count = sum(1 for ch in cleaned if ch.isalpha())
        if alpha_count < 3:
            return
        words = cleaned.lower().split()
        if all(w in _NON_MEDICINE_WORDS for w in words):
            return
        key = cleaned.lower()
        if key not in seen:
            seen.add(key)
            phrases.append(cleaned)

    for line in lines:
        cleaned_line = _RX_PREFIX_RE.sub("", line).strip()
        if not cleaned_line:
            continue
        # Remove strengths and dosage form words to isolate medicine names
        stripped = _EXTRACT_STRENGTH_RE.sub(" ", cleaned_line)
        stripped = _DOSAGE_FORM_EXTRACT_RE.sub(" ", stripped)
        # Extract alphabetic tokens (allow internal hyphen for names like Co-amoxiclav)
        tokens = re.findall(r"[A-Za-z][A-Za-z\-]{1,}", stripped)
        filtered = [t for t in tokens if t.lower() not in _NON_MEDICINE_WORDS]
        if not filtered:
            continue
        if len(filtered) <= 4:
            _add(" ".join(filtered))
        for n in (3, 2, 1):
            if len(filtered) < n:
                continue
            for idx in range(len(filtered) - n + 1):
                _add(" ".join(filtered[idx : idx + n]))

    return phrases


def extract_medicine_candidates(
    text: str,
    lines: list[str],
    catalog: MedicineCatalog | None = None,
) -> tuple[str | None, str | None]:
    """Extract ``(suggested_generic_name, suggested_brand)`` from OCR text.

    Uses fuzzy catalog matching when ``catalog`` is provided, falling back to a
    lightweight line heuristic when no catalog is available.
    """
    effective_lines = [ln for ln in (lines or text.splitlines()) if ln and ln.strip()]
    if not effective_lines:
        return (None, None)

    phrases = _generate_candidate_phrases(effective_lines)

    if catalog is not None:
        generics = catalog.all_generic_names()
        brands = catalog.all_brand_names()

        best_generic: str | None = None
        best_generic_score = 0.0
        best_brand: str | None = None
        best_brand_score = 0.0

        for phrase in phrases:
            p_low = phrase.lower()
            min_thresh = 0.85 if len(p_low) <= 5 else 0.78

            for g_name in generics:
                score = fuzz.ratio(p_low, g_name.lower()) / 100.0
                if score >= min_thresh and score > best_generic_score:
                    best_generic = g_name
                    best_generic_score = score

            for b_name in brands:
                b_thresh = 0.86 if len(b_name) <= 5 else 0.80
                score = fuzz.ratio(p_low, b_name.lower()) / 100.0
                if score >= b_thresh and score > best_brand_score:
                    best_brand = b_name
                    best_brand_score = score

            # Also consult catalog.match_medicine_name for aliases / salt forms
            entry, entry_score = catalog.match_medicine_name(phrase, threshold=min_thresh)
            if entry is not None and entry_score > best_generic_score:
                # Check if the phrase matched a brand specifically
                entry_brands = tuple(getattr(entry, "example_brands", ())) + tuple(
                    getattr(entry, "brands", ())
                )
                matched_brand = next(
                    (
                        b
                        for b in entry_brands
                        if fuzz.ratio(p_low, b.lower()) / 100.0 >= 0.80
                    ),
                    None,
                )
                if matched_brand:
                    if entry_score > best_brand_score:
                        best_brand = matched_brand
                        best_brand_score = entry_score
                else:
                    best_generic = entry.generic_name
                    best_generic_score = entry_score

        if best_generic is None and best_brand is not None:
            mapped = catalog.lookup_brand_to_generic(best_brand)
            if mapped:
                best_generic = mapped

        return (best_generic, best_brand)

    # Fallback heuristic without catalog: look for Rx line or line with a strength
    for line in effective_lines:
        if _RX_PREFIX_RE.match(line) or _EXTRACT_STRENGTH_RE.search(line):
            candidate_line = _RX_PREFIX_RE.sub("", line)
            strength_match = _EXTRACT_STRENGTH_RE.search(candidate_line)
            if strength_match and strength_match.start() > 0:
                candidate_line = candidate_line[: strength_match.start()]
            candidate_line = _DOSAGE_FORM_EXTRACT_RE.sub(" ", candidate_line)
            tokens = [
                t
                for t in re.findall(r"[A-Za-z][A-Za-z\-]{2,}", candidate_line)
                if t.lower() not in _NON_MEDICINE_WORDS
            ]
            if tokens:
                return (" ".join(tokens[:2]), None)

    return (None, None)
