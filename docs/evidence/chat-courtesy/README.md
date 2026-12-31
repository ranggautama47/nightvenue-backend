# Phrase Provenance Inventory (`feature/chat-courtesy`)

Auditable row-by-row inventory of `_PHRASES` in `ml-service/app/chat_interaction.py` at HEAD `47e252990912eeab06cc9d9147c392dbd95729e0`.

- **Total phrase rows:** 411
- **Unique tuple count:** 411
- **Internal duplicates:** 0
- **Cross-category/language conflicts:** 0
- **N3 status:** **PARTIAL** (39 verified, 372 `UNRESOLVED` pending line-level external Batch 1 / Batch 2 candidate artifact archival in repo)

## Count by Category and Language

| Kind / Language | Count |
|---|---:|
| `GREETING` / `ID` | 92 |
| `GREETING` / `EN` | 52 |
| `FAREWELL` / `ID` | 69 |
| `FAREWELL` / `EN` | 66 |
| `THANKS` / `ID` | 74 |
| `THANKS` / `EN` | 58 |
| **Total** | **411** |

## Count by Provenance Bucket

| Bucket | Count | Evidence Status | Notes |
|---|---:|---|---|
| `PR37_BASE` | 25 | `VERIFIED` | Exact diff match to `commit:6e2fcd6:ml-service/app/chat_interaction.py` |
| `CD07` | 12 | `VERIFIED` | Exact diff match to `commit:b677f71..47e2529:ml-service/app/chat_interaction.py` |
| `MIXED_EXAMPLES` | 2 | `VERIFIED` | `tengkyu`, `tengkiu` (explicitly referenced in CD-06 mixed cases 8 & 12) |
| `UNRESOLVED` | 372 | `UNVERIFIED` | Present in single squashed commit `b677f71` (`6e2fcd6..b677f71`); exact Batch 1 (138) vs Batch 2 (234 standalone) split is not stored as separate tracked candidate files in git |
| **Total** | **411** | | |

See [phrase-provenance.csv](./phrase-provenance.csv) for all 411 rows.
