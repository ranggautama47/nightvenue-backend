"""Synthetic three-split (train/val/heldout) leakage and near-duplicate tests."""

from __future__ import annotations

import json
from pathlib import Path

from scripts.check_chat_leakage import main
from scripts.ci_near_dup_gate import (
    APPROVED_PAIR,
    decide_with_heldout,
    parse_heldout_status,
    parse_heldout_violations,
    parse_pairs,
)


def _write_jsonl(path: Path, records: list[dict | str]) -> None:
    lines: list[str] = []
    for record in records:
        lines.append(record if isinstance(record, str) else json.dumps(record, ensure_ascii=False))
    path.write_text("\n".join(lines) + ("\n" if lines else ""), encoding="utf-8")


def _rec(record_id: str, text: str, intent: str = "OPENING_HOURS", lang: str = "en") -> dict:
    return {"id": record_id, "text": text, "intent": intent, "lang": lang, "source": "synthetic"}


def _heldout(record_id: str, text: str, intent: str = "OPENING_HOURS") -> dict:
    return {"id": record_id, "text": text, "intent": intent}


def test_clean_three_split_passes(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    _write_jsonl(
        train,
        [_rec("tr-9001", "What time does Quorblat Lounge open on Friday?", "OPENING_HOURS")],
    )
    _write_jsonl(
        val,
        [_rec("va-9001", "Where is the Zyphrex Terrace VIP balcony located?", "VENUE_AREA")],
    )
    _write_jsonl(
        heldout,
        [_heldout("ho-9001", "How much is the bottle keeping fee for whiskey?", "BOTTLE_KEEPING")],
    )

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 0
    assert "HELDOUT_VIOLATION" not in captured.out


def test_exact_duplicate_train_heldout_fails(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    shared = "What time does Quorblat Lounge open tonight?"
    _write_jsonl(train, [_rec("tr-9001", shared, "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", "Where is Zyphrex Terrace?", "VENUE_AREA")])
    _write_jsonl(heldout, [_heldout("ho-9001", shared, "OPENING_HOURS")])

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout)])
    captured = capsys.readouterr()
    assert code == 1
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=EXACT" in captured.out
    assert "tr-9001" not in captured.out
    assert shared not in captured.out + captured.err


def test_exact_duplicate_val_heldout_fails(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    shared = "Where is Zyphrex Terrace located?"
    _write_jsonl(train, [_rec("tr-9001", "What time does Quorblat Lounge open?", "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", shared, "VENUE_AREA")])
    _write_jsonl(heldout, [_heldout("ho-9001", shared, "VENUE_AREA")])

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout)])
    captured = capsys.readouterr()
    assert code == 1
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=EXACT" in captured.out
    assert "va-9001" not in captured.out
    assert shared not in captured.out + captured.err


def test_normalized_duplicate_train_heldout_fails(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    _write_jsonl(
        train,
        [_rec("tr-9001", "Does Quorblat Lounge have promotions tonight?", "PROMOTION")],
    )
    _write_jsonl(
        val, [_rec("va-9001", "Where is Zyphrex Terrace?", "VENUE_AREA")]
    )
    _write_jsonl(
        heldout,
        [_heldout("ho-9001", "  does   quorblat lounge have promotions tonight  ", "PROMOTION")],
    )

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout)])
    captured = capsys.readouterr()
    assert code == 1
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=NORMALIZED" in captured.out
    assert "tr-9001" not in captured.out


