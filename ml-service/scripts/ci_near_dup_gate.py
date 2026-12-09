"""CI near-duplicate gate wrapping scripts.check_chat_leakage."""

from __future__ import annotations

import argparse
import math
import os
import re
import subprocess
import sys
from pathlib import Path
from typing import Sequence

APPROVED_PAIR = ("tr-0723", "va-0861")
_PAIR_RE = re.compile(r"^NEAR_DUPLICATE\s+train=(\S+)\s+val=(\S+)\s+cosine=(\S+)$")
_NEAR_DUP_THRESHOLD = 0.85
_HELDOUT_RE = re.compile(
    r"^HELDOUT_VIOLATION\s+heldout=(\S+)\s+kind=(EXACT|NORMALIZED|NEAR_DUPLICATE|LABEL_CONFLICT|ID_COLLISION)$"
)
_HELDOUT_STATUS_RE = re.compile(r"^HELDOUT_STATUS\s+violations=(\d+)$")
_VIOLATION_PREFIXES = (
    "INVALID_SCHEMA",
    "INVALID_JSON",
    "INVALID_ID",
    "INVALID_TEXT_LENGTH",
    "INVALID_TEXT_CONTENT",
    "INVALID_INTENT",
    "INVALID_LANG",
    "INVALID_SOURCE",
    "DUPLICATE_ID",
    "DUPLICATE_ID_CROSS_SPLIT",
    "DUPLICATE_WITHIN_SPLIT",
    "EXACT_CROSS_SPLIT",
    "LABEL_CONFLICT",
)


def parse_other_violations(stdout: str) -> list[str]:
    """Parse non-near-duplicate violation lines from check_chat_leakage output."""
    violations: list[str] = []
    for raw_line in stdout.splitlines():
        line = raw_line.strip()
        if any(line.startswith(prefix) for prefix in _VIOLATION_PREFIXES):
            violations.append(line)
    return violations


def parse_pairs(stdout: str) -> set[tuple[str, str]]:
    """Parse NEAR_DUPLICATE lines from check_chat_leakage output."""
    pairs: set[tuple[str, str]] = set()
    for raw_line in stdout.splitlines():
        line = raw_line.strip()
        if not line.startswith("NEAR_DUPLICATE"):
            continue
        match = _PAIR_RE.match(line)
        if match is None:
            raise ValueError(f"Unparseable NEAR_DUPLICATE line: {line}")
        try:
            cosine = float(match.group(3))
        except ValueError as exc:
            raise ValueError(f"Invalid cosine value in NEAR_DUPLICATE line: {line}") from exc
        if not math.isfinite(cosine) or not (_NEAR_DUP_THRESHOLD <= cosine <= 1.0):
            raise ValueError(f"Out-of-range cosine value in NEAR_DUPLICATE line: {line}")
        pairs.add((match.group(1), match.group(2)))
    return pairs


def decide(
    exit_code: int,
    pairs: set[tuple[str, str]],
    other_violations: Sequence[str] = (),
) -> int:
    """Return 0 if clean or only the approved exception; non-zero otherwise."""
    if other_violations:
        return 1
    if exit_code == 0 and not pairs:
        return 0
    if exit_code == 1 and pairs == {APPROVED_PAIR}:
        print(
            "APPROVED NEAR-DUPLICATE EXCEPTION: "
            f"{APPROVED_PAIR[0]} / {APPROVED_PAIR[1]} (OUT_OF_SCOPE)"
        )
        return 0
    return 1


def parse_heldout_violations(stdout: str) -> list[tuple[str, str]]:
    """Parse HELDOUT_VIOLATION lines from check_chat_leakage output."""
    violations: list[tuple[str, str]] = []
    for raw_line in stdout.splitlines():
        line = raw_line.strip()
        if not line.startswith("HELDOUT_VIOLATION"):
            continue
        match = _HELDOUT_RE.match(line)
        if match is None:
            raise ValueError(f"Unparseable HELDOUT_VIOLATION line: {line}")
        violations.append((match.group(1), match.group(2)))
    return violations


def parse_heldout_status(stdout: str) -> int | None:
    """Parse HELDOUT_STATUS line from check_chat_leakage output.

    Returns the violation count, or None if the line is missing, malformed,
    or appears more than once.
    """
    status_lines = [
        raw_line.strip()
        for raw_line in stdout.splitlines()
        if raw_line.strip().startswith("HELDOUT_STATUS")
    ]
    if len(status_lines) != 1:
        return None
    match = _HELDOUT_STATUS_RE.match(status_lines[0])
    if match is None:
        return None
    try:
        return int(match.group(1))
    except ValueError:
        return None


def decide_with_heldout(
    exit_code: int,
    pairs: set[tuple[str, str]],
    heldout_violations: list[tuple[str, str]],
    heldout_status: int | None = None,
    other_violations: Sequence[str] = (),
) -> int:
    """Zero exceptions for heldout: any heldout violation is a hard failure.

    The approved train-val exception (tr-0723 / va-0861) applies only to
    train-val pairs and must never excuse any violation involving heldout.

    When --heldout is passed to the checker, the checker prints a
    HELDOUT_STATUS line. If that line is missing, malformed, or reports
    violations > 0, or if the checker exits with code 2, this function
    returns non-zero (fail closed).
    """
    if other_violations:
        return 1
    if heldout_violations:
        return 1
    if heldout_status is None:
        return 1
    if heldout_status != 0:
        return 1
    if exit_code == 2:
        return 1
    return decide(exit_code, pairs)


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="python -m scripts.ci_near_dup_gate")
    parser.add_argument("--heldout", help="Optional path to heldout JSONL file")
    args = parser.parse_args(argv)

    ml_service_dir = Path(__file__).resolve().parent.parent
    env = dict(os.environ)
    env["PYTHONPATH"] = str(ml_service_dir)
    cmd = [
        sys.executable,
        "-m",
        "scripts.check_chat_leakage",
        "--train",
        "data/chat/train_v2.jsonl",
        "--val",
        "data/chat/val_accept_b2.jsonl",
        "--near-dup",
    ]
    if args.heldout:
        cmd.extend(["--heldout", args.heldout])
    proc = subprocess.run(
        cmd,
        cwd=str(ml_service_dir),
        env=env,
        capture_output=True,
        text=True,
    )
    if proc.stdout:
        print(proc.stdout, end="")
    if proc.stderr:
        print(proc.stderr, end="", file=sys.stderr)

    try:
        pairs = parse_pairs(proc.stdout)
        other_violations = parse_other_violations(proc.stdout)
        heldout_violations = parse_heldout_violations(proc.stdout)
        heldout_status = parse_heldout_status(proc.stdout) if args.heldout else None
    except ValueError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    if args.heldout:
        return decide_with_heldout(
            proc.returncode, pairs, heldout_violations, heldout_status, other_violations
        )
    return decide(proc.returncode, pairs, other_violations)


if __name__ == "__main__":
    raise SystemExit(main())
