# PR2-B2 Baseline Evaluation — Current Model K Without `lastIntent`

**Date:** 2026-12-23  
**Branch:** `docs/phase12-pr2b2-eval-draft`  
**Base commit:** `26642a201252ed0d0c2d9ff1702ff9c02978fa60`  
**Endpoint:** `http://localhost:8080/api/v1/chat` (`venueId = 2`, Lantern Quarter)  
**Model version:** `chat-modelk-lr-d98a37b805f0f770` (canonical θ `0.2663504950761663` from `application.yml`)  
**Training fingerprint / artifact SHA-256:** `UNVERIFIED` (not exposed by `/api/v1/chat`)  
**Raw observations:** [`baseline-results.jsonl`](./baseline-results.jsonl)

---

## 1. Summary

| Metric | Count |
|---|---:|
| Total unique short requests executed | **20** |
| HTTP 200 responses | **20** (0 transport/rate-limit errors) |
| **CORRECT** (minimum-spend fact returned for intended area) | **0 / 20** |
| Wrong / non-minimum-spend `LOCAL` (`VENUE_AREA`) | **9 / 20** (`NO_MINIMUM_SPEND_ANSWER`) |
| `REFUSED` (`OUT_OF_SCOPE` at `>= θ`) | **7 / 20** |
| `ADVANCED_AI_REQUIRED` (`OUT_OF_SCOPE` `< θ`, `ADVANCED_CONVERSATION` `< θ`, `MENU_INFORMATION` `< θ`) | **4 / 20** |
| LLM invoked | **0 / 20** (no BYOK credentials sent) |
| Classifier unavailable / `FALLBACK` | **0 / 20** |

**18/20 Screening Rule Result:** **0 / 20 CORRECT** (below the 18/20 park threshold).  
This result does **not** automatically authorize PR2-B2 implementation.

---

## 2. Raw Intent & Route Distribution

| Raw Intent | Route | Count | Rescuable under Approved D3 (2026-12-24)? |
|---|---|---:|---|
| `VENUE_AREA` (`>= θ`) | `LOCAL` | 9 | **Potential candidate** (only if eligible single-area continuation under D4) |
| `MENU_INFORMATION` (`< θ`) | `ADVANCED_AI_REQUIRED` | 1 | **No** (below-θ path must not be overridden) |
| `ADVANCED_CONVERSATION` (`< θ`) | `ADVANCED_AI_REQUIRED` | 2 | **No** (`ADVANCED_CONVERSATION` and below-θ paths must not be overridden) |
| `OUT_OF_SCOPE` (`>= θ`) | `REFUSED` | 7 | **No** (BR-24 / approved D3) |
| `OUT_OF_SCOPE` (`< θ`) | `ADVANCED_AI_REQUIRED` | 1 | **No** (BR-24 / approved D3) |

### Key Analytical Finding for PR2-B2 Value
- **8 / 20 (40%)** of short continuation replies are classified as `OUT_OF_SCOPE` by Model K—including **5 of 6 `Bar Side` replies** (`Bar Side`, `Bar Side aja`, `kalau Bar Side?`, `Bar Side dong`, `Bar Side ya`).
- Under approved **D3 (2026-12-24)**, **only the 9 raw `VENUE_AREA >= θ` (`LOCAL`) rows** are potential candidates (subject to D4 single-area and narrow-filler eligibility). `MENU_INFORMATION < θ`, `ADVANCED_CONVERSATION < θ`, and all `OUT_OF_SCOPE` rows must **not** be overridden.
- Earlier draft ceilings of 10/20 or 12/20 are **not active policy** and do not apply under approved D3.
- Meanwhile, **PR2-B1 full-sentence quick replies** already bypass this short-text ambiguity by sending `"Berapa minimum spend area <name>?"`.

---

## 3. Complete Results (20 Unique Short Messages)