def test_near_duplicate_train_heldout_fails(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    base = "Could you please tell me the exact opening hours for Quorblat Lounge on Saturday?"
    near = "Could you please tell me the exact opening hours for Quorblat Lounge on Sunday?"
    _write_jsonl(train, [_rec("tr-9001", base, "OPENING_HOURS")])
    val_text = "Totally unrelated astronomy question about Jupiter moons."
    _write_jsonl(val, [_rec("va-9001", val_text, "OUT_OF_SCOPE")])
    _write_jsonl(heldout, [_heldout("ho-9001", near, "OPENING_HOURS")])

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 1
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=NEAR_DUPLICATE" in captured.out
    assert "tr-9001" not in captured.out
    assert near not in captured.out + captured.err


def test_near_duplicate_val_heldout_fails(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    base = "Can I reserve a VIP sofa table at Zyphrex Terrace for twelve guests tonight?"
    near = "Can I reserve a VIP sofa table at Zyphrex Terrace for eleven guests tonight?"
    train_text = "Totally unrelated question about baking sourdough bread."
    _write_jsonl(train, [_rec("tr-9001", train_text, "OUT_OF_SCOPE")])
    _write_jsonl(val, [_rec("va-9001", base, "RESERVATION")])
    _write_jsonl(heldout, [_heldout("ho-9001", near, "RESERVATION")])

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 1
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=NEAR_DUPLICATE" in captured.out
    assert "va-9001" not in captured.out


def test_dissimilar_three_split_near_dup_passes(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    train_text = "What time does Quorblat Lounge open on Friday evening?"
    val_text = "Do you offer bottle keeping lockers for regular members?"
    ho_text = "Explain quantum entanglement in superconducting qubits."
    _write_jsonl(train, [_rec("tr-9001", train_text, "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", val_text, "BOTTLE_KEEPING")])
    _write_jsonl(heldout, [_heldout("ho-9001", ho_text, "OUT_OF_SCOPE")])

    code = main(["--train", str(train), "--val", str(val), "--heldout", str(heldout), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 0
    assert "HELDOUT_VIOLATION" not in captured.out


def test_approved_train_val_exception_passes_but_heldout_equivalent_fails() -> None:
    pair_line = (
        f"NEAR_DUPLICATE train={APPROVED_PAIR[0]} "
        f"val={APPROVED_PAIR[1]} cosine=0.9059\n"
    )
    clean = pair_line + "HELDOUT_STATUS violations=0\n"
    assert (
        decide_with_heldout(
            1, parse_pairs(clean), parse_heldout_violations(clean), parse_heldout_status(clean)
        )
        == 0
    )

    dirty = (
        pair_line
        + "HELDOUT_VIOLATION heldout=ho-9001 kind=NEAR_DUPLICATE\n"
        + "HELDOUT_STATUS violations=1\n"
    )
    assert (
        decide_with_heldout(
            1, parse_pairs(dirty), parse_heldout_violations(dirty), parse_heldout_status(dirty)
        )
        != 0
    )


def test_no_heldout_argument_output_and_exit_unchanged(tmp_path, capsys) -> None:
    train, val = tmp_path / "t.jsonl", tmp_path / "v.jsonl"
    _write_jsonl(
        train, [_rec("tr-9001", "What time does Quorblat Lounge open?", "OPENING_HOURS")]
    )
    _write_jsonl(
        val, [_rec("va-9001", "Where is Zyphrex Terrace?", "VENUE_AREA")]
    )

    code = main(["--train", str(train), "--val", str(val), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 0
    assert "HELDOUT" not in captured.out
    expected = (
        "near-duplicate pairs: 0 (threshold 0.85, TF-IDF char_wb 2-4, train vs val)"
    )
    assert expected in captured.out


def test_no_text_in_stdout_stderr_or_detail_out_including_malformed(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    detail = tmp_path / "detail.txt"
    secret = "UNIQUE_SECRET_TEXT_QUORBLAT_991"
    bad_secret = "BAD_JSON_SECRET_ZYPHREX_882"
    _write_jsonl(train, [_rec("tr-9001", secret, "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", "Where is Zyphrex Terrace?", "VENUE_AREA")])
    _write_jsonl(heldout, [_heldout("ho-9001", secret, "OPENING_HOURS"), "{" + bad_secret])

    code = main(
        [
            "--train",
            str(train),
            "--val",
            str(val),
            "--heldout",
            str(heldout),
            "--detail-out",
            str(detail),
        ]
    )
    captured = capsys.readouterr()
    detail_text = detail.read_text(encoding="utf-8")

    assert code == 1
    for text in (captured.out, captured.err, detail_text):
        assert secret not in text
        assert bad_secret not in text
    assert "ho-9001" in detail_text
    assert "tr-9001" in detail_text


def test_missing_heldout_file_exits_two_with_error(tmp_path, capsys) -> None:
    train, val = tmp_path / "t.jsonl", tmp_path / "v.jsonl"
    _write_jsonl(train, [_rec("tr-9001", "Valid train", "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", "Valid val", "VENUE_AREA")])

    code = main(
        ["--train", str(train), "--val", str(val), "--heldout", str(tmp_path / "missing.jsonl")]
    )
    captured = capsys.readouterr()
    assert code == 2
    assert "unreadable file" in captured.err.lower()


def test_detail_out_contains_heldout_peer_split_peer_id_no_text(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    detail = tmp_path / "detail.txt"
    secret = "DETAIL_OUT_SECRET_TEXT_QUORBLAT_777"
    _write_jsonl(train, [_rec("tr-9001", secret, "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", "Where is Zyphrex Terrace?", "VENUE_AREA")])
    _write_jsonl(heldout, [_heldout("ho-9001", secret, "OPENING_HOURS")])

    code = main(
        [
            "--train",
            str(train),
            "--val",
            str(val),
            "--heldout",
            str(heldout),
            "--detail-out",
            str(detail),
        ]
    )
    captured = capsys.readouterr()
    detail_text = detail.read_text(encoding="utf-8")

    assert code == 1
    assert secret not in detail_text
    assert secret not in captured.out + captured.err
    assert "tr-9001" not in captured.out
    assert "peer_id=" not in captured.out
    assert "peer_split=" not in captured.out
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=EXACT" in captured.out
    assert "ho-9001" in detail_text
    assert "peer_split=train" in detail_text
    assert "peer_id=tr-9001" in detail_text
    assert "kind=EXACT" in detail_text
    assert "cosine=" not in detail_text


def test_detail_out_near_duplicate_no_text(tmp_path, capsys) -> None:
    train, val, heldout = tmp_path / "t.jsonl", tmp_path / "v.jsonl", tmp_path / "h.jsonl"
    detail = tmp_path / "detail.txt"
    base = "Could you please tell me the exact opening hours for Quorblat Lounge on Saturday?"
    near = "Could you please tell me the exact opening hours for Quorblat Lounge on Sunday?"
    val_text = "Totally unrelated astronomy question about Jupiter moons."
    _write_jsonl(train, [_rec("tr-9001", base, "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", val_text, "OUT_OF_SCOPE")])
    _write_jsonl(heldout, [_heldout("ho-9001", near, "OPENING_HOURS")])

    code = main(
        [
            "--train",
            str(train),
            "--val",
            str(val),
            "--heldout",
            str(heldout),
            "--near-dup",
            "--detail-out",
            str(detail),
        ]
    )
    captured = capsys.readouterr()
    detail_text = detail.read_text(encoding="utf-8")

    assert code == 1
    assert "HELDOUT_DETAIL" in detail_text
    assert "heldout=ho-9001" in detail_text
    assert "kind=NEAR_DUPLICATE" in detail_text
    assert "peer_split=" in detail_text
    assert "peer_id=" in detail_text
    assert "cosine=" in detail_text
    assert "peer_id=" not in captured.out
    assert "peer_split=" not in captured.out
    for text in (captured.out, captured.err, detail_text):
        assert base not in text
        assert near not in text
    assert "HELDOUT_VIOLATION heldout=ho-9001 kind=NEAR_DUPLICATE" in captured.out


def test_gate_heldout_status_missing_fails(tmp_path, capsys) -> None:
    train, val = tmp_path / "t.jsonl", tmp_path / "v.jsonl"
    _write_jsonl(train, [_rec("tr-9001", "Train text", "OPENING_HOURS")])
    _write_jsonl(val, [_rec("va-9001", "Val text", "VENUE_AREA")])

    code = main(["--train", str(train), "--val", str(val), "--near-dup"])
    captured = capsys.readouterr()
    assert code == 0

    status = parse_heldout_status(captured.out)
    assert status is None


def test_gate_heldout_status_violations_1_with_approved_pair_fails() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "HELDOUT_VIOLATION heldout=ho-9001 kind=EXACT\n"
        "HELDOUT_STATUS violations=1\n"
    )
    pairs = parse_pairs(stdout)
    heldout_v = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 1
    assert decide_with_heldout(1, pairs, heldout_v, status) != 0


def test_gate_heldout_status_violations_0_with_approved_pair_passes() -> None:
    stdout = (
        "NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9059\n"
        "HELDOUT_STATUS violations=0\n"
    )
    pairs = parse_pairs(stdout)
    heldout_v = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 0
    assert decide_with_heldout(1, pairs, heldout_v, status) == 0


def test_gate_checker_exit_code_2_fails() -> None:
    stdout = "HELDOUT_STATUS violations=0\n"
    pairs = parse_pairs(stdout)
    heldout_v = parse_heldout_violations(stdout)
    status = parse_heldout_status(stdout)
    assert status == 0
    assert decide_with_heldout(2, pairs, heldout_v, status) != 0
