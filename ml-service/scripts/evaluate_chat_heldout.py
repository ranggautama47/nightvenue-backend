"""Evaluate the frozen chat intent classifier on an independent heldout split.

theta is a fixed input, not a selection.
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from fractions import Fraction
from pathlib import Path
from typing import Any, Sequence

from app.chat_baselines import KeywordBaseline
from app.chat_evaluation import evaluate_raw, evaluate_routed, frac_to_json
from app.chat_text import INTENTS
from app.chat_training import (
    DatasetError,
    ModelLoadError,
    dataset_fingerprint,
    load_dataset,
    load_model,
    predict_batch,
)
from scripts.evaluate_chat_classifier import (
    FROZEN_MODEL_VERSION,
    FROZEN_TRAIN_COUNT,
    FROZEN_TRAIN_FINGERPRINT,
)

CANONICAL_PYTHON_VERSION = "3.12.9"
WILSON_Z_95 = 1.959963984540054


def _parse_unit_float(raw: str, *, allow_zero: bool) -> float:
    try:
        value = float(raw)
    except ValueError as exc:
        raise ValueError(f"Invalid numeric value: {raw!r}") from exc
    if not math.isfinite(value):
        raise ValueError(f"Non-finite value: {raw!r}")
    if allow_zero:
        if value < 0.0 or value > 1.0:
            raise ValueError(f"Value must be in [0, 1]: {raw!r}")
    elif value <= 0.0 or value > 1.0:
        raise ValueError(f"Value must be in (0, 1]: {raw!r}")
    return value


def _wilson_95(successes: int, total: int) -> dict[str, float | None]:
    if total <= 0:
        return {"low": None, "high": None}
    z2 = WILSON_Z_95 * WILSON_Z_95
    p_hat = successes / total
    denom = 1.0 + z2 / total
    center = (p_hat + z2 / (2.0 * total)) / denom
    half = (
        WILSON_Z_95
        * math.sqrt((p_hat * (1.0 - p_hat) + z2 / (4.0 * total)) / total)
        / denom
    )
    return {
        "low": round(max(0.0, center - half), 6),
        "high": round(min(1.0, center + half), 6),
    }


def _verify_frozen_identity(model: Any, train_records: list[dict]) -> None:
    if model.model_version != FROZEN_MODEL_VERSION:
        raise ValueError("Identity mismatch: model_version")
    if model.meta.get("modelVersion") != FROZEN_MODEL_VERSION:
        raise ValueError("Identity mismatch: meta.modelVersion")
    if model.meta.get("train_fingerprint") != FROZEN_TRAIN_FINGERPRINT:
        raise ValueError("Identity mismatch: meta.train_fingerprint")
    if len(train_records) != FROZEN_TRAIN_COUNT:
        raise ValueError("Identity mismatch: train record count")
    if dataset_fingerprint(train_records) != FROZEN_TRAIN_FINGERPRINT:
        raise ValueError("Identity mismatch: train_fingerprint")


def _oos_gate(oos_recall: Fraction, oos_recall_min: str | None) -> dict[str, Any]:
    if oos_recall_min is None:
        return {"status": "NOT_EVALUATED", "min_threshold": None}
    _parse_unit_float(oos_recall_min, allow_zero=True)
    min_frac = Fraction(oos_recall_min)
    passed = oos_recall >= min_frac
    return {
        "status": "PASS" if passed else "FAIL",
        "min_threshold": oos_recall_min,
    }


def _build_json_report(
    *,
    theta_raw: str,
    runtime_python: str,
    canonical_runtime: bool,
    model_version: str,
    raw: dict[str, Any],
    routed: dict[str, Any],
    keyword_raw: dict[str, Any],
    wilson_recall: dict[str, dict[str, float | None]],
    misclassified: list[dict[str, str]],
    oos_gate: dict[str, Any],
) -> dict[str, Any]:
    per_class_json = {}
    for intent in INTENTS:
        stats = raw["per_class"][intent]
        per_class_json[intent] = {
            "precision": frac_to_json(stats["precision"]),
            "recall": frac_to_json(stats["recall"]),
            "f1": frac_to_json(stats["f1"]),
            "support": stats["support"],
            "recall_wilson_95": wilson_recall[intent],
        }
    return {
        "benchmark_type": "independent_synthetic_heldout_benchmark",
        "disclaimer": (
            "Independent synthetic heldout benchmark; authored independently and "
            "frozen before evaluation; theta fixed before authoring and not tuned "
            "from these results; synthetic data, NOT a production accuracy estimate."
        ),
        "runtime_python": runtime_python,
        "canonical_runtime": canonical_runtime,
        "runtime_status": "CANONICAL" if canonical_runtime else "NOT CANONICAL",
        "model_version": model_version,
        "theta": theta_raw,
        "n_records": raw["n_records"],
        "oos_gate": oos_gate,
        "raw": {
            "accuracy": frac_to_json(raw["accuracy"]),
            "macro_f1": frac_to_json(raw["macro_f1"]),
            "per_class": per_class_json,
            "confusion_matrix": raw["confusion_matrix"],
        },
        "routed": {
            "local_macro_f1": frac_to_json(routed["local_macro_f1"]),
            "oos_recall": frac_to_json(routed["oos_recall"]),
            "oos_precision": frac_to_json(routed["oos_precision"]),
            "false_local_count": routed["false_local_count"],
            "false_local_rate": frac_to_json(routed["false_local_rate"]),
            "local_route_coverage": frac_to_json(routed["local_route_coverage"]),
            "correct_local_coverage": frac_to_json(routed["correct_local_coverage"]),
            "local_route_precision": frac_to_json(routed["local_route_precision"]),
            "route_counts": routed["route_counts"],
        },
        "keyword_baseline": {
            "raw_accuracy": frac_to_json(keyword_raw["accuracy"]),
            "raw_macro_f1": frac_to_json(keyword_raw["macro_f1"]),
        },
        "misclassified": misclassified,
    }


def _render_markdown(report: dict[str, Any]) -> str:
    lines = [
        "# Chat Classifier Heldout Evaluation",
        "",
        f"- **Benchmark**: {report['disclaimer']}",
        f"- **Runtime Python**: `{report['runtime_python']}` ({report['runtime_status']})",
        f"- **Model Version**: `{report['model_version']}`",
        f"- **Theta (fixed input)**: `{report['theta']}`",
        f"- **Records**: {report['n_records']}",
        f"- **OOS Gate**: {report['oos_gate']['status']}",
        "",
        "## Raw Metrics",
        "",
        f"- Accuracy: {report['raw']['accuracy']['value']}",
        f"- Macro-F1: {report['raw']['macro_f1']['value']}",
        f"- Keyword Baseline Accuracy: {report['keyword_baseline']['raw_accuracy']['value']}",
        f"- Keyword Baseline Macro-F1: {report['keyword_baseline']['raw_macro_f1']['value']}",
        "",
        "## Routed Metrics",
        "",
        f"- Local Macro-F1: {report['routed']['local_macro_f1']['value']}",
        f"- OOS Recall: {report['routed']['oos_recall']['value']}",
        f"- OOS Precision: {report['routed']['oos_precision']['value']}",
        f"- False-Local Rate: {report['routed']['false_local_rate']['value']}",
        f"- Local Coverage: {report['routed']['local_route_coverage']['value']}",
        f"- Route Counts: `{json.dumps(report['routed']['route_counts'], sort_keys=True)}`",
        "",
        "## Misclassified Rows (id, actual, predicted)",
        "",
    ]
    if not report["misclassified"]:
        lines.append("- None")
    else:
        for row in report["misclassified"]:
            lines.append(
                f"- `{row['id']}`: actual=`{row['actual']}`, predicted=`{row['predicted']}`"
            )
    return "\n".join(lines) + "\n"


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="python -m scripts.evaluate_chat_heldout",
        description="Evaluate frozen Model K on an independent heldout split.",
    )
    parser.add_argument("--theta", required=True)
    parser.add_argument("--heldout", required=True)
    parser.add_argument("--train", required=True)
    parser.add_argument("--model-dir", required=True)
    parser.add_argument("--out-md", required=True)
    parser.add_argument("--out-json", required=True)
    parser.add_argument("--oos-recall-min", default=None)
    parser.add_argument("--force", action="store_true")

    try:
        args = parser.parse_args(argv)
        theta_val = _parse_unit_float(args.theta, allow_zero=False)
        if args.oos_recall_min is not None:
            _parse_unit_float(args.oos_recall_min, allow_zero=True)
    except SystemExit as exc:
        return exc.code if isinstance(exc.code, int) else 2
    except ValueError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2

    out_md_path = Path(args.out_md)
    out_json_path = Path(args.out_json)
    if not args.force and (out_md_path.exists() or out_json_path.exists()):
        print("ERROR: output file already exists; pass --force to overwrite", file=sys.stderr)
        return 2

    try:
        train_records = load_dataset(args.train)
        heldout_records = load_dataset(args.heldout)
        model = load_model(args.model_dir)
        _verify_frozen_identity(model, train_records)
    except (DatasetError, ModelLoadError, ValueError, OSError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    runtime_python = sys.version.split()[0]
    canonical_runtime = runtime_python == CANONICAL_PYTHON_VERSION
    print(f"RUNTIME_PYTHON={runtime_python}")
    print(f"CANONICAL_RUNTIME={'true' if canonical_runtime else 'false'}")

    texts = [r["text"] for r in heldout_records]
    true_intents = [r["intent"] for r in heldout_records]
    predictions = predict_batch(model, texts)

    raw = evaluate_raw(true_intents, predictions)
    routed = evaluate_routed(true_intents, predictions, theta_val)

    keyword = KeywordBaseline()
    keyword_preds = [{"intent": keyword.predict(t), "confidence": 1.0} for t in texts]
    keyword_raw = evaluate_raw(true_intents, keyword_preds)

    wilson_recall: dict[str, dict[str, float | None]] = {}
    for intent in INTENTS:
        support = raw["per_class"][intent]["support"]
        recall_frac = raw["per_class"][intent]["recall"]
        tp = round(float(recall_frac) * support) if support > 0 else 0
        wilson_recall[intent] = _wilson_95(tp, support)

    misclassified = [
        {"id": rec["id"], "actual": rec["intent"], "predicted": pred.intent}
        for rec, pred in zip(heldout_records, predictions)
        if rec["intent"] != pred.intent
    ]

    oos_gate = _oos_gate(routed["oos_recall"], args.oos_recall_min)
    report = _build_json_report(
        theta_raw=args.theta,
        runtime_python=runtime_python,
        canonical_runtime=canonical_runtime,
        model_version=model.model_version,
        raw=raw,
        routed=routed,
        keyword_raw=keyword_raw,
        wilson_recall=wilson_recall,
        misclassified=misclassified,
        oos_gate=oos_gate,
    )

    out_json_path.parent.mkdir(parents=True, exist_ok=True)
    out_md_path.parent.mkdir(parents=True, exist_ok=True)
    out_json_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    out_md_path.write_text(_render_markdown(report), encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
