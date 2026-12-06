"""Unit tests for scripts/ci_near_dup_gate.py."""

from __future__ import annotations

import pytest

from scripts.ci_near_dup_gate import (
    _VIOLATION_PREFIXES,
    APPROVED_PAIR,
    decide,
    decide_with_heldout,
    parse_heldout_status,
    parse_heldout_violations,
    parse_other_violations,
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


@pytest.mark.parametrize(
    "bad_cosine",
    ["invalid", "nan", "inf", "-inf", "-0.1", "1.1", "0.80"],
)
def test_parse_pairs_rejects_invalid_cosine(bad_cosine: str) -> None:
    stdout = f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} val={APPROVED_PAIR[1]} cosine={bad_cosine}\n"
    with pytest.raises(ValueError):
        parse_pairs(stdout)


def test_parse_pairs_accepts_valid_cosine() -> None:
    stdout = f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} val={APPROVED_PAIR[1]} cosine=0.9059\n"
    assert parse_pairs(stdout) == {APPROVED_PAIR}


def test_parse_heldout_status_multiple_zero_returns_none() -> None:
    stdout = "HELDOUT_STATUS violations=0\nHELDOUT_STATUS violations=0\n"
    assert parse_heldout_status(stdout) is None


def test_parse_heldout_status_contradictory_zero_then_one_returns_none() -> None:
    stdout = "HELDOUT_STATUS violations=0\nHELDOUT_STATUS violations=1\n"
    assert parse_heldout_status(stdout) is None


def test_parse_heldout_status_contradictory_one_then_zero_returns_none() -> None:
    stdout = "HELDOUT_STATUS violations=1\nHELDOUT_STATUS violations=0\n"
    assert parse_heldout_status(stdout) is None


@pytest.mark.parametrize("prefix", _VIOLATION_PREFIXES)
def test_approved_pair_with_any_other_violation_fails(prefix: str) -> None:
    stdout = (
        f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} val={APPROVED_PAIR[1]} cosine=0.9059\n"
        f"{prefix} sample_detail\n"
    )
    pairs = parse_pairs(stdout)
    other = parse_other_violations(stdout)
    assert decide(1, pairs, other) != 0


@pytest.mark.parametrize(
    "violation_line",
    [
        "LABEL_CONFLICT train=tr-0001 val=va-0002",
        "INVALID_SCHEMA train line 1",
        "DUPLICATE_WITHIN_SPLIT train id=tr-0001",
    ],
)
def test_approved_pair_plus_other_violation_fails(violation_line: str) -> None:
    stdout = (
        f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} val={APPROVED_PAIR[1]} cosine=0.9059\n"
        f"{violation_line}\n"
    )
    pairs = parse_pairs(stdout)
    other = parse_other_violations(stdout)
    assert pairs == {APPROVED_PAIR}
    assert other == [violation_line]
    assert decide(1, pairs, other) != 0


def test_clean_heldout_plus_unrelated_violation_fails() -> None:
    stdout = (
        f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} val={APPROVED_PAIR[1]} cosine=0.9059\n"
        "INVALID_INTENT val line 5\n"
        "HELDOUT_STATUS violations=0\n"
    )
    pairs = parse_pairs(stdout)
    other = parse_other_violations(stdout)
    heldout = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 0
    assert heldout == []
    assert other == ["INVALID_INTENT val line 5"]
    assert decide_with_heldout(1, pairs, heldout, status, other) != 0
