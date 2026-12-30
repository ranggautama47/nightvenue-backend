# Provisional `train_v3` Candidate Leakage Report (`1,220` rows)

**Candidate:** `ml-service/data/chat/candidates/train_v3_1220.candidate.jsonl`  
**SHA-256:** `dd3ffa6750a5d3b451765523f5b65735ed3b0df64c1d0d04d49ca1cbe743d743`  
**Validator:** `python -m scripts.check_chat_leakage --train data/chat/candidates/train_v3_1220.candidate.jsonl --val data/chat/val_accept_b2.jsonl --near-dup`

## 1. Line-Ending Proof on `train_v2.jsonl`

- Working tree SHA-256: `1966ed9963134e75ccfe7c023b7dfe45f11a2dcd1b0e55136925ef18ca4c055c` (`130,318` bytes, `887` CRLF)
- Git `HEAD` blob SHA-256: `41177db35fac9331e9e0ded94cb298c21f7521d47d6db571db6fdc9b4928f3b6` (`129,431` bytes, `0` CRLF)
- Content identical after LF normalization: **TRUE** (difference is line endings only; content unmodified).

## 2. Pre-existing vs New Leakage Findings

| Finding | Source | Type | Cosine | Status |
|---|---|---|---:|---|
| `tr-0723` vs `va-0861` | Pre-existing (`train_v2.jsonl` vs `val_accept_b2.jsonl`) | Near-duplicate | `0.9073` | **OPEN** (pre-existing baseline pair; validation untouched) |
| `qwen-inv-001a` vs `va-0745` | Excluded candidate pair (`qwen-inv-001a` / `qwen-inv-001b`) | Cross-split near-duplicate | `0.8674` pairwise (`0.8950` corpus) | **EXCLUDED** (absent from `train_v3_1220.candidate.jsonl`) |
| 30 Arena AI boundary rows (`grok-oos-bnd-001`–`030`) | New candidate addition | Exact / normalized / near-dup (`>= 0.85`) | `0` matches | **PASS** (no new leakage against `train_v2`, `val`, `val_accept`, `val_accept_b2`, `grok_pos`, `grok_oos`, `qwen_inv`) |
| 6 `THANKS` baseline/Grok pairs (`tr-0456`/`tr-0489` vs Grok) | Same-label variants post-correction | Redundancy | `0.7093`–`0.8156` pairwise (`0.8522`–`0.9113` corpus) | **PASS** (PM retained as same-label variants) |

## 3. Validator Scope Limitation

- Official `scripts.check_chat_leakage` still imports the 11-intent `INTENTS` tuple from `app.chat_text`.
- Because `GREETING` (69), `FAREWELL` (67), and `THANKS` (69) are not yet in `app.chat_text.INTENTS`, the official validator cannot PASS the full 14-intent candidate until ADR-028 is amended and the registry is updated.

## 4. Status Summary

| Check | Status |
|---|---|
| `train_v2.jsonl` unmodified (CRLF vs LF only) | **PASS** |
| Arena AI 30 rows exact/near-dup vs available splits | **PASS** |
| `qwen-inv-001a`/`b` excluded from candidate | **PASS** |
| Pre-existing `tr-0723` vs `va-0861` (`0.9073`) | **OPEN** |
| Official validator 14-intent support | **HOLD** (awaiting ADR-028 amendment) |
| External/approved 14-intent heldout leakage check | **UNVERIFIED** |
