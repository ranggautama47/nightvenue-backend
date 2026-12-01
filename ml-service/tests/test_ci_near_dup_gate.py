"""Unit tests for scripts/ci_near_dup_gate.py."""

from __future__ import annotations

import pytest

from scripts.ci_near_dup_gate import (
    APPROVED_PAIR,
    decide,
    decide_with_heldout,
    parse_heldout_status,
    parse_heldout_violations,
    parse_pairs,
)


def test_parse_and_decide_approved_only(capsys) -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "near-duplicate pairs: 1 (threshold 0.85, TF-IDF char_wb 2-4, train vs val)\n"
    )
    pairs = parse_pairs(stdout)
    assert pairs == {APPROVED_PAIR}
    assert decide(1, pairs) == 0
    captured = capsys.readouterr()
    assert "tr-0723" in captured.out
    assert "va-0861" in captured.out


def test_decide_extra_pair_fails() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "NEAR_DUPLICATE train=tr-0001 val=va-0002 cosine=0.8800\n"
    )
    pairs = parse_pairs(stdout)
    assert decide(1, pairs) != 0


def test_decide_none_clean_passes() -> None:
    pairs = parse_pairs("near-duplicate pairs: 0\n")
    assert pairs == set()
    assert decide(0, pairs) == 0


def test_parse_garbage_raises() -> None:
    with pytest.raises(ValueError):
        parse_pairs("NEAR_DUPLICATE malformed line without fields\n")


def test_decide_error_exit_code_fails() -> None:
    assert decide(2, set()) != 0
    assert decide(1, set()) != 0


def test_parse_and_decide_heldout_zero_exceptions() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "HELDOUT_VIOLATION heldout=ho-9001 kind=NEAR_DUPLICATE\n"
        "HELDOUT_STATUS violations=1\n"
    )
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert heldout == [("ho-9001", "NEAR_DUPLICATE")]
    assert status == 1
    assert decide_with_heldout(1, pairs, heldout, status) != 0


def test_decide_with_heldout_allows_clean_heldout_with_approved_train_val() -> None:
    stdout = (
        f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} "
        f"val={APPROVED_PAIR[1]} cosine=0.9059\n"
        "HELDOUT_STATUS violations=0\n"
    )
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert heldout == []
    assert status == 0
    assert decide_with_heldout(1, pairs, heldout, status) == 0


def test_parse_heldout_garbage_raises() -> None:
    with pytest.raises(ValueError):
        parse_heldout_violations("HELDOUT_VIOLATION malformed line\n")


def test_parse_heldout_status_missing_returns_none() -> None:
    stdout = "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
    assert parse_heldout_status(stdout) is None


def test_parse_heldout_status_malformed_returns_none() -> None:
    stdout = "HELDOUT_STATUS violations=notanumber\n"
    assert parse_heldout_status(stdout) is None


def test_parse_heldout_status_valid_returns_count() -> None:
    stdout = "HELDOUT_STATUS violations=3\n"
    assert parse_heldout_status(stdout) == 3


def test_parse_heldout_status_zero_returns_zero() -> None:
    stdout = "HELDOUT_STATUS violations=0\n"
    assert parse_heldout_status(stdout) == 0


def test_gate_heldout_status_missing_fails() -> None:
    stdout = "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status is None
    assert decide_with_heldout(1, pairs, heldout, status) != 0


def test_gate_heldout_status_violations_1_with_approved_pair_fails() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "HELDOUT_VIOLATION heldout=ho-9001 kind=EXACT\n"
        "HELDOUT_STATUS violations=1\n"
    )
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 1
    assert decide_with_heldout(1, pairs, heldout, status) != 0


def test_gate_heldout_status_violations_0_with_approved_pair_passes() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "HELDOUT_STATUS violations=0\n"
    )
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 0
    assert decide_with_heldout(1, pairs, heldout, status) == 0


def test_gate_checker_exit_code_2_fails() -> None:
    stdout = "HELDOUT_STATUS violations=0\n"
    pairs = parse_pairs(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 0
    assert decide_with_heldout(2, pairs, heldout, status) != 0