| # | Scenario | Case | Message | HTTP | Intent | Confidence | Route | Score |
|---:|---|---|---|---|---|---:|---|---|
| 1 | `B2-S046` | `B2-068` | `VIP` | 200 | `VENUE_AREA` | 0.3575 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 2 | `B2-S047` | `B2-071` | `yang VIP aja` | 200 | `ADVANCED_CONVERSATION` | 0.2651 | `ADVANCED_AI_REQUIRED` | `ADVANCED_AI_REQUIRED` |
| 3 | `B2-S048` | `B2-074` | `VIP aja` | 200 | `OUT_OF_SCOPE` | 0.2483 | `ADVANCED_AI_REQUIRED` | `ADVANCED_AI_REQUIRED` |
| 4 | `B2-S049` | `B2-077` | `kalau VIP?` | 200 | `ADVANCED_CONVERSATION` | 0.2202 | `ADVANCED_AI_REQUIRED` | `ADVANCED_AI_REQUIRED` |
| 5 | `B2-S050` | `B2-080` | `VIP dong` | 200 | `OUT_OF_SCOPE` | 0.6382 | `REFUSED` | `REFUSED` |
| 6 | `B2-S051` | `B2-083` | `area VIP ya` | 200 | `VENUE_AREA` | 0.5861 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 7 | `B2-S052` | `B2-086` | `yang VIP saja` | 200 | `MENU_INFORMATION` | 0.2132 | `ADVANCED_AI_REQUIRED` | `ADVANCED_AI_REQUIRED` |
| 8 | `B2-S053` | `B2-089` | `Main Floor` | 200 | `VENUE_AREA` | 0.5908 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 9 | `B2-S054` | `B2-092` | `yang Main Floor aja` | 200 | `VENUE_AREA` | 0.3279 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 10 | `B2-S055` | `B2-095` | `kalau Main Floor?` | 200 | `VENUE_AREA` | 0.4411 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 11 | `B2-S056` | `B2-098` | `Main Floor dong` | 200 | `OUT_OF_SCOPE` | 0.4747 | `REFUSED` | `REFUSED` |
| 12 | `B2-S057` | `B2-101` | `area Main Floor` | 200 | `VENUE_AREA` | 0.8199 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 13 | `B2-S058` | `B2-104` | `Main Floor ya` | 200 | `VENUE_AREA` | 0.5467 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 14 | `B2-S059` | `B2-107` | `Main Floor saja` | 200 | `VENUE_AREA` | 0.4465 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 15 | `B2-S060` | `B2-110` | `Bar Side` | 200 | `OUT_OF_SCOPE` | 0.4872 | `REFUSED` | `REFUSED` |
| 16 | `B2-S061` | `B2-113` | `Bar Side aja` | 200 | `OUT_OF_SCOPE` | 0.4662 | `REFUSED` | `REFUSED` |
| 17 | `B2-S062` | `B2-116` | `kalau Bar Side?` | 200 | `OUT_OF_SCOPE` | 0.3269 | `REFUSED` | `REFUSED` |
| 18 | `B2-S063` | `B2-119` | `Bar Side dong` | 200 | `OUT_OF_SCOPE` | 0.7277 | `REFUSED` | `REFUSED` |
| 19 | `B2-S064` | `B2-122` | `area Bar Side` | 200 | `VENUE_AREA` | 0.4970 | `LOCAL` | `NO_MINIMUM_SPEND_ANSWER` |
| 20 | `B2-S065` | `B2-125` | `Bar Side ya` | 200 | `OUT_OF_SCOPE` | 0.6006 | `REFUSED` | `REFUSED` |

---

## 4. Safety & Limitations
- **BR-24 preserved:** Zero `OUT_OF_SCOPE` overrides; zero LLM calls.
- **No modifications made:** Original 4 draft artifacts, application source, Model K, θ, BR-24, and DB fixtures were untouched.
- **Limitations:** Small targeted screening set (n=20); not a production accuracy estimate or statistical proof. Training fingerprint and FastAPI build identity remain `UNVERIFIED` from `/api/v1/chat`. No BYOK headers were sent.
- **Open decisions (snapshot as of 2026-12-23; superseded 2026-12-24):** At baseline time, D2–D5 were unresolved and PR2-B2 implementation was unauthorized. See Section 6 for the current 2026-12-24 status.

---

## 5. Addendum — Ceiling Under PM-Recommended Guard (2026-12-23; historical snapshot, superseded 2026-12-24)

Under the PM-recommended guard (continuation applies only to raw `VENUE_AREA >= θ`, one active area in the current venue, approved filler list; none when classifier is down), the potential candidate count is **9 / 20**. These 9 rows are **candidates only**, not measured PR2-B2 results.

- **Area split of the 9 `VENUE_AREA` candidates:** VIP **2**, Main Floor **6**, Bar Side **1**.
- 7 of the 9 candidates are in areas with `minimum_spend = 0`, so the potential user value is limited.
- **Governance status (snapshot 2026-12-23; superseded 2026-12-24):** D2–D5 `PM RECOMMENDED (2026-12-23) - PENDING OWNER APPROVAL`; PR2-B2 implementation `NOT AUTHORIZED`; PR2-B2 DoD 4 exception `NOT GRANTED`; Phase 11 `IN PROGRESS`, DoD 4 `OPEN`; frontend `quickReplies`/`lastIntent` consumption `UNVERIFIED`.

---

## 6. Addendum — Authorization Update (2026-12-24)

Superseding the 2026-12-23 authorization status in Section 5 (preserved as history):

- D2–D5: `OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS`
- PR2-B2 implementation: `AUTHORIZED` (scoped Phase 11 DoD 4 exception granted for PR2-B2 implementation and merge only via ADR-029)
- Phase 11: `IN PROGRESS`, DoD 4 `OPEN`
- PR3: `NOT AUTHORIZED`
- Frontend `quickReplies`/`lastIntent` consumption: `UNVERIFIED`
