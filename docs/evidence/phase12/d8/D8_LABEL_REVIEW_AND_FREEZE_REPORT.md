# D8 Final Label Review and PM Disposition

Date: 2026-12-20  
Dataset: `NIGHTVENUE-PHASE12-D8-RETROSPECTIVE` v1.0.0  
Status: **PM APPROVED; FROZEN FOR PAIRED RETROSPECTIVE EVALUATION WITH REVIEW LIMITATIONS**

## 1. Review disposition

The 30-question Stage 1B candidate was reviewed against the chat intent contract, label guide, the PM policy decisions, and the Copilot final label review supplied by the Owner. The following corrections have been applied:

1. The terminal suffix rule is explicit and limited to `-nya`, possessive `'s`, `nya`, and `lah`, applied to an area candidate only. At most one listed terminal form is removed. The remaining complete candidate must exactly match an active area. No arbitrary stemming, substring/fuzzy match, global stripping, or VVIP-to-VIP conversion is allowed.
2. D8-14 was changed to `Do any active areas have no minimum spend?` and tests a distinct yes/no property instead of repeating the venue-wide listing request.
3. `MISSING_FAQ_INFORMATION` is a data-gap category, not a failure category, when the correct answer transparently states that the requested detail is absent.
4. D8-24 tests missing VIP Lounge-specific bottle-keeping eligibility without treating a truthful limitation as a failed answer.
5. D8-28 remains a `TABLE_AVAILABILITY` routing probe. The accepted limitation is that current response behavior may summarize statuses across all active areas; the test must not claim the API filters to VIP only.
6. D8-29 is `GENERAL_VENUE_INFORMATION`; D8-30 is `RESERVATION`. Both require transparent disclosure of absent fixture information.
7. `dan`/`and` and `atau`/`or` multi-area inputs require selection of one area in PR2-A. Comparison is outside this dataset's PR2-A scope.

## 2. Row disposition

- D8-01 through D8-02: APPROVE.
- D8-03 through D8-06: APPROVE after explicit suffix policy is encoded.
- D8-07 through D8-13: APPROVE.
- D8-14: CORRECTED and APPROVED.
- D8-15 through D8-23: APPROVE.
- D8-24: APPROVE with `MISSING_FAQ_INFORMATION` in `data_gap_categories`, not `failure_categories`.
- D8-25 through D8-30: APPROVE, with the D8-28 venue-wide status-summary limitation recorded.

The machine-readable canonical dataset contains all 30 rows and exact expected behavior.

## 3. Fixture factual review

`D8-SYNTHETIC-01` is explicitly synthetic and reproducible. It comprises one active test venue, six active tables across four area names, fixed opening hours, and one active bottle-keeping FAQ. No reservation, general-information, or entertainment FAQ is inserted.

The fixture is assembled from separate repository test examples plus explicitly declared synthetic combinations. It is not a real venue, not a production record, and not an existing unified fixture.

Zero minimum spend must be described as **no minimum spend**, not as a price of Rp0. VIP has mixed rows (0, Rp1,000,000, Rp3,000,000); VIP Lounge is Rp7,000,000; Main Floor and Bar Side have no minimum spend.

## 4. Evaluation interpretation

The two commits are:

- Baseline: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`
- PR1: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`

D8 is retrospective because the dataset was not frozen before PR1. The same dataset bytes, fixture values, harness, request settings, and classifier artifact/configuration must be used for both versions.

Report classifier intent predictions separately from backend answer behavior. Where a classifier output is replayed into both backends, replay the identical recorded output. Do not tune Model K, classifier, training/validation/heldout data, or theta. Report row-level outcomes and all failure categories; no arbitrary aggregate accuracy threshold is imposed here. Highlight BR-24 violations and unsupported/invented facts separately.

## 5. Independence and limitations

- Candidate authoring: Antigravity (exact model/version NOT VERIFIED).
- Label review: Copilot agent review supplied by Owner (exact model/version NOT VERIFIED); this reviewer is a separate agent from the reported PR1 implementation tool OpenCode, but model-level independence cannot be independently verified from the available record.
- Dataset approval/freeze: Owner request plus PM disposition, 2026-12-20.
- Evaluator: Qwen QA is the proposed independent evaluation role; exact model/version and conflict check must be recorded in the execution report before evaluation.
- PR1 implementer: OpenCode, as recorded in project context; exact model/version NOT VERIFIED.

The dataset uses prior PR1 test examples as fixture provenance. The reviewer must treat the label guide and approved policy—not PR1 assertions—as the gold-label authority.

## 6. Final status

**Dataset review: APPROVED.**  
**Dataset freeze: COMPLETE for paired retrospective evaluation, with the reviewer/model-identity limitations above.**  
**D8 comparative evaluation: NOT EXECUTED.**  
**D8 overall: IN PROGRESS; NOT COMPLETE.**  
**PR2 authorization: NOT GRANTED by this dataset freeze.**
