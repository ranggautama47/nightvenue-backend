"""Unit tests for scripts/evaluate_chat_heldout.py using synthetic fixtures."""

from __future__ import annotations

import ast
import json
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import app.chat_evaluation as chat_evaluation
import scripts.evaluate_chat_classifier as eval_classifier
import scripts.evaluate_chat_heldout as heldout_eval
from app.chat_training import Prediction, dataset_fingerprint


@dataclass
class _StubModel:
    model_version: str
    meta: dict[str, Any]


def _write_jsonl(path: Path, records: list[dict]) -> None:
    lines = [json.dumps(r, ensure_ascii=False) for r in records]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def _rec(rid: str, text: str, intent: str) -> dict:
    return {
        "id": rid,
        "text": text,
        "intent": intent,
        "lang": "en",
        "source": "synthetic",
    }


def _setup_stub(monkeypatch, tmp_path: Path, oos_correct: bool = True) -> dict[str, Path]:
    train_path = tmp_path / "train.jsonl"
    heldout_path = tmp_path / "heldout.jsonl"
    model_dir = tmp_path / "model"
    model_dir.mkdir(parents=True, exist_ok=True)
    out_md = tmp_path / "out.md"
    out_json = tmp_path / "out.json"

    train_records = [_rec("tr-1", "When does Quorblat Lounge open?", "OPENING_HOURS")]
    heldout_records = [
        _rec("ho-1", "SECRET_TEXT_QUORBLAT_HOURS", "OPENING_HOURS"),
        _rec("ho-2", "SECRET_TEXT_ZYPHREX_OOS", "OUT_OF_SCOPE"),
    ]
    _write_jsonl(train_path, train_records)
    _write_jsonl(heldout_path, heldout_records)

    fp = dataset_fingerprint(train_records)
    monkeypatch.setattr(heldout_eval, "FROZEN_MODEL_VERSION", "stub-v1")
    monkeypatch.setattr(heldout_eval, "FROZEN_TRAIN_FINGERPRINT", fp)
    monkeypatch.setattr(heldout_eval, "FROZEN_TRAIN_COUNT", len(train_records))

    stub_model = _StubModel(
        model_version="stub-v1",
        meta={"modelVersion": "stub-v1", "train_fingerprint": fp},
    )
    monkeypatch.setattr(heldout_eval, "load_model", lambda _dir: stub_model)

    def _stub_predict(_model, texts):
        preds = []
        for idx, _ in enumerate(texts):
            if idx == 0:
                preds.append(Prediction("OPENING_HOURS", 0.90, "stub-v1"))
            elif oos_correct:
                preds.append(Prediction("OUT_OF_SCOPE", 0.90, "stub-v1"))
            else:
                preds.append(Prediction("OPENING_HOURS", 0.90, "stub-v1"))
        return preds

    monkeypatch.setattr(heldout_eval, "predict_batch", _stub_predict)
    return {
        "train": train_path,
        "heldout": heldout_path,
        "model": model_dir,
        "out_md": out_md,
        "out_json": out_json,
    }


def _base_args(paths: dict[str, Path], theta: str = "0.2663504950761663") -> list[str]:
    return [
        "--theta", theta,
        "--heldout", str(paths["heldout"]),
        "--train", str(paths["train"]),
        "--model-dir", str(paths["model"]),
        "--out-md", str(paths["out_md"]),
        "--out-json", str(paths["out_json"]),
    ]


def test_frozen_constants_match_evaluate_chat_classifier() -> None:
    assert heldout_eval.FROZEN_MODEL_VERSION == eval_classifier.FROZEN_MODEL_VERSION
    assert heldout_eval.FROZEN_TRAIN_FINGERPRINT == eval_classifier.FROZEN_TRAIN_FINGERPRINT
    assert heldout_eval.FROZEN_TRAIN_COUNT == eval_classifier.FROZEN_TRAIN_COUNT


def test_ast_contains_no_select_threshold_or_threshold_candidates() -> None:
    source = Path(heldout_eval.__file__).read_text(encoding="utf-8")
    tree = ast.parse(source)
    forbidden = {"select_threshold", "threshold_candidates"}
    for node in ast.walk(tree):
        if isinstance(node, ast.Name):
            assert node.id not in forbidden
        elif isinstance(node, ast.Attribute):
            assert node.attr not in forbidden
        elif isinstance(node, ast.alias):
            assert node.name not in forbidden


def test_missing_and_invalid_theta_rejected(monkeypatch, tmp_path: Path) -> None:
    paths = _setup_stub(monkeypatch, tmp_path)
    assert heldout_eval.main(_base_args(paths)[2:]) != 0
    for bad in ("0", "1.5", "abc", "-0.1", "nan"):
        assert heldout_eval.main(_base_args(paths, theta=bad)) != 0


