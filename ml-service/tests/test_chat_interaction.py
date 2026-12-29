"""Tests for deterministic bilingual greeting and farewell detection."""

from __future__ import annotations

import pytest

from app.chat_interaction import detect_interaction


@pytest.mark.parametrize(
    ("message", "expected"),
    [
        ("Halo", {"kind": "GREETING", "language": "ID", "salutation": None}),
        ("Hai kak", {"kind": "GREETING", "language": "ID", "salutation": "kak"}),
        ("Selamat malam", {"kind": "GREETING", "language": "ID", "salutation": None}),
        ("Good evening", {"kind": "GREETING", "language": "EN", "salutation": None}),
        ("bye", {"kind": "FAREWELL", "language": "EN", "salutation": None}),
        ("Sampai jumpa", {"kind": "FAREWELL", "language": "ID", "salutation": None}),
        ("Halo, selamat pagi bro!", {"kind": "GREETING", "language": "ID", "salutation": "bro"}),
        ("sis hello", {"kind": "GREETING", "language": "EN", "salutation": "sis"}),
        ("sampai nanti", {"kind": "FAREWELL", "language": "ID", "salutation": None}),
        ("selamat tinggal", {"kind": "FAREWELL", "language": "ID", "salutation": None}),
        ("SELAMAT TINGGAL!", {"kind": "FAREWELL", "language": "ID", "salutation": None}),
        ("pagi", {"kind": "GREETING", "language": "ID", "salutation": None}),
        ("siang", {"kind": "GREETING", "language": "ID", "salutation": None}),
        ("sore", {"kind": "GREETING", "language": "ID", "salutation": None}),
        ("malam", {"kind": "GREETING", "language": "ID", "salutation": None}),
    ],
)
def test_detect_interaction_matches(message: str, expected: dict) -> None:
    assert detect_interaction(message) == expected


@pytest.mark.parametrize(
    "message",
    [
        "Halo kak, minimum spend VIP berapa?",
        "Halo, berapa minimum spend VIP?",
        "Hi, are you open tonight?",
        "Selamat malam, ada meja VIP?",
        "Hello, what promotions do you have?",
        "makasih ya",
        "terima kasih",
        "thank you",
        "thanks",
        "oke",
        "sip",
        "ya",
        "nanti",
        "later",
        "see you later",
        "halo hello",
        "halo bye",
        "halo kak bro",
        "",
        "   ",
    ],
)
def test_detect_interaction_returns_none(message: str) -> None:
    assert detect_interaction(message) is None
