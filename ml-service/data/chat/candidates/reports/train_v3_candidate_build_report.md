# `train_v3_1220.candidate.jsonl` Build Report

**Status:** PROVISIONAL CANDIDATE ONLY (not canonical, not frozen, not approved for retraining).  
**Branch:** `feature/chat-greeting-farewell`  
**HEAD:** `c627b9128bd385da51d4650804f3e604641e9032`  
**Output file:** `ml-service/data/chat/candidates/train_v3_1220.candidate.jsonl`  
**Output SHA-256:** `dd3ffa6750a5d3b451765523f5b65735ed3b0df64c1d0d04d49ca1cbe743d743`

## 1. Source Files & SHA-256 Hashes

| Source File | SHA-256 | Rows Contributed |
|---|---|---:|
| `ml-service/data/chat/train_v2.jsonl` | `1966ed9963134e75ccfe7c023b7dfe45f11a2dcd1b0e55136925ef18ca4c055c` (WT CRLF; Git HEAD LF blob `41177db35fac9331e9e0ded94cb298c21f7521d47d6db571db6fdc9b4928f3b6`) | 887 |
| `ml-service/data/chat/candidates/grok_positives_greeting_farewell_thanks.jsonl` | `8b4275373e975a6c0085f651b90d4eeabb93b61a68cf77cdf53f242c21f15a1e` | 201 |
| `ml-service/data/chat/candidates/grok_oos_topup.jsonl` | `26a9180ede07866d5daba7c7d8ece0c22ba669c00aadd74cc0c84514c80a216a` | 64 |
| `ml-service/data/chat/candidates/qwen_negatives_contrastive.jsonl` | `a83d411b2734b8f5df2edfd21ede1ab53abe7e31db73763a6917b3d00f2cd78f` | 38 |
| `ml-service/data/chat/candidates/grok_oos_boundary_greeting_farewell_thanks_v1.jsonl` | `f979a6033302e7ee374b4e3514a431c402740262596003fa316aaa56aeb89814` | 30 |
| **Total** | | **1,220** |

## 2. Four Approved Baseline Label Corrections (Candidate Copy Only)

- `tr-0454`: `OUT_OF_SCOPE` → `GREETING`
- `tr-0456`: `OUT_OF_SCOPE` → `THANKS`
- `tr-0488`: `OUT_OF_SCOPE` → `GREETING`
- `tr-0489`: `OUT_OF_SCOPE` → `THANKS`

## 3. Per-Intent Distribution & OOS Share

| Intent | Count |
|---|---:|
| `ADVANCED_CONVERSATION` | 94 |
| `BOTTLE_KEEPING` | 51 |
| `FAREWELL` | 67 |
| `GENERAL_VENUE_INFORMATION` | 78 |
| `GREETING` | 69 |
| `MENU_INFORMATION` | 70 |
| `MINIMUM_SPEND` | 57 |
| `OPENING_HOURS` | 74 |
| `OUT_OF_SCOPE` | 311 |
| `PROMOTION` | 56 |
| `RESERVATION` | 100 |
| `TABLE_AVAILABILITY` | 62 |
| `THANKS` | 69 |
| `VENUE_AREA` | 62 |
| **Total** | **1,220** |

- `OUT_OF_SCOPE`: **311 / 1,220 = 25.4918%** (target met: 1,220 total, 311 OOS, 25.49%).

## 4. Official Validator Output

Command (from `nightvenue-backend/ml-service`):
```powershell
python -m scripts.check_chat_leakage --train data/chat/candidates/train_v3_1220.candidate.jsonl --val data/chat/val_accept_b2.jsonl --near-dup
```
- `NEAR_DUPLICATE train=tr-0723 val=va-0861 cosine=0.9070` (1 pre-existing pair; 0 new near-duplicates from the 30 Arena AI rows).
- `train total: 1015` (the validator still imports the 11-intent `INTENTS` tuple from `app.chat_text`, rejecting the 205 `GREETING`/`FAREWELL`/`THANKS` rows until ADR-028 is amended; `EXIT=-1`).
- `OUT_OF_SCOPE: 311`, `val total: 296`.

## 5. Status Matrix

| Check | Status |
|---|---|
| `train_v2.jsonl` unmodified (CRLF vs LF only) | **PASS** |
| Target composition (`1,220` total, `311` OOS, `25.4918%`) | **PASS** |
| 30 Arena AI rows verified valid `OUT_OF_SCOPE` | **PASS** |
| 7 HOLD rows & 2 leakage rows excluded | **PASS** |
| Pre-existing `tr-0723` vs `va-0861` (`0.9070`) | **OPEN** |
| Official validator 14-intent support | **HOLD** (ADR-028) |
| 14-intent heldout split | **OPEN / UNVERIFIED** |
| Retraining Model K | **HOLD** |
