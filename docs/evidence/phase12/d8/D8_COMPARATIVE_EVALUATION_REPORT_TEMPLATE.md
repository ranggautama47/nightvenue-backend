# D8 Comparative Evaluation Report — Template

Date executed: PENDING  
Evaluator: PENDING (record name, model/version, and conflict check)  
Dataset: `NIGHTVENUE-PHASE12-D8-RETROSPECTIVE` v1.0.0  
Baseline: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`  
PR1: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`

## 1. Integrity and environment

| Item | Baseline | PR1 |
|---|---|---|
| Full commit SHA | PENDING | PENDING |
| Dataset SHA-256 | Same frozen hash required | Same frozen hash required |
| Fixture manifest SHA-256 | Same frozen hash required | Same frozen hash required |
| Harness SHA-256 | Same harness required | Same harness required |
| Java/runtime version | PENDING | PENDING |
| PostgreSQL version | PENDING | PENDING |
| Migration result | PENDING | PENDING |
| Fixture setup result | PENDING | PENDING |
| Classifier artifact SHA-256 | Same locked artifact required | Same locked artifact required |
| Model version/configuration/theta | PENDING | Must be identical |

## 2. Run status

Do not fill result counts until execution evidence exists. Mark each track PASS, FAIL, PARTIAL, or BLOCKED.

| Track | Baseline | PR1 | Evidence |
|---|---|---|---|
| A — classifier labels | NOT RUN | Same classifier run, not backend-specific | PENDING |
| B — backend replay using approved gold intent | NOT RUN | NOT RUN | PENDING |
| C — backend replay using identical recorded classifier outputs | NOT RUN | NOT RUN | PENDING |

## 3. Row-level results

Create exactly 30 rows per backend and track. Do not collapse failures into a single score.

| Case | Expected intent | Actual classifier intent | Baseline route/result | PR1 route/result | Failure category | Attribution | Evidence |
|---|---|---|---|---|---|---|---|
| D8-01..D8-30 | PENDING | PENDING | PENDING | PENDING | PENDING | PENDING | PENDING |

## 4. Summary

| Measure | Baseline | PR1 |
|---|---:|---:|
| Rows executed | NOT RUN | NOT RUN |
| Wrong intent | NOT RUN | NOT RUN |
| Wrong area | NOT RUN | NOT RUN |
| Incorrect fact | NOT RUN | NOT RUN |
| Missing clarification | NOT RUN | NOT RUN |
| Unsupported/invented fact | NOT RUN | NOT RUN |
| False-positive area routing | NOT RUN | NOT RUN |
| BR-24 violations | NOT RUN | NOT RUN |
| Missing FAQ data gaps disclosed correctly | NOT RUN | NOT RUN |

No arbitrary aggregate accuracy threshold is defined. Highlight every BR-24 violation and every unsupported/invented factual claim. `MISSING_FAQ_INFORMATION` is a data-gap category, not a failure when the system truthfully discloses that the fact is unavailable.

## 5. Deviations and limitations

Record any blocked migration, harness incompatibility, unavailable classifier artifact, fixture mismatch, runtime error, or missing evidence. Do not silently exclude rows.

## 6. Final disposition

- D8 paired evaluation: NOT COMPLETE until both commits have valid comparable execution evidence.
- PR2-A GO: NOT IMPLIED by this report.
- Owner acceptance: PENDING.
- PM acceptance: PENDING.
