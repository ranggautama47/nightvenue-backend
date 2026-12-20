# D8 Paired Evaluation Protocol (Execution Required)

## Fixed inputs

- Dataset: `d8_dataset_v1.json` (verify its SHA-256 from `SHA256SUMS.txt`).
- Fixture: `d8_fixture_manifest_v1.json`.
- Baseline: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`.
- PR1: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`.
- No LLM credentials.
- No model, classifier, training, validation, heldout, or theta tuning.

## Mandatory pre-run checks

1. Verify both commit objects and record their full SHAs.
2. Use separate disposable PostgreSQL databases and Redis namespaces/instances for each commit.
3. Verify that each commit's migrations apply to an empty database.
4. Verify the same test-only harness can run against both commits without modifying application code.
5. Record harness source hash, Java/runtime versions, database version, environment variables that affect behavior, and fixture setup log hash.
6. Identify the loaded classifier artifact, SHA-256, model version, and exact configuration. If the artifact identity cannot be established, mark classifier evaluation UNVERIFIED; do not silently substitute another model.
7. Record evaluator identity/model/version and conflict-of-interest check. Evaluator must not be the PR1 implementation author or D8 dataset author.

## Evaluation tracks

### Track A — Classifier label evaluation

Submit each of the 30 messages once to the single locked classifier artifact/configuration. Record raw predicted intent, confidence, model version, and any service error. Compare predicted intent with `expected_intent`. Do not tune anything.

### Track B — Backend behavior under gold intent

For each row, replay the approved expected intent through the backend test stub at a deterministic confidence that reaches the relevant ordinary route, except where the specific test is about OOS policy. This isolates backend answer/matching behavior from classifier prediction errors. Document the exact stub response.

### Track C — Backend behavior under actual classifier output

Replay the exact recorded classifier output for each row, unchanged, against both baseline and PR1. This produces a paired end-to-end comparison while keeping classifier input identical between commits.

If the current test harness cannot support a track without product-code changes, report BLOCKED and propose a test-only harness change. Do not change application code to make evaluation pass.

## Per-row result fields

`case_id`, `expected_intent`, `actual_classifier_intent`, `confidence`, `model_version`, `baseline_backend_route`, `baseline_answer_observation`, `baseline_failure_categories`, `pr1_backend_route`, `pr1_answer_observation`, `pr1_failure_categories`, `attribution`, `evidence_ref`.

Allowed attribution values: `CLASSIFIER`, `BASELINE_BACKEND`, `PR1_BACKEND`, `BOTH_BACKENDS`, `FIXTURE_OR_HARNESS`, `UNRESOLVED`.

## Reporting

Report row-level outcomes, total tested cases, fixture and dataset hashes, runner hash, classifier artifact hash, route distributions, all failure categories, and explicit deviations. No arbitrary aggregate accuracy threshold is set by this protocol. `MISSING_FAQ_INFORMATION` remains a data-gap category where truthful abstention is correct, not a failed answer. Any unsupported/invented factual claim or BR-24 violation must be highlighted separately.

## Do not claim

- Do not call this a pre-PR1 baseline.
- Do not claim production accuracy.
- Do not claim D8 complete before both commits are evaluated and the report reviewed.
- Do not authorize PR2 from a dataset freeze alone.
