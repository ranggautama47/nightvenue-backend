# D8 Track B Report Correction and Adjudication Record

- Record date: 2026-12-21
- Basis: independent review dated 2026-12-20
- Scope: comparison report adjudication only; no Track B rerun and no changes to captured run evidence.

## D8-05 adjudication

D8-05 is FAIL for both baseline and PR1, with `INCORRECT_FACT`, and its delta is SAME. The baseline and PR1 `raw_response_json` values in `D8_TRACK_B_BASELINE_RESULTS.json` and `D8_TRACK_B_PR1_RESULTS.json` are identical broad venue-wide minimum-spend summaries. Neither answers the expected VIP-specific mixed-minimum question after recognizing terminal `-nya`. The previous report's PR1 PASS and IMPROVED judgment was a misclassification. D8-05 is added to the PR1 target-policy gap list.

## Disposition of original embedded judgments

- The original `D8_TRACK_B_PR1_RESULTS.json` remains immutable. Its embedded D8-05 `PASS / IMPROVED` annotation is the original evaluation annotation and is not the corrected adjudication.
- The authoritative corrected judgment is baseline FAIL, PR1 FAIL, delta SAME.
- Both raw D8-05 response bodies are identical broad venue-wide minimum-spend summaries.
- The corrected judgment is based on the captured raw responses and the frozen expected behavior.
- The corrected `D8_TRACK_B_COMPARISON.md` and this adjudication record are authoritative for the corrected interpretation; the embedded result annotations are preserved as originally recorded.
- No raw result, dataset, fixture, or execution log was modified or rerun.

## Corrected aggregate

| Measure | Baseline | PR1 |
|---|---:|---:|
| FAIL | 16 | 6 |
| PASS | 13 | 23 |
| UNRESOLVED | 1 | 1 |

| Delta | Cases |
|---|---:|
| IMPROVED | 10 |
| SAME | 19 |
| UNRESOLVED | 1 |
| WORSE | 0 |

D8-24 remains UNRESOLVED. `MISSING_FAQ_INFORMATION` remains a data-gap classification, not a failure category.

## Provenance and preservation

- Superseded report SHA-256: `61c9baaa38bffadf4360bf678311cd998acdfee251434de072cea9f68cddf66c`
- Corrected report SHA-256: `0341543d703c364494c2ca9c98eeb49da27d3a30ed8013a7eca2f348d1ef752e`
- The original report bytes are not retained as a second file; their exact prior SHA-256 is preserved above and in the checksum manifest's history note.
- Dataset, fixture manifest, raw result JSON, execution logs, stub, runner, and report builder were not edited or regenerated.
- This correction is pending independent re-review. It does not constitute D8 acceptance or authorize PR2-A.
