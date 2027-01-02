# Adjudication Record — `train_v3_1220.candidate.jsonl`

**Status:** `ADJUDICATED CANDIDATE — PROVISIONAL, NOT FROZEN, NOT CANONICAL.`

This record documents PM adjudication of the proposed 14-intent training candidate under ADR-030 (`DRAFT / PROPOSED`). It is **not** the Owner audit report and is **not** evidence of freeze or final acceptance. Candidate adjudication does not change the candidate JSONL; candidate content and hash must remain unchanged until Owner audit is complete.

## 1. Candidate identity

| Field | Value |
|---|---|
| File | `ml-service/data/chat/candidates/train_v3_1220.candidate.jsonl` |
| Records | 1,220 |
| SHA-256 Git blob (LF) | `dd3ffa6750a5d3b451765523f5b65735ed3b0df64c1d0d04d49ca1cbe743d743` |
| SHA-256 working tree (CRLF) | `eef443ebf1f2de6617cc3f8102761094542bf44c7e82cda9d088ed2e48fd39f8` |
| Line-ending note | The hashes above differ because they represent different byte representations: Git blob content uses LF, while the current working-tree file uses CRLF. After line-ending normalization, the logical JSONL content is the same; the two files are not byte-identical representations. |
| Composition | `887 (train_v2) + 201 (grok_positives) + 64 (grok_oos_topup) + 38 (qwen_negatives_contrastive) + 30 (grok_oos_boundary_v1) = 1,220` |
| `OUT_OF_SCOPE` share | `311 / 1,220 = 25.4918%` |
| Intent classes | 14 proposed under ADR-030 (adds `GREETING`, `FAREWELL`, `THANKS` to the 11-intent historical baseline) |
| Frozen 11-intent baseline preserved | `train_v2.jsonl`, `val.jsonl`, `val_accept.jsonl`, `val_accept_b2.jsonl` unchanged |

## 2. PM decisions

### A. Historical validation policy (final)

`val.jsonl`, `val_accept.jsonl`, and `val_accept_b2.jsonl` are frozen 11-intent validation sets. They are historical diagnostics and reconciliation data only. They are **not** used for 14-intent model evaluation, threshold selection, or final acceptance, and they must never be edited. (Governance recorded in `docs/DECISIONS.md` ADR-030 §4.1.)

Legacy overlap alone does not automatically disqualify a candidate training record. Overlap recording does not modify or delete any historical validation dataset.

### B. Legacy-overlap records (disposition: KEEP)

The following records overlap retired 11-intent validation content. They are retained in the candidate and recorded as legacy 11-intent validation overlap exceptions. These exceptions do not waive zero-leakage requirements for the new 14-intent validation dataset.

Source verification: candidate texts and intents match `ml-service/data/chat/candidates/train_v3_1220.candidate.jsonl` and the candidate source files (`grok_positives_greeting_farewell_thanks.jsonl`, `qwen_negatives_contrastive.jsonl`). In particular, `grok-g-001` is `halo` (not `hai`); `hai` belongs to `tr-0454`.

| Candidate ID | Text | Intent | Historical validation file | Validation record ID | Similarity / cosine | Disposition | Notes |
|---|---|---|---|---|---|---:|---|
| `grok-g-001` | `halo` | `GREETING` | `val.jsonl` | `va-0277` | 1.000000 | KEEP | Raw exact and normalized match; legacy 11-intent validation overlap exception |
| `grok-g-011` | `Selamat malam` | `GREETING` | `val.jsonl` | `va-0279` | 1.000000 | KEEP | Case-normalized match; legacy 11-intent validation overlap exception |
| `grok-g-022` | `selamat malam kak` | `GREETING` | `val.jsonl` | `va-0279` | 0.907934 | KEEP | Near-duplicate; legacy 11-intent validation overlap exception |
| `qwen-inv-007a` | `bisa titip botol?` | `BOTTLE_KEEPING` | `val.jsonl` | `va-0082` | 0.912391 | KEEP | Near-duplicate; legacy 11-intent validation overlap exception |
| `qwen-inv-007b` | `hai sis, bisa titip botol?` | `BOTTLE_KEEPING` | — | — | — | KEEP | Paired invariance record for `qwen-inv-007a`; no direct validation pair is known |