def test_theta_verbatim_and_no_select_threshold_called(monkeypatch, tmp_path: Path) -> None:
    paths = _setup_stub(monkeypatch, tmp_path)

    def _boom(*_args, **_kwargs):
        raise AssertionError("threshold selection must never be called")

    monkeypatch.setattr(chat_evaluation, "select_threshold", _boom)
    monkeypatch.setattr(chat_evaluation, "threshold_candidates", _boom)

    theta_str = "0.2663504950761663"
    code = heldout_eval.main(_base_args(paths, theta=theta_str))
    assert code == 0

    json_text = paths["out_json"].read_text(encoding="utf-8")
    md_text = paths["out_md"].read_text(encoding="utf-8")
    assert theta_str in json_text
    assert theta_str in md_text


def test_identity_mismatches_fail_closed_with_no_report(monkeypatch, tmp_path: Path) -> None:
    paths = _setup_stub(monkeypatch, tmp_path)
    monkeypatch.setattr(heldout_eval, "FROZEN_MODEL_VERSION", "wrong-version")
    assert heldout_eval.main(_base_args(paths)) != 0
    assert not paths["out_json"].exists()
    assert not paths["out_md"].exists()

    paths2 = _setup_stub(monkeypatch, tmp_path / "fp")
    (tmp_path / "fp").mkdir(exist_ok=True)
    monkeypatch.setattr(heldout_eval, "FROZEN_TRAIN_FINGERPRINT", "wrong-fp")
    assert heldout_eval.main(_base_args(paths2)) != 0
    assert not paths2["out_json"].exists()

    paths3 = _setup_stub(monkeypatch, tmp_path / "cnt")
    (tmp_path / "cnt").mkdir(exist_ok=True)
    monkeypatch.setattr(heldout_eval, "FROZEN_TRAIN_COUNT", 999)
    assert heldout_eval.main(_base_args(paths3)) != 0
    assert not paths3["out_json"].exists()


def test_no_record_text_leaked_and_misclassified_has_ids_only(
    monkeypatch, tmp_path: Path, capsys
) -> None:
    paths = _setup_stub(monkeypatch, tmp_path, oos_correct=False)
    code = heldout_eval.main(_base_args(paths))
    captured = capsys.readouterr()

    assert code == 0
    json_text = paths["out_json"].read_text(encoding="utf-8")
    md_text = paths["out_md"].read_text(encoding="utf-8")
    for surface in (captured.out, captured.err, json_text, md_text):
        assert "SECRET_TEXT_QUORBLAT_HOURS" not in surface
        assert "SECRET_TEXT_ZYPHREX_OOS" not in surface

    data = json.loads(json_text)
    assert data["misclassified"] == [
        {"id": "ho-2", "actual": "OUT_OF_SCOPE", "predicted": "OPENING_HOURS"}
    ]


def test_runtime_stdout_and_not_canonical_marker(
    monkeypatch, tmp_path: Path, capsys
) -> None:
    paths = _setup_stub(monkeypatch, tmp_path)
    monkeypatch.setattr(heldout_eval.sys, "version", "3.10.12 (main)")
    code = heldout_eval.main(_base_args(paths))
    captured = capsys.readouterr()

    assert code == 0
    assert "RUNTIME_PYTHON=3.10.12" in captured.out
    assert "CANONICAL_RUNTIME=false" in captured.out
    assert "NOT CANONICAL" in paths["out_md"].read_text(encoding="utf-8")


def test_force_required_to_overwrite_existing_outputs(monkeypatch, tmp_path: Path) -> None:
    paths = _setup_stub(monkeypatch, tmp_path)
    assert heldout_eval.main(_base_args(paths)) == 0
    assert heldout_eval.main(_base_args(paths)) != 0
    assert heldout_eval.main(_base_args(paths) + ["--force"]) == 0


def test_oos_recall_min_gate_not_evaluated_pass_and_fail(monkeypatch, tmp_path: Path) -> None:
    paths = _setup_stub(monkeypatch, tmp_path, oos_correct=True)
    assert heldout_eval.main(_base_args(paths)) == 0
    assert json.loads(paths["out_json"].read_text())["oos_gate"]["status"] == "NOT_EVALUATED"

    assert heldout_eval.main(_base_args(paths) + ["--oos-recall-min", "0.90", "--force"]) == 0
    assert json.loads(paths["out_json"].read_text())["oos_gate"]["status"] == "PASS"

    paths_fail = _setup_stub(monkeypatch, tmp_path / "fail", oos_correct=False)
    assert heldout_eval.main(_base_args(paths_fail) + ["--oos-recall-min", "0.90"]) == 0
    assert json.loads(paths_fail["out_json"].read_text())["oos_gate"]["status"] == "FAIL"
