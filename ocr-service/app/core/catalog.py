"""Rare medicines reference catalog and fuzzy matching utilities."""

from __future__ import annotations

import json
import re
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from typing import Any

from rapidfuzz import fuzz, process

_DEFAULT_CATALOG_PATH = Path(__file__).resolve().parents[2] / "data" / "medicines_catalog.json"
_PAREN_RE = re.compile(r"\s*\([^)]*\)\s*")
_NON_ALNUM_EDGE_RE = re.compile(r"^[^a-z0-9]+|[^a-z0-9]+$")
_WHITESPACE_RE = re.compile(r"\s+")


def _normalize_text(value: str) -> str:
    """Normalize medicine or brand text for case-insensitive lookup."""
    lowered = value.strip().lower()
    collapsed = _WHITESPACE_RE.sub(" ", lowered)
    return _NON_ALNUM_EDGE_RE.sub("", collapsed)


def _strip_parenthetical(value: str) -> str:
    """Remove parenthetical annotations such as '(PAH strength)'."""
    return _WHITESPACE_RE.sub(" ", _PAREN_RE.sub(" ", value)).strip()


@dataclass(frozen=True)
class MedicineEntry:
    """Single rare-medicine reference record."""

    id: str
    category: str
    generic_name: str
    dosage_form: str
    example_brands: list[str]
    handling_class: str


class MedicineCatalog:
    """In-memory catalog of rare medicines with brand lookup and fuzzy name matching."""

    def __init__(
        self,
        entries: list[MedicineEntry],
        aliases: dict[str, MedicineEntry] | None = None,
    ) -> None:
        self.entries: list[MedicineEntry] = list(entries)
        self._generic_names: list[str] = []
        self._brand_names: list[str] = []
        self._brand_to_generic: dict[str, str] = {}
        self._candidates: dict[str, MedicineEntry] = {}

        seen_generics: set[str] = set()
        seen_brands: set[str] = set()

        for entry in self.entries:
            norm_generic = _normalize_text(entry.generic_name)
            if norm_generic:
                self._candidates.setdefault(norm_generic, entry)
                if norm_generic not in seen_generics:
                    seen_generics.add(norm_generic)
                    self._generic_names.append(entry.generic_name)

            stripped = _strip_parenthetical(entry.generic_name)
            norm_stripped = _normalize_text(stripped)
            if norm_stripped and norm_stripped != norm_generic:
                self._candidates.setdefault(norm_stripped, entry)

            for brand in entry.example_brands:
                clean_brand = brand.strip()
                norm_brand = _normalize_text(clean_brand)
                if not norm_brand:
                    continue
                self._candidates.setdefault(norm_brand, entry)
                self._brand_to_generic.setdefault(norm_brand, entry.generic_name)
                if norm_brand not in seen_brands:
                    seen_brands.add(norm_brand)
                    self._brand_names.append(clean_brand)

        if aliases:
            for alias_name, entry in aliases.items():
                clean_alias = alias_name.strip()
                norm_alias = _normalize_text(clean_alias)
                if not norm_alias:
                    continue
                self._candidates.setdefault(norm_alias, entry)
                if norm_alias not in seen_generics:
                    seen_generics.add(norm_alias)
                    self._generic_names.append(clean_alias)

        self._candidate_keys: list[str] = list(self._candidates.keys())

    @classmethod
    def load_default(cls, catalog_path: str | None = None) -> "MedicineCatalog":
        """Load the medicines catalog from JSON."""
        path = Path(catalog_path) if catalog_path else _DEFAULT_CATALOG_PATH
        with path.open("r", encoding="utf-8") as fh:
            raw_items: list[dict[str, Any]] = json.load(fh)

        entries: list[MedicineEntry] = []
        aliases: dict[str, MedicineEntry] = {}
        for item in raw_items:
            brands = [
                str(b).strip()
                for b in item.get("example_brands", [])
                if str(b).strip() and str(b).strip().lower() != "various"
            ]
            entry = MedicineEntry(
                id=str(item["id"]).strip(),
                category=str(item.get("category", "")).strip(),
                generic_name=str(item["generic_name"]).strip(),
                dosage_form=str(item.get("dosage_form", "")).strip(),
                example_brands=brands,
                handling_class=str(item.get("handling_class", "")).strip(),
            )
            entries.append(entry)
            for alias in item.get("aliases", []):
                alias_str = str(alias).strip()
                if alias_str:
                    aliases[alias_str] = entry

        return cls(entries=entries, aliases=aliases)

    def all_generic_names(self) -> list[str]:
        """Return all unique generic medicine names (including configured aliases)."""
        return list(self._generic_names)

    def all_brand_names(self) -> list[str]:
        """Return all unique example brand names."""
        return list(self._brand_names)

    def lookup_brand_to_generic(self, brand: str) -> str | None:
        """Map a brand name to its canonical generic name (case-insensitive)."""
        if not brand or not brand.strip():
            return None
        norm = _normalize_text(brand)
        if not norm:
            return None
        return self._brand_to_generic.get(norm)

    def match_medicine_name(
        self,
        query: str,
        threshold: float = 0.75,
    ) -> tuple[MedicineEntry | None, float]:
        """Fuzzy-match a query string against generic names, aliases, and brands.

        Returns ``(entry, score)`` where ``score`` is in ``0.0..1.0``.
        Returns ``(None, 0.0)`` when no candidate reaches ``threshold``.
        """
        if not query or not query.strip() or not self._candidate_keys:
            return None, 0.0

        norm_query = _normalize_text(query)
        if not norm_query:
            return None, 0.0

        exact_entry = self._candidates.get(norm_query)
        if exact_entry is not None:
            return exact_entry, 1.0

        cutoff = max(0.0, min(1.0, threshold)) * 100.0

        def _safe_scorer(s1: str, s2: str, **kwargs: Any) -> float:
            ratio_score = float(fuzz.ratio(s1, s2))
            min_len = min(len(s1), len(s2))
            max_len = max(len(s1), len(s2))
            if min_len < 4 or max_len == 0 or (min_len / max_len) < 0.45:
                return ratio_score
            wratio_score = float(fuzz.WRatio(s1, s2))
            return max(ratio_score, wratio_score)

        best = process.extractOne(
            norm_query,
            self._candidate_keys,
            scorer=_safe_scorer,
            score_cutoff=cutoff,
        )
        if best is None:
            return None, 0.0

        matched_key, raw_score, _ = best
        score = max(0.0, min(1.0, float(raw_score) / 100.0))
        return self._candidates[matched_key], round(score, 4)


@lru_cache
def get_medicine_catalog(catalog_path: str | None = None) -> MedicineCatalog:
    """Return a cached MedicineCatalog instance."""
    return MedicineCatalog.load_default(catalog_path=catalog_path)