Similarity values are from the existing read-only audit findings (`audit_k14_2a_findings.json`) using the official TF-IDF char_wb 2-4 cosine near-duplicate scan at threshold `>= 0.85`. `qwen-inv-007b` is the invariance partner of `qwen-inv-007a`, not a direct validation match.

Under candidate-ID membership in `train_v2.jsonl`, the four near-duplicate pairs above (`grok-g-001`/`va-0277`, `grok-g-011`/`va-0279`, `grok-g-022`/`va-0279`, `qwen-inv-007a`/`va-0082`) are new overlaps from candidate additions rather than inherited V2 records. They remain KEEP per PM adjudication.

#### Inherited V2 overlaps

All records in this subsection have candidate IDs present in `train_v2.jsonl` and therefore are inherited V2 overlaps against historical 11-intent validation files. These historical overlaps are recorded for traceability; they do not automatically disqualify the candidate records.

| Candidate ID | Text | Intent | Historical validation file | Validation record ID | Similarity / cosine | Source lineage | Disposition | Notes |
|---|---|---|---|---|---:|---|---|---|
| `tr-0723` | `Tolong bayar deposit sekarang.` | `OUT_OF_SCOPE` | `val_accept.jsonl` | `va-0861` | 0.906173 | Inherited (`train_v2.jsonl`) | KEEP | Also in `val_accept_b2.jsonl` at cosine 0.906186; the only pair with an approved historical ADR-024 exception (`ci_near_dup_gate.py` `APPROVED_PAIR`) |
| `tr-0455` | `halo apa kabar` | `OUT_OF_SCOPE` | `val_accept.jsonl` | `va-0890` | 0.854647 | Inherited (`train_v2.jsonl`) | KEEP | Dedup-normalized match; `va-0890` is absent from `val_accept_b2.jsonl` per ADR-024 split construction |
| `tr-0487` | `tell me a joke` | `OUT_OF_SCOPE` | `val_accept.jsonl` | `va-0934` | Below 0.85 not emitted (no near-duplicate pair) | Inherited (`train_v2.jsonl`) | KEEP | Dedup-normalized exact match; `va-0934` is absent from `val_accept_b2.jsonl` per ADR-024 split construction |
| `tr-0871` | `Tutup jam berapa malam ini?` | `OPENING_HOURS` | `val_accept.jsonl` | `va-0670` | 1.000000 | Inherited (`train_v2.jsonl`) | KEEP | Raw exact and normalized match; `va-0670` is absent from `val_accept_b2.jsonl` per ADR-024 split construction |
| `tr-0884` | `Where is the bar?` | `VENUE_AREA` | `val_accept.jsonl` | `va-0698` | 1.000000 | Inherited (`train_v2.jsonl`) | KEEP | Raw exact and normalized match; `va-0698` is absent from `val_accept_b2.jsonl` per ADR-024 split construction |
| `tr-0856` | `Ada mocktail?` | `MENU_INFORMATION` | `val.jsonl` | `va-0058` | 0.951829 | Inherited (`train_v2.jsonl`) | KEEP | Near-duplicate against historical `val.jsonl` |
| `tr-0674` | `Metode pembayaran apa saja yang diterima di tempat ini?` | `GENERAL_VENUE_INFORMATION` | `val.jsonl` | `va-0201` | 0.934307 | Inherited (`train_v2.jsonl`) | KEEP | Near-duplicate against historical `val.jsonl` |
| `tr-0864` | `Aturan berpakaian tamu di sini seperti apa?` | `GENERAL_VENUE_INFORMATION` | `val.jsonl` | `va-0193` | 0.923477 | Inherited (`train_v2.jsonl`) | KEEP | Near-duplicate against historical `val.jsonl` |

Notes on evidence:

- The four `val_accept.jsonl` records excluded from `val_accept_b2.jsonl` (`va-0670`, `va-0698`, `va-0890`, `va-0934`) are documented in `docs/DECISIONS.md` ADR-024 leakage policy as removed because their normalized text matched `train_v2.jsonl`; direct file inspection confirms those IDs are absent from `val_accept_b2.jsonl` and present in `val_accept.jsonl`.
- The ADR-024 near-duplicate exception is specific to `tr-0723` / `va-0861` and is not generalized to any other pair.
- `tr-0487` / `va-0934` is a dedup-normalized exact overlap; it did not meet the near-duplicate cosine threshold (`>= 0.85`) in the existing audit findings, so no cosine is recorded for it here.

### C. Four candidate-only label corrections (PM recommended — Owner acknowledgment pending)

No Owner approval evidence was found in the audit output. Do not claim Owner approval. Status: `PM RECOMMENDED ACCEPT — OWNER ACKNOWLEDGMENT PENDING`.

| ID | Text | Old label | New label | Disposition |
|---|---|---|---|---|
| `tr-0454` | `hai` | `OUT_OF_SCOPE` | `GREETING` | PM RECOMMENDED ACCEPT — OWNER ACKNOWLEDGMENT PENDING |
| `tr-0456` | `makasih ya` | `OUT_OF_SCOPE` | `THANKS` | PM RECOMMENDED ACCEPT — OWNER ACKNOWLEDGMENT PENDING |
| `tr-0488` | `hi there` | `OUT_OF_SCOPE` | `GREETING` | PM RECOMMENDED ACCEPT — OWNER ACKNOWLEDGMENT PENDING |
| `tr-0489` | `thanks` | `OUT_OF_SCOPE` | `THANKS` | PM RECOMMENDED ACCEPT — OWNER ACKNOWLEDGMENT PENDING |

Texts and old labels were verified against `train_v2.jsonl`; new labels were verified against the candidate JSONL. Owner acknowledgment remains pending.

### D. Seven Qwen HOLD records (disposition: EXCLUDE, FINAL)

Neutral acknowledgements such as `ya`, `oke`, `sip`, `ok`, `cheers`, `sukses selalu`, and `oke sip` have no approved target intent in the current 14-intent taxonomy. The seven Qwen HOLD records remain excluded from training. Their exclusion does not constitute an Owner-approved semantic relabeling to OUT_OF_SCOPE or any courtesy intent.

The seven records are `qwen-neg-001`, `qwen-neg-002`, `qwen-neg-003`, `qwen-neg-004`, `qwen-neg-009`, `qwen-neg-014`, and `qwen-neg-018`. The HOLD file `qwen_neutral_acknowledgement_hold.jsonl` is unchanged. Disposition: `EXCLUDE FINAL`; no semantic relabeling.

### E. Existing known exclusions

`qwen-inv-001a` and `qwen-inv-001b` remain excluded from the candidate. Status: `EXCLUDED (unchanged); PM CONFIRMED — REMAIN EXCLUDED FROM THIS CANDIDATE`.

- The exclusion was decided during candidate preparation before ADR-030 §4.1 was added.
- Historical rationale documented in `ml-service/data/chat/candidates/reports/train_v3_candidate_exclusions.md`: cross-split near-duplicate leakage of `qwen-inv-001a` against `val_accept_b2.jsonl` `va-0745` (`"Minimum spend berapa?"`; pairwise cosine `0.8674`, corpus prior scan `0.8950` as reported there), with `qwen-inv-001b` excluded to preserve the invariance pair. `qwen-inv-001b` is the paired invariance record for `qwen-inv-001a`.
- This must not be described as a new decision made under ADR-030 §4.1; ADR-030 §4.1 does not automatically order re-adding either record.
- No candidate change or replacement record is made in this work; both IDs remain absent from `train_v3_1220.candidate.jsonl`.

### F. Count and data rules

- Keep all five records from section B.
- Keep all eight inherited V2 overlap records from the `Inherited V2 overlaps` subsection.
- Keep candidate total at 1,220.
- Do not remove or fabricate replacement rows.
- Do not copy the JSONL to a second filename.
- Candidate content and hash remain unchanged pending Owner audit.
- The candidate is **not frozen** until Owner audit is complete.
