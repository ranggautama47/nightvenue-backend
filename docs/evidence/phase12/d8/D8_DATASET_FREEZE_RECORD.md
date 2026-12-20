# D8 Dataset Freeze Record

- Dataset ID: `NIGHTVENUE-PHASE12-D8-RETROSPECTIVE`
- Version: `1.0.0`
- Freeze date: `2026-12-20`
- Question count: `30`
- Canonical dataset: `d8_dataset_v1.json`
- Fixture manifest: `d8_fixture_manifest_v1.json`
- Status: **FROZEN FOR PAIRED RETROSPECTIVE EVALUATION WITH REVIEW LIMITATIONS**
- Baseline commit: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`
- PR1 commit: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`

## Freeze semantics

The exact bytes of `d8_dataset_v1.json` are the canonical evaluation question set. The CSV is a human-readable derived copy and is not authoritative. Any change to a question, label, expected fact, clarification, or failure/data-gap category requires a new dataset version and new SHA-256. Do not edit v1.0.0 after evaluation begins.

## Approval record

- Owner: requested completion of label review, dataset freeze, SHA-256, and final D8 reporting in this conversation (2026-12-20).
- PM: approved the corrected 30-row dataset and fixture policy on 2026-12-20.
- Label review: Copilot agent review supplied by Owner; exact model/version NOT VERIFIED.
- Dataset author: Antigravity; exact model/version NOT VERIFIED.
- Evaluator: Qwen QA proposed; execution identity/version and conflict check must be recorded before running.
- PR1 implementation tool: OpenCode, per project record; exact model/version NOT VERIFIED.

## Critical limitation

This is a **retrospective** dataset, not a pre-PR1 baseline. Dataset freeze does not mean D8 evaluation has been executed or accepted. Baseline-vs-PR1 execution remains mandatory before PR2 authorization.

## Acceptance reporting

Do not define an arbitrary aggregate accuracy threshold. Report every row, classifier result, backend result, and failure category. Treat `MISSING_FAQ_INFORMATION` as a data-gap category when the system truthfully discloses absent information. Highlight every BR-24 violation and every unsupported/invented fact separately.
