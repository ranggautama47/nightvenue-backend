# Provisional `train_v3.candidate.jsonl` Exclusions Report

All excluded records remain untouched in their original source files.

## 1. Cross-Split Leakage Exclusion (2 records)

Source: `ml-service/data/chat/candidates/qwen_negatives_contrastive.jsonl`

| ID | Intent | Lang | Source | Text | Reason |
|---|---|---|---|---|---|
| `qwen-inv-001a` | `MINIMUM_SPEND` | `id` | `synthetic` | `minimum spend VIP berapa?` | Near-duplicate cross-split leakage against `val_accept_b2.jsonl` `va-0745` (`"Minimum spend berapa?"`, pairwise cosine `0.8674`, corpus prior scan `0.8950`). |
| `qwen-inv-001b` | `MINIMUM_SPEND` | `id` | `synthetic` | `halo, minimum spend VIP berapa?` | Paired invariance record for `qwen-inv-001a`; excluded to keep invariance pairs intact. |

## 2. Seven PM HOLD Records (7 records)

Source: `ml-service/data/chat/candidates/qwen_negatives_contrastive.jsonl`  
Preserved separately in: `ml-service/data/chat/candidates/qwen_neutral_acknowledgement_hold.jsonl`

- `qwen-neg-001`
- `qwen-neg-002`
- `qwen-neg-003`
- `qwen-neg-004`
- `qwen-neg-009`
- `qwen-neg-014`
- `qwen-neg-018`

## 3. Separate Arena AI Boundary Artifact (30 records — NOW INCLUDED in `train_v3_1220.candidate.jsonl`)

Source: `ml-service/data/chat/candidates/grok_oos_boundary_greeting_farewell_thanks_v1.jsonl` (`grok-oos-bnd-001` through `grok-oos-bnd-030`, all `OUT_OF_SCOPE`, SHA-256 `f979a6033302e7ee374b4e3514a431c402740262596003fa316aaa56aeb89814`).

- Excluded from the earlier `1,190`-row `train_v3.candidate.jsonl`.
- Included in `train_v3_1220.candidate.jsonl` (`1,220` total, `311` OOS = `25.4918%`).
- Source file remains untouched.
