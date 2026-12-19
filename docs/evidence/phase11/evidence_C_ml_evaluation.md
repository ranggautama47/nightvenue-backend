# Evidence C — ML evaluation

- **Status:** PARTIALLY VERIFIED (repository validation and synthetic forecast evidence exist; blind chat held-out provenance remains incomplete).
- **Repository HEAD:** `9c5f440740b748163c9a51e259843df07c090ee2`.
- **Sources:** `ml-service/reports/chat_classifier_b2_modelk_spec_validation.md`, `ml-service/reports/chat_classifier_b2_validation.md`, `ml-service/reports/evidence_c_forecast_evaluation.md`, and historical held-out decisions in `docs/DECISIONS.md`.

## Chat classifier (hand-labeled portfolio prompts; validation, not blind test)

Model `chat-modelk-lr-d98a37b805f0f770`; train n=887, validation n=296 (LOCAL 169, ADVANCED 19, OOS 108). Validation selected theta, so its metrics are in-sample and not a generalization estimate. Raw 11-class accuracy 0.912162 and macro-F1 0.892131; routed local macro-F1 0.893748; routed OOS recall 0.972222 (105/108), precision 0.954545; false-local rate 0.039370. The source report contains the full 11-class confusion matrix.

Exploratory validation baselines: keyword accuracy 0.591216 / macro-F1 0.560740; length accuracy 0.081081 / macro-F1 0.037606. The keyword list was authored after validation inspection, so it is optimistic; the length baseline is diagnostic. Validation has 296 examples, not an independent blind set.

Historical held-out evidence: v1 failed routed OOS recall at 89/100. v2 was evaluated once outside the repository; the historical document reports pooled 187/200 and routed OOS 98/100, but the evaluation artifact is not in this checkout: held-out v2 is **UNVERIFIED in this repository**. Neither is a production-accuracy claim. The Phase 10.6 benchmark has 11 prompts/provider and is an integration pilot, not classifier-quality evaluation.

## Forecast (synthetic portfolio data)

Dataset: synthetic calendar data, deterministic seed `20260101`; train 84 days, validation 21 days, held-out 21 days; held-out origins 105, 112, 119; horizon 7 days. Source report lists three ingredient profiles and 378 ingredient-day observations. Model: OLS weekday one-hot plus linear trend. Baseline: historical mean for the same weekday. Held-out mean daily MAE (selected model vs baseline): A 34.551 vs 121.205; B 38.413 vs 37.335 (baseline wins); C 2.647 vs 6.640. Source also records per-window MAE and total quantity absolute error. Only three series and three held-out windows were evaluated; synthetic generation is close to OLS assumptions, so this does not establish real-world accuracy or statistical significance.

Data labels: the B2 chat prompts are hand-labeled portfolio examples; the forecast dataset is synthetic. No production accuracy claim is made.

AI model/version: NOT VERIFIED.

11-class confusion matrix for B2 validation (rows actual, columns predicted; taxonomy order; source report values; NOT held-out):

| Actual \ Predicted | OPENING_HOURS | VENUE_AREA | MENU_INFORMATION | BOTTLE_KEEPING | MINIMUM_SPEND | PROMOTION | TABLE_AVAILABILITY | RESERVATION | GENERAL_VENUE_INFORMATION | ADVANCED_CONVERSATION | OUT_OF_SCOPE |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| OPENING_HOURS | 17 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 0 | 0 |
| VENUE_AREA | 0 | 16 | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 1 | 0 |
| MENU_INFORMATION | 0 | 0 | 18 | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| BOTTLE_KEEPING | 0 | 0 | 0 | 17 | 0 | 0 | 0 | 0 | 0 | 0 | 2 |
| MINIMUM_SPEND | 1 | 0 | 0 | 0 | 17 | 0 | 0 | 0 | 0 | 1 | 0 |
| PROMOTION | 0 | 0 | 0 | 0 | 0 | 19 | 0 | 0 | 0 | 0 | 0 |
| TABLE_AVAILABILITY | 0 | 2 | 1 | 0 | 0 | 0 | 15 | 0 | 0 | 1 | 0 |
| RESERVATION | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 18 | 0 | 0 | 1 |
| GENERAL_VENUE_INFORMATION | 0 | 5 | 0 | 0 | 0 | 0 | 0 | 0 | 13 | 0 | 1 |
| ADVANCED_CONVERSATION | 0 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 15 | 2 |
| OUT_OF_SCOPE | 1 | 0 | 1 | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 105 |
