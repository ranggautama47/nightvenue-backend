# NightVenue Docs (v2.2 PM final sync)

Folder ini adalah **satu-satunya sumber kebenaran** untuk desain backend NightVenue. Jangan menyimpan salinan di tempat lain.

## Urutan baca

| # | Berkas | Isi |
|---|---|---|
| 1 | `../CONTEXT.md` | Ringkasan untuk agent (aturan kritis, batas arsitektur) |
| 2 | `PRD.md` | Tujuan, scope, role, aturan bisnis (BR), kebutuhan fungsional (FR) |
| 3 | `DECISIONS.md` | ADR-001..027 + Changelogs v2.1/v2.2; ADR-022 records the approved M3-A/V9 scope and binding M4 contract |
| 4 | `APPLICATION_ARCHITECTURE.md` | Arsitektur, alur kritis, API, keamanan |
| 5 | `DATABASE.md` | Skema, constraint, relasi, seed |
| 6 | `UML.md` | Use case, kelas, sequence, state machine |
| 7 | `PHASES.md` | Fase 0–11 dan DoD terukur |
| 8 | `AI_PERAN.md` | Peran agent, cross-QA, understanding gate |
| - | `prompts/` | Prompt eksekusi per fase untuk agent coding |
| - | `evidence/` | Protokol Phase 10.5, measured evidence Phase 10.6, and acceptance evidence Phase 10.7 (see each file header for scope and limitations) |

## Aturan

1. Perubahan dokumen = commit terpisah dengan pesan `docs: ...`; ADR baru diajukan ke PM sebelum dipakai.
2. `CONTEXT.md` harus identik di repo backend dan frontend. Hanya berkas itu yang diduplikasi.
3. `DESIGN_SYSTEM.md` (frontend) tidak ditulis di sini dan bukan syarat backend.
4. Konflik antar dokumen: berhenti, laporkan ke PM.
