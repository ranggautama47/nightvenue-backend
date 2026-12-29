"""Deterministic full-message detection for bilingual greetings and farewells."""

from __future__ import annotations

from app.chat_text import normalize_for_dedup

_SALUTATIONS = frozenset({"kak", "bro", "sis"})

_PHRASES: dict[tuple[str, str], tuple[tuple[str, ...], ...]] = {
    ("GREETING", "ID"): (
        ("selamat", "pagi"),
        ("selamat", "siang"),
        ("selamat", "sore"),
        ("selamat", "malam"),
        ("halo",),
        ("hallo",),
        ("hai",),
        ("pagi",),
        ("siang",),
        ("sore",),
        ("malam",),
    ),
    ("GREETING", "EN"): (
        ("good", "morning"),
        ("good", "afternoon"),
        ("good", "evening"),
        ("hello",),
        ("hi",),
        ("hey",),
    ),
    ("FAREWELL", "ID"): (
        ("sampai", "jumpa"),
        ("sampai", "nanti"),
        ("selamat", "tinggal"),
        ("dadah",),
    ),
    ("FAREWELL", "EN"): (
        ("see", "you"),
        ("good", "night"),
        ("bye",),
        ("goodbye",),
    ),
}


def _match_phrases(
    tokens: tuple[str, ...], phrases: tuple[tuple[str, ...], ...]
) -> bool:
    """Return True if tokens consist of exactly 1 or 2 phrases from phrases."""
    n = len(tokens)
    if n == 0:
        return False
    for p1 in phrases:
        if tokens == p1:
            return True
        if n > len(p1) and tokens[: len(p1)] == p1:
            rest = tokens[len(p1) :]
            for p2 in phrases:
                if rest == p2:
                    return True
    return False


def detect_interaction(message: str) -> dict[str, str | None] | None:
    """Detect a full-message greeting or farewell with at most one salutation.

    Matches 1-2 phrases of the same kind and language, plus at most one optional
    salutation (kak|bro|sis) before or after. Anything else returns None.
    """
    normalized = normalize_for_dedup(message)
    if not normalized:
        return None
    tokens = tuple(normalized.split())

    candidates: list[tuple[tuple[str, ...], str | None]] = [(tokens, None)]
    if len(tokens) >= 2 and tokens[0] in _SALUTATIONS:
        candidates.append((tokens[1:], tokens[0]))
    if len(tokens) >= 2 and tokens[-1] in _SALUTATIONS:
        candidates.append((tokens[:-1], tokens[-1]))

    for core, salutation in candidates:
        for (kind, language), phrases in _PHRASES.items():
            if _match_phrases(core, phrases):
                return {"kind": kind, "language": language, "salutation": salutation}
    return None
