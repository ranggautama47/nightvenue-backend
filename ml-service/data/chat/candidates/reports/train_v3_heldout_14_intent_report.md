# 14-Intent Heldout Split Plan & Report

**Status:** **HOLD / UNVERIFIED** (no 14-intent heldout dataset currently exists under `ml-service/data/chat/`).

## 1. Current Pool (`train_v3_1220.candidate.jsonl`)

SHA-256: `dd3ffa6750a5d3b451765523f5b65735ed3b0df64c1d0d04d49ca1cbe743d743`

| Intent | Current Pool | Proposed Heldout (Target, *not yet created*) | Remaining Train (*projected*) |
|---|---:|---:|---:|
| `OPENING_HOURS` | 74 | TBD | TBD |
| `VENUE_AREA` | 62 | TBD | TBD |
| `MENU_INFORMATION` | 70 | TBD | TBD |
| `BOTTLE_KEEPING` | 51 | TBD | TBD |
| `MINIMUM_SPEND` | 57 | TBD | TBD |
| `PROMOTION` | 56 | TBD | TBD |
| `TABLE_AVAILABILITY` | 62 | TBD | TBD |
| `RESERVATION` | 100 | TBD | TBD |
| `GENERAL_VENUE_INFORMATION` | 78 | TBD | TBD |
| `ADVANCED_CONVERSATION` | 94 | TBD | TBD |
| `OUT_OF_SCOPE` | 311 | TBD | TBD |
| `GREETING` | 69 | TBD | TBD |
| `FAREWELL` | 67 | TBD | TBD |
| `THANKS` | 69 | TBD | TBD |
| **Total** | **1,220** | **TBD** | **TBD** |

## 2. Anti-Leakage Split Design (Required Before Retraining)

1. Never use any heldout row for training, threshold tuning, or prompt iteration.
2. Cover all 14 intents including `GREETING`, `FAREWELL`, and `THANKS`.
3. Enforce **0 exact**, **0 normalized**, and **0 near-duplicate (`cosine >= 0.85`, TF-IDF `char_wb` 2–4)** matches across `train` vs `val` vs `heldout`.
4. Do not modify frozen validation files (`val.jsonl`, `val_accept.jsonl`, `val_accept_b2.jsonl`) or any frozen heldout.

## 3. Official Validator Dependency (11 → 14 Intents)

Before `scripts.check_chat_leakage` can report **PASS** on a 14-intent dataset and heldout split, ADR-028 must be amended to allow updating:
1. `ml-service/app/chat_text.py` (`INTENTS` tuple + explicit local/non-local sets)
2. `ml-service/app/chat_classify.py` (`IntentName` Literal)
3. `api/src/main/java/com/nightvenue/api/chat/ChatIntent.java` (14 intents + non-ordinal `isLocal()`)
4. `api/src/main/java/com/nightvenue/api/chat/ChatRoutingPolicy.java` & `ChatAnswerService.java`
5. `ml-service/data/chat/LABEL_GUIDE.md`

## 4. Status Summary

| Check | Status |
|---|---|
| 14-intent heldout file present under `ml-service/data/chat/` | **OPEN** (not found) |
| External `nv_heldout_v2/author/heldout_v2.jsonl` approval | **UNVERIFIED** |
| Official validator 14-intent support | **HOLD** (ADR-028) |
| Retraining authorization | **HOLD** |
