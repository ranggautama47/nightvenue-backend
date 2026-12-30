# PHASES — NightVenue

Pendamping: `PRD.md` (FR/BR), `DECISIONS.md`, `AI_PERAN.md`, `CONTEXT.md`. Rencana ini **target**, bukan komitmen kalender (ADR-017). Aturan potong ada di bagian 4.

Setiap fase: satu atau lebih PR; penulis ≠ reviewer; test hijau; output test dilampirkan; PR bertanda kritis wajib dibaca dan dapat dijelaskan Owner (human understanding gate).

---

## 1. Ringkasan

| Fase | Fokus                                      | Tier | Review     | Status                                      |
| ---- | ------------------------------------------ | :--: | ---------- | ------------------------------------------- |
| 0    | Dokumentasi, keputusan, konteks            |  —   | PM + Owner | PARTIAL                                     |
| 1    | Fondasi repo, CI, spike hosting, pin versi |  1   | Standar    | PARTIAL                                     |
| 2    | Skema dasar, seed, BusinessDateService     |  1   | Standar    | IMPLEMENTED - TESTED LOCALLY                |
| 3    | Auth dan role                              |  1   | Kritis     | IMPLEMENTED - TESTED LOCALLY                |
| 4    | Katalog, resep, inventory, ledger          |  1   | Kritis     | IMPLEMENTED - TESTED LOCALLY                |
| 5    | Order, item, Stock-at-Order, VOID          |  1   | Kritis     | PARTIAL                                     |
| 6    | Pembayaran dan webhook                     |  1   | Kritis     | IN PROGRESS - M6 pending closure            |
| 7    | Bottle keeping                             |  1   | Kritis     | IN PROGRESS — pending owner full regression |
| 8 | Cashier shift | 1 | Kritis | IN PROGRESS — implementation and targeted tests completed; full regression and PR approval pending |
| 9 | ML forecasting | 2 | Kritis (evaluasi) | IN PROGRESS — implementation merged to main; remote CI and final PM acceptance unverified |
| 10 | Hybrid chat | 2 | Kritis (privasi key) | CLOSED WITH ACCEPTED DEVIATIONS |
| 11 | Bukti, hardening, README | — | PM + Owner | IN PROGRESS — EVIDENCE REVIEW (2026-12-19) |
| 12 | Chat UX & Domain Conversation | 2 | Kritis | IN PROGRESS — PR1 (#24), PR2-A (#28), and post-merge fix (#29) merged; PR2-B1 merged (#30); Owner-run focused (181) and full (1,188; 7 skipped) Maven suites BUILD SUCCESS; Claude QA PASS WITH NON-BLOCKING FINDINGS (review independence limited); B1 PR CI 4/4 success; endpoint Model K verification PASS (owner-provided runtime report, not independently reproduced; archived at `docs/evidence/phase12/pr2b1-runtime/report.md`, cases R1–R12); PR2-B2 design and evaluation preparation REOPENED by Owner (2026-12-23); D2–D5 OWNER APPROVED (2026-12-24), PM verdict GO WITH CONDITIONS; implementation AUTHORIZED with scoped DoD 4 exception (PR2-B2 only); merged PR #34 (d3af880, 2026-12-24), #35 (1bb4820, 2026-12-26), #36 (dcfe67f, 2026-12-28), and #37 (e7f888e, 2026-12-30); Runtime B2 with actual Model K remains UNVERIFIED-in-repo; frontend lastIntent/quickReplies remain UNVERIFIED; PR3 not authorized |

Status di atas merujuk checklist tiap fase. Status Fase 8 tidak diubah oleh pembaruan ini. Ringkasan Fase 9 direkonsiliasi pada 2026-12-16 dengan bagian detail: status `IN PROGRESS` dipertahankan, sedangkan remote CI verification dan final PM acceptance tetap `UNVERIFIED`. Fase 10 ditutup pada 2026-12-15 dengan ACCEPTED WITH DEVIATIONS: sub-fase 10.1 dan 10.2 (Round A sampai D) diterima PM; sub-fase 10.3 merged ke `main` lewat PR #17 (merge `6814c01`); sub-fase 10.4 merged lewat PR #18 (merge `66f3347`); sub-fase 10.5 merged lewat PR #19 (merge `0cd5b7c8`). Heldout v1 10.6-B dievaluasi sekali dan gagal routed OOS recall 89/100; remediation training/validation sudah selesai, sedangkan heldout v2 sudah dibuat dan dievaluasi satu kali di luar repositori (PASS_TEKNIS_WITH_DEVIATIONS). Sub-fase 10.6 berstatus ACCEPTED_WITH_DEVIATIONS; sub-fase 10.7 ditutup dengan ACCEPTED WITH DEVIATIONS. Phase 11 tetap IN PROGRESS dan DoD 4 tetap terbuka. Pengecualian DoD 4 tercatat secara terbatas untuk PR1, PR2-A, PR2-B1, PR2-B2 (per 2026-12-24) dan PR #37 (2026-12-30) melalui ADR-028/ADR-029; masing-masing hanya berlaku pada scope yang disetujui di addendum terkait. Pengecualian PR #37 khusus implementasi dan merge, tidak berlaku otomatis untuk PR berikutnya, dan tidak berlaku untuk PR3. Deployment publik serta health check pasca-deployment tetap wajib; Phase 11 tidak ditutup oleh pengecualian ini. Phase 12 tetap IN PROGRESS: PR1 (#24) merged; PR2-A (#28) dan post-merge fix (#29) merged; PR2-B1 merged lewat PR #30 dengan CI PR 4/4 success; verifikasi endpoint Model K PASS (berdasarkan laporan runtime yang diberikan Owner, belum direproduksi secara independen; diarsipkan di `docs/evidence/phase12/pr2b1-runtime/report.md`, kasus R1–R12). PR2-B2 design reopened 2026-12-23 (previously DEFERRED by PM 2026-12-22); D2–D5 OWNER APPROVED (2026-12-24), PM verdict GO WITH CONDITIONS; implementation AUTHORIZED with scoped DoD 4 exception (PR2-B2 only). PR3 tetap NOT AUTHORIZED. Fondasi shift (buka shift dan stale `OPEN → MANAGER_REVIEW`) sudah masuk Fase 6 dan dibuktikan `ShiftIntegrationTests`; itu bukan checklist Fase 8. Status Fase 0, 1, 2, 3, 4, dan 5 diturunkan dari bukti Butir di bawah; item yang tidak dapat diverifikasi ditandai eksplisit, bukan diasumsikan.

Pemetaan minggu (target): M1 = Fase 0–2 (+ awal 3); M2 = Fase 3–5; M3 = Fase 6–8; M4 = Fase 9–11.

---

## 2. Rincian Fase

### Fase 0 — Dokumentasi

**DoD**

- [ ] `PRD`, `AI_PERAN`, `PHASES`, `APPLICATION_ARCHITECTURE`, `DATABASE`, `UML`, `DECISIONS`, `CONTEXT` konsisten (audit lintas-berkas lulus) - NOT VERIFIED: no evidence located
- [x] Open decision OD-3 s.d. OD-11 punya jawaban atau default tertulis - Evidence: `docs/PRD.md:403-411` (OD-3..OD-11 dengan default tertulis); commit `8577b51` (OD-3), `91fcc08` (OD-11)
- [ ] PM menyetujui v2.1 dan menyatakan `BACKEND_READY_FOR_PHASE_1 = YES`; Owner membaca DECISIONS - NOT VERIFIED: no evidence located

**Status per jalur**

| Jalur                                 | Syarat                                                                                      | Membuka               |
| ------------------------------------- | ------------------------------------------------------------------------------------------- | --------------------- |
| Dokumentasi inti + arsitektur backend | Audit lintas-berkas lulus, v2.1 disetujui PM                                                | Fase 1 backend        |
| Kontrak desain frontend               | `DESIGN_SYSTEM.md` ditulis DeepSeek, direview Gemini, disetujui PM (**bukan Claude**, OD-8) | Implementasi frontend |

`PHASE_0_FULLY_CLOSED` = kedua jalur selesai. Backend tidak menunggu jalur desain.

### Fase 1 — Fondasi

**Gerbang**: backend mulai setelah `BACKEND_READY_FOR_PHASE_1 = YES`. Skeleton frontend menunggu `DESIGN_SYSTEM.md` disetujui.
**Lingkup**: dua repo, struktur folder, Docker Compose (api, ml-service, postgres, redis), CI dasar (build + test + lint), gitleaks, health check, `.env.example`, salinan `CONTEXT.md`, pin versi (ADR-018), **spike hosting** (ADR-019).
**DoD**

- [ ] `docker compose up` menyalakan seluruh stack lokal - NOT VERIFIED: no execution evidence located
- [ ] CI hijau di kedua repo - NOT VERIFIED: no evidence located
- [x] Versi terpilih tercatat di `CONTEXT.md` - Evidence: `CONTEXT.md:16` (JDK 21, Spring Boot 4.1.2, Maven 3.9.9, Python 3.12, FastAPI 0.162.0, PostgreSQL 17.4-alpine, Redis 7.4.2-alpine); commit `8577b51`
- [ ] Spike hosting menghasilkan keputusan; ADR-019 diperbarui - NOT VERIFIED: no evidence located
- [ ] Tidak ada secret di repo - NOT VERIFIED: no execution evidence located

### Fase 2 — Skema dasar dan seed

**Lingkup**: migrasi tabel Fase 2 (`DATABASE.md` bagian 2), `BusinessDateService` (ADR-001), seeder idempotent, riwayat konsumsi sintetis 90 hari di ledger (`reference_type = SEED`).
**DoD**

- [x] Migrasi berjalan dari DB kosong di Testcontainers - Evidence: `Phase2DatabaseTests.migrationsValidateAndCreatePhaseFiveATables`
- [x] Tabel batas business date lulus (02:30 → hari sebelumnya; 05:59:59 → sebelumnya; 06:00:00 → sama; transisi DST/zona venue diuji) - Evidence: `BusinessDateServiceTests.appliesJakartaCutoffBoundaries`, `springForwardUsesWallClockHours`, `fallBackCutoffBoundaryUsesTheTransitionDate`
- [x] Seeder dijalankan dua kali tanpa duplikat - Evidence: `Phase2DatabaseTests.seederIsIdempotentAndItsLedgerBalances`
- [x] Rantai `balance_after` konsisten dengan stok akhir - Evidence: `Phase2DatabaseTests.seederIsIdempotentAndItsLedgerBalances`, `fixedSeedProducesIdenticalLedgersInTwoFreshDatabases`
- [x] Data sintetis ditandai di dokumentasi - Evidence: `docs/DATABASE.md` bagian 9 "Seed dan Data Sintetis" dan `README.md` "Known limitations"; commit `8577b51`, `216f840`

### Fase 3 — Auth dan role

**FR**: AUTH-01..05. `FR-BD-01` selesai di Fase 2; `FR-BD-02..03` diverifikasi saat tabel bisnis Fase 4/5 dibuat.
**DoD**

- [x] Login, refresh dengan rotasi, reuse terdeteksi → semua sesi dicabut - Evidence: `AuthIntegrationTests.refreshRotatesAndReuseRevokesAllFamiliesAndAudits`
- [x] Refresh token `HttpOnly`; access token dikembalikan di body (penyimpanan hanya di memori FE diverifikasi pada fase frontend) - Evidence: `AuthIntegrationTests.seededDemoCredentialsAuthenticateWithHttpOnlyCookie`, `loginMeAndBadBearerTokensFollowContract`
- [x] Otorisasi role dan scoping venue diuji (akses lintas-venue ditolak) - Evidence: `AuthIntegrationTests.roleChecksAreExplicitAndVenueAssignmentsAreLoadedFromDatabase`, `rolesHaveOnlyTheirExplicitAuthorityAndCustomerHasNoVenues`
- [x] Rate limit pada `/auth/*` - Evidence: `AuthIntegrationTests.rateLimitReturnsProblemAndRetryAfter`, `rateLimitsAreIndependentForLoginRefreshLogoutAndMe`
- [x] Tidak ada password/token di log - Evidence: `AuthIntegrationTests.sensitiveAuthenticationValuesNeverAppearInCapturedLogs`

### Fase 4 — Katalog, resep, inventory

**FR**: CAT-01..05.
**DoD**

- [x] CRUD produk, bahan, resep; satu lokasi BAR per venue ditegakkan - Evidence: `ProductRecipeIntegrationTests.productAndRecipeEndpointsEnforceRoleMatrix`, `StockLocationIntegrationTests.postgresEnforcesOneBarPerVenueAndNameUniqueness`
- [x] Adjust stok menulis ledger dengan alasan wajib - Evidence: `InventoryIntegrationTests.adjustmentReasonRequired422`, `purchaseInIncreasesQuantityAndWritesLedgerBalanceAfter`
- [x] CHECK stok ≥ 0 diuji di level DB - Evidence: `InventoryIntegrationTests.postgresEnforcesQuantityNonNegativeAndItemUniqueness`, `OrderItemIntegrationTests.directJdbcNegativeQuantityViolatesCheckConstraint`
- [x] Cache menu Redis dengan invalidasi - Evidence: `MenuCacheIntegrationTests.cashierCacheMissPopulatesRedisKey`, `productCreateEvictsCacheForVenue`, `cacheInvalidationOnlyAfterCommitNotOnRollback`

### Fase 5 — Order, Stock-at-Order, VOID

**FR**: POS-01..06, VOID-01..06. **Kritis.**
**DoD**

- [x] Satu order aktif per meja (unique index) diuji - Evidence: `OrderIntegrationTests.databaseEnforcesActiveTableAndOrderNumberUniquenessAndChecks`, `simultaneousOrdersForOneTableProduceOneSuccessAndSevenConflicts`
- [x] Conditional UPDATE; urutan ID asc; rollback penuh saat stok kurang - Evidence: `OrderItemIntegrationTests.insufficientStockRollsBackEverything`, `InventoryConcurrencyTests.internalDeductUsesIngredientIdAscending`, `twoDeductsInOneTransactionSecondFailsFirstRollsBack`
- [x] **Bukti A**: uji konkurensi (N thread, stok terbatas) → stok negatif = 0, jumlah sukses = stok awal / kebutuhan; hasil dilampirkan - Evidence: `OrderItemIntegrationTests.evidenceAConcurrencyContentionOnInventoryRow`, `InventoryConcurrencyTests.fiftyInternalDeductsStockForTenExactlyTenSuccessFortyConflict`
- [x] Idempotency-Key wajib pada buka order (ORDER_OPEN), tambah item, dan VOID; add-item mengunci baris order dan `order_item` dibuat sebelum ledger - Evidence: `OrderIntegrationTests.sameKeyDifferentPayloadReturns422`, `missingAndInvalidHeaderReturn400`; `OrderItemIntegrationTests.replaySameKeyReturnsIdenticalBodyWithoutExtraDeductions`; `OrderLifecycleIntegrationTests.voidValidatesReasonAndIdempotencyHeader`
- [x] VOID whole order: RESTORED vs WASTED, ledger-based exactly-once; SERVE one ORDERED item only for OPEN/PARTIALLY_PAID/PAID parents - Evidence: `OrderLifecycleIntegrationTests.restoredVoidAndServePreserveLedgerAndSnapshots`, `servedItemIsWastedAndServeIsAudited`, `serveParentStatusMatrix`
- [x] VOID idempotency, manager approval precedence, audit, table release and full rollback invariants - Evidence: `OrderLifecycleIntegrationTests.differentKeyDoubleVoidOneSucceedsOneConflicts`, `cashierWastedPrecedenceDoesNotReserveIdempotency`, `cashierApprovalFailureRollsBackReservationAndManagerCanRetry`, `zeroRowTableReleaseRollsBackWholeVoid`
- [ ] Payment guard for PENDING/PAID transactions: deferred to Phase 6. Not implemented in Phase 5C. Update 2026-11-13: delivered in Phase 6 (BR-20); tracked in the Phase 6 DoD. Evidence: `OrderLifecycleService.voidOrder()` rejects VOID with `Conflict("Order has active payments")` while holding order row lock and before OPEN-status gate, via `PaymentRepository.existsActiveByOrder()` (`PaymentRepository.java:42`, `status IN ('PENDING','PAID')`). Integration tests `PaymentIntegrationTests.void_withPaidPayment_409` and `void_withPendingPayment_409` (`PaymentIntegrationTests.java:696,708`) confirm VOID is rejected with 409 when PENDING or PAID payment exists.
- [x] Ambang approval Manager dan batasan WASTED diuji - Evidence: `OrderLifecycleIntegrationTests.cashierAtExactThresholdCanVoid`, `managerApprovalRecordedOnlyAboveThreshold`, `cashierWastedPrecedenceDoesNotReserveIdempotency`
- [ ] Owner dapat menjelaskan alur potong-stok dan kompensasi - NOT VERIFIED: no evidence located

### Fase 6 — Pembayaran

**FR**: PAY-01..08. **Kritis.**

Payment workstream M3-A, M3-B, M4-A, M4-B, M5, and M6 are internal payment milestones; they are **not** the project month labels M1–M4 in section 1. Phase 6 establishes payment and shift foundations. Cashier shift submit/review/variance/reconciliation workflow remains Phase 8. Refund remains deferred (section 3), outside M6.

**Payment milestone status** (hashes verified in Git history):

| Milestone | Description                                       | Status                                                    | Evidence                                   |
| --------- | ------------------------------------------------- | --------------------------------------------------------- | ------------------------------------------ |
| M3-A      | Payment core and GET Payment                      | IMPLEMENTED / TESTED LOCALLY                              | `b012c69`                                  |
| V9        | Xendit QRIS schema and schema tests               | IMPLEMENTED / TESTED LOCALLY                              | `21644d2`                                  |
| M3-B      | Xendit Payment Requests v3 Create                 | IMPLEMENTED / TESTED LOCALLY; PROVIDER VALIDATION PENDING | `d803ba7`, `9677693`, `d6f03b5`, `6593f98` |
| M4-A      | Authenticated webhook and settlement              | IMPLEMENTED / TESTED LOCALLY; PROVIDER VALIDATION PENDING | `8b76539`, `43effb1`, `58a3c73`            |
| M4-B      | Opt-in reconciliation                             | IMPLEMENTED / TESTED LOCALLY; PROVIDER VALIDATION PENDING | `ad0e35a`, `123f318`, `1fc868e`, `3904ac5` |
| M5-A      | Deterministic concurrency tests                   | CLOSED — PM ACCEPTED                                      | `6e3c837`, `585b5b2`                       |
| M5-B      | Exception-boundary analysis                       | CLOSED — PM ACCEPTED; report-only, no production fix      | No implementation commit                   |
| M5-C      | Operations runbook and diagnostic SQL tests       | CLOSED — PM ACCEPTED                                      | `6fcbd75`, `5340e79`, `655ad57`, `5140c17` |
| M5-D      | Final evidence audit and corrective documentation | CLOSED — PM ACCEPTED                                      | `ec3cd9e`                                  |
| M6        | Documentation closure                             | IN PROGRESS                                               | No closure commit yet                      |

Regression evidence measured at baseline `ec3cd9e` on 2026-11-13 (owner-verified; not generated by later M6 commits): 570 tests, 0 failures, 0 errors, 1 skipped; `BUILD SUCCESS`, Maven exit code 0. `XenditSmokeTest` is conditional opt-in via `@EnabledIfSystemProperty` and `assumeTrue`, not `@Disabled`. This regression result does not replace the item-specific evidence below. No live/provider validation is implied.

**DoD**

- [x] BR-20: VOID is rejected for orders with PENDING or PAID payments; `PaymentIntegrationTests.void_withPaidPayment_409` and `void_withPendingPayment_409`. The historical Phase 5C deferral remains recorded in the Phase 5 DoD above; it is not an open Phase 6 task.
- [ ] Payment-versus-VOID race: both paths lock the order row, but no dedicated latch-based test interleaving payment creation and VOID was found (the only latch-based VOID concurrency test, `OrderLifecycleIntegrationTests.concurrentOpenDuringPausedReleaseConflictsThenCanOpenAfterVoid`, interleaves VOID with order open, not with payment creation). Full lock-order proof (`orders` → `payments` → `inventory_items`): VERIFY. Recorded as an accepted documented test limitation (PM decision, 2026-11-13).
- [x] CASH and CARD_EDC payment core; Order 1:N Payment and split-by-amount: `PaymentIntegrationTests` partial/multiple/split tests.
- [x] BR-28 order-row serialization and reservation bound: `PaymentService` / `QrisCreateTransactions` lock the order and sum PAID + PENDING; `PaymentIntegrationTests.twoParallelPayments_differentKeys_neverExceedTotal`, `PaymentConcurrencyIntegrationTests.t1a_qrisPlusCashOvershoot_exactlyOneReservationLoser422`, and `t1b_exactBoundary_both201_thenOneRupiah422`.
- [x] M3-B calls the provider outside the order lock; TX1 → HTTP → TX2 uses conditional CAS fencing: `QrisPaymentCreator`, `QrisCreateTransactions`; `PaymentCreateXenditIntegrationTests.providerCallHoldsNoRowLock_tx1CommittedBeforeHttp`, `fencedPayment_409_stateConflict_idempotencyNotCompleted_noOverwrite`, and `tx2Failure_rollsBackPayment_rowStaysSending_noSnapshot`; `PaymentConcurrencyIntegrationTests.t5_webhookDuringCreateWindow_tx2Fenced409`.
- [x] Ambiguous Create remains business status PENDING, holds its reservation and BR-20 protection, and never automatically retries: `PaymentCreateXenditIntegrationTests.ambiguous_*` tests verify one provider call/no automatic retry and blocked VOID.
- [x] Webhook token authentication, correlation, and independent Status API verification: `XenditWebhookController` and `XenditWebhookIntegrationTests.invalidTokenAndMalformedPayload_makeNoWrites`, `acceptedPaymentCanSettle`, `statusApiFailuresNeverWriteOrChangePayment`, and correlation tests.
- [x] Duplicate webhook delivery has one settlement/event effect: `XenditWebhookIntegrationTests.duplicateDeliveryHasOneEffectAndOneCanonicalEvent`, `concurrentDuplicateDeliveryHasOneCanonicalSettlement`.
- [x] Terminal payment state is not resurrected; settlement for a VOIDED order records PAID payment while leaving order VOIDED and recording anomaly evidence: `XenditWebhookIntegrationTests.terminalPaymentsAreRejectedAndNeverResurrected`, `voidedOrderSettlementPaysPaymentAndKeepsOrderVoided`; reconciliation equivalents are covered in `PaymentReconciliationIntegrationTests`.
- [ ] Out-of-order webhook behavior as `IGNORED_STALE`: `PaymentConcurrencyIntegrationTests.t4_webhookRacesReconciliation_settlesExactlyOnce` asserts `IGNORED_STALE` for the reconciliation event in a webhook/reconciliation race (cross-source); `PaymentEventRepositoryIntegrationTests` only covers the repository-level insert of that result. No test asserts `IGNORED_STALE` for an out-of-order webhook event. Recorded as an accepted documented test limitation (PM decision, 2026-11-13).
- [x] Minimum-spend check in the CASH/CARD_EDC payment path: guard di `PaymentService.java:113-119` (`minimumSpendSnapshot` > 0 dan `subtotal − discountAmount` < minimum → `MINIMUM_SPEND_NOT_MET`); `PaymentIntegrationTests.minimumSpend_exactlyAtMinimum_ok`, `minimumSpend_belowMinimum_exhaustingPayment_422`, `minimumSpend_partialNotExhausting_ok`, `minimumSpend_discountIncludedInBase`, `minimumSpend_zeroSnapshotDisabled`.
- [ ] CONFIRMED GAP - FIX approved by PM 2026-11-13, pending separate milestone (BR-05): minimum-spend is not enforced on the QRIS create path (`PaymentController.java:40-42` dispatch QRIS ke `QrisPaymentCreator`, sehingga `PaymentService` dilewati; `QrisCreateTransactions.begin:105-113` hanya memeriksa status order dan sisa tagihan). The existing `minimumSpend_*` tests cover CASH/CARD_EDC only. To be delivered and tested in a separate PM-approved milestone (not part of M6); until then the QRIS path has no minimum-spend guard. A settlement-time guard is not permitted (customer may already have paid).
- [x] Provider HTTP calls do not hold database transactions/order locks: create evidence above; `PaymentReconciliationIntegrationTests.noHttpCallWhileAOrderRowLockIsHeldElsewhere` covers reconciliation.
- [x] V9 migration/schema constraints and legacy Midtrans distinction: `PaymentSchemaMigrationTests.migrate_fromV8WithLegacyMidtransPayment_succeeds`, Xendit/Midtrans constraint tests; V1–V8 remain unchanged.
- [x] M4-B candidate selection, age/batch limits, missing request ID handling, provider mismatch, scheduler disabled by default: `PaymentReconciliationIntegrationTests` targeted cases and `schedulerIsDisabledByDefaultInTheNormalTestContext`; defaults are `enabled=false`, `fixed-delay=PT5M`, `min-age=PT1H`, `batch-size=50`, `max-per-cycle=10`.
- [x] M5-A deterministic payment concurrency evidence: `PaymentConcurrencyIntegrationTests` t1a/t1b/t2–t5 and commits listed above.
- [x] M5-C read-only runbook queries Q1–Q6: `PaymentRunbookQueriesIntegrationTests` has 8 integration tests; includes SELECT-only/forbidden-token checks and parity with documented SQL.

**Open provider gates and limitations**

- Xendit sandbox smoke test has not been run. Provider-validated behavior and empirical 401/403 classification remain pending. The smoke test is a merge-to-main gate and a gate for claims of empirically validated provider behavior/401/403 classification; it does not block Phase 7 start.
- Reconciliation is opt-in (`enabled=false` by default). PENDING rows without `provider_request_id` have no approved automatic release path; TX2 failure can leave SENDING/PENDING without persisted QR data or provider request ID.
- In-flight idempotency keys can remain unresolved while no cleanup job exists.
- Provider `CANCELED` is currently handled as a no-op with warning. There is no automatic local QRIS expiry; `payment_request.expiry` is acknowledged without state change.
- `provider_transaction_id` ↔ Xendit `payment_id` mapping remains OPEN/VERIFY. Callback URL/local deployment/tunnel behavior remains VERIFY.
- Accepted M5 deviations: M5-C history has four original/revision commits; `6fcbd75` is not independently self-sufficient. Surefire “kill self fork JVM” warning appeared in green and red runs; further impact is unverified.
- BR-05 QRIS gap: PM decision 2026-11-13 = FIX in a separate PM-approved milestone; it must be delivered and tested before Phase 6 is closed.
- Accepted documented test limitations (PM decision, 2026-11-13): no dedicated latch-based payment-versus-VOID race test; no out-of-order webhook test asserting `IGNORED_STALE`.
- Provider QRIS `channel_properties`, response action/payload shape, requested expiry, Create idempotency guarantee, ambiguous recovery without a received `payment_request_id`, and provider status semantics remain OPEN until provider-validated.

**Payment closure decisions**

- New QRIS uses Xendit Payment Requests v3; existing legacy Midtrans records remain supported as `QRIS_MIDTRANS`.
- A webhook is a trigger; independently verified provider Status API response supplies settlement evidence. Correlation and duplicate protection are required before state changes.
- Create is TX1 → external HTTP → TX2 with conditional CAS fencing. Application idempotency keys do not resolve an ambiguous provider outcome; ambiguous Create is not retried automatically.
- BR-20 blocks VOID while a payment is PENDING/PAID; BR-21 records settlement for a VOIDED order without reopening it; BR-28 serializes payment creation and reserves PAID + PENDING amounts against `total_due`.
- Reconciliation remains opt-in. Operational runbook Q1–Q6 is in ADR-023.

**M5 CLOSED — PM ACCEPTED.**

**M6: documentation in progress; pending final PM approval.**

### Fase 7 — Bottle keeping

**FR**: BTL-01..07. **Kritis.**
**DoD**

- [x] Deposit hanya dari order PAID dan customer `age_verified`; tanpa nomor identitas - Evidence: `BottleIntegrationTests.validDepositReturns201AndCreatesDbRows`, `rejectsOrdersNotPaid`, `rejectsUnverifiedCustomer`, `piiColumnsAbsentFromSchema`

- [x] Deposit exactly-once: `source_order_item_id` UNIQUE, `Idempotency-Key`, produk botol `quantity = 1` (FR-BTL-07); uji deposit paralel → satu vault - Evidence: `BottleIntegrationTests.duplicateDepositOnSameItemWithDifferentKeyReturns409`, `BottleIntegrationTests.replayReturnsSnapshotWithoutToken`, `BottleIntegrationTests.rejectsQuantityNotOne`, `BottleConcurrencyTests.concurrentDepositsOnSameItemResultInExactlyOneSuccessAndRemainingConflicts`
- [x] Token acak 128-bit; hanya hash disimpan; token mentah dikembalikan sekali - Evidence: `BottleIntegrationTests.validDepositReturns201AndCreatesDbRows`, `replayReturnsSnapshotWithoutToken`, `piiColumnsAbsentFromSchema`

- [x] Redeem: token valid + `order.customer_id` cocok + `ownerConfirmed`; conditional UPDATE - Evidence: `BottleRedeemIntegrationTests.partialRedeemAddsZeroValueServedItemWithoutChangingOrderTotals`, `otherCustomersOrderReturns404`, `ownerConfirmedFalseReturns422NoStateChange`, `leakRawTokenAbsentFromLogsAuditIdempotencyAndResponse`

- [x] Uji konkurensi redeem: sisa volume tidak pernah < 0 - Evidence: `BottleRedeemConcurrencyTests.parallelRedeemsNeverOverdrawVault`

- [x] Job expiry; customer hanya melihat botolnya sendiri - Evidence: `BottleExpiryIntegrationTests.expiresOnlyActiveWithPastExpiry`, `expiryDateEqualToBusinessDateNotExpired`, `rerunIsIdempotent`; `BottleExpiryConfigurationTests.disabledByDefault`, `independenceBothWays`; `BottleQueryIntegrationTests.customerSeesOnlyOwnBottles`

- [x] Dokumentasi menyebut batas: bukan autentikasi kuat (ADR-020) - Evidence: `README.md` bagian "Bottle keeping".

### Fase 8 — Cashier shift

**FR**: SHF-01..06. **Kritis.**
**DoD**

- [x] Satu shift OPEN per kasir (partial unique) - Note: implemented in Phase 6 (evidence: V8 migration `uq_cashier_shifts_one_open_per_cashier` partial unique index on `cashier_id` WHERE `status = 'OPEN'` at `V8__payment_and_shift_foundation.sql:16-19`; `ShiftIntegrationTests.duplicateOpenOnSameBusinessDate_409`, `staleOpenMovesToManagerReview_withForcedReviewAudit_thenOpensAtomically`); Phase 8 retains submit/review/variance/RECONCILED.
- [x] Payment CASH butuh shift OPEN milik pemroses dan business date berlaku, untuk semua role (409 SHIFT_NOT_OPEN); setelah fase ini CASH tanpa shift ditolak, data uji Fase 6 dibuat ulang - Note: implemented in Phase 6 (evidence: `PaymentService.java:128-132` calls `findOpenShiftForPayment` and throws `SHIFT_NOT_OPEN` if absent; `ShiftIntegrationTests.cashierOpensOwnShift_201_andAudited`, `managerAndAdminEachOpenTheirOwnShift`); Phase 8 retains submit/review/variance/RECONCILED.
- [x] Reviewer tidak boleh pemilik shift (403) - Evidence: `ShiftService.reviewShift` (enforces caller != cashier_id); `ShiftReviewIntegrationTests.shiftOwnerCannotReviewTheirOwnShift`, `ShiftReviewIntegrationTests.adminCannotReviewOwnShift`, `ShiftConcurrencyIntegrationTests.s6_ownerManagerSelfReviewVsOtherManager`; database constraint `ck_cashier_shifts_reviewed_by_not_owner`.
- [x] `expected_cash` dari `payments.shift_id`; variance dihitung; catatan wajib bila ≠ 0 - Evidence: `ShiftRepository.sumPaidCash`; `ShiftService.submitShift`; `ShiftService.reviewShift`; `ShiftSubmitIntegrationTests.submitsExpectedCashAndWritesAudit`, `ShiftSubmitIntegrationTests.sumsOnlyCashPaidOnThisShiftAndSupportsAllVarianceSigns`, `ShiftReviewIntegrationTests.reconcilesManagerReviewByCalculatingPaidCashAfterLock`, `ShiftReviewIntegrationTests.nonzeroVarianceRequiresReviewNote`.
- [x] Job cutoff memaksa `MANAGER_REVIEW` + audit - Note: implemented in Phase 6 as `ShiftRepository.markStaleShiftForReview` (`ShiftRepository.java:48-58`, conditional update `OPEN` → `MANAGER_REVIEW` with `forced_review_at`); `ShiftIntegrationTests.staleOpenMovesToManagerReview_withForcedReviewAudit_thenOpensAtomically`, `staleShiftInAnotherVenueResolvedAgainstItsOwnVenue`, `staleShiftOfAnotherVenueFlipsByItsOwnVenueThenNewShiftOpens`); this is a service method, not a scheduled job; Phase 8 retains submit/review/variance/RECONCILED. Phase 8 independent scheduled cutoff implemented: `ShiftCutoffService`, `ShiftCutoffScheduler`, `ShiftCutoffSchedulingConfiguration`; flag `nightvenue.shift.cutoff.enabled`; evidence: `ShiftCutoffIntegrationTests`, `ShiftCutoffSchedulingConfigurationTests`, `ShiftConcurrencyIntegrationTests.s4_submitVsRunCutoffOnStaleShift`, `ShiftConcurrencyIntegrationTests.s5_runCutoffVsOpenShift`, `ShiftConcurrencyIntegrationTests.s8_parallelRunCutoffThreeStaleShifts`.
- [x] Migrasi menambah `payments.shift_id` dengan aman terhadap data yang ada - Note: delivered in Phase 6, not newly implemented in Phase 8. Evidence: `V8__payment_and_shift_foundation.sql:25` creates `payments` with `shift_id BIGINT REFERENCES cashier_shifts(id) ON DELETE RESTRICT`, and `:46-49` defines `ck_payments_shift_method` (CASH requires `shift_id`, non-CASH requires NULL). Karena V8 membuat tabel `payments` dalam migrasi yang sama, tidak ada dataset `payments` sebelumnya yang perlu di-backfill; klausul keamanan terhadap data lama terpenuhi oleh konstruksi skema, bukan oleh ALTER. Referensi pendukung: `ShiftRepository.sumPaidCash` (`ShiftRepository.java:42-45`) dan uji submit/review/variance yang dikutip di atas. Phase 8 retains submit/review/variance/RECONCILED.

### Fase 9 — ML forecasting (Tier 2)

**FR**: ML-01..06.
**DoD**

- [x] Minimal 28 hari data; kurang → 422
- [x] Model dibandingkan baseline (MAE); keduanya ditampilkan
- [x] **Bukti C**: laporan evaluasi dengan data sintetis berlabel
- [ ] Timeout 10 dtk; kegagalan ML → 503 untuk fitur ini saja — NOT VERIFIED: `MlClient` configures 10,000 ms connect/read timeouts, but its read timeout only bounds waiting for response headers, not the full response body. Forecast failure tests assert 503 and no forecast persistence, but do not call an unrelated feature after an ML failure.
- [x] Token internal; port ML tidak dipublikasikan

Status Phase 9: IN PROGRESS — implementation committed through 9e; documentation (9d) and local regression verification complete. Remote branch `feature/phase9-ml-forecasting` exists on origin and its commits are ancestors of `main`. Remote CI verification and final PM acceptance are not recorded in repository evidence; both remain UNVERIFIED.

**Bukti implementasi dan tes terarah** (hash commit diverifikasi Owner):

- 9a — `270461d`; pytest: 22.
- 9b — `88d7f55`; pytest: 27.
- 9c-1 — `0225286`.
- 9c-2 — `d5735c9`.
- 9c-3a — `f5c615e`; `ForecastRepositoryIntegrationTests`: 6.
- 9c-3b — `72a4fe1`; `ForecastSeriesBuilderTests`: 15.
- 9c-3c Round A — `6bbae68`; `ForecastIntegrationTests`: 13; run terarah gabungan: 34 tes, BUILD SUCCESS.
- 9c-3c Round B — `caac2e4`; 11 tes dalam 6 kelas, BUILD SUCCESS.

Verifikasi lokal (Owner): Maven 784 tes, 0 gagal, 0 error, 1 skip (`XenditSmokeTest`, opt-in dengan `-Dxendit.smoke=true` dan `XENDIT_SECRET_KEY` non-blank); Ruff lulus; pytest 27 passed. Tidak ada perubahan pada `ml-service` setelah `0d5a573`. Remote branch `feature/phase9-ml-forecasting` tersedia di origin; seluruh commit implementasi 9a–9e (`270461d`, `88d7f55`, `0225286`, `d5735c9`, `f5c615e`, `72a4fe1`, `6bbae68`, `caac2e4`, `0d5a573`) tercapai dari `main` (`git merge-base --is-ancestor` TRUE untuk kesembilannya) dan branch remote tidak memiliki commit di luar `main`. Bukti GitHub Actions dan penerimaan akhir PM tidak ditemukan di repositori; status keduanya UNVERIFIED.

**Evidence C** (`ml-service/reports/evidence_c_forecast_evaluation.md`): evaluasi offline pada data sintetis; seed `20260101`, 126 hari mulai `2026-01-01`. Horizon 7 hari; training hari 1–84, validation 85–105, held-out 106–126; origin validation 84, 91, 98 dan held-out 105, 112, 119. Angka MAE di bawah adalah mean daily MAE Regression / Baseline / Selected:

| Split sintetis |                    A (ML) |                 B (GRAM) |             C (PIECE) |
| -------------- | ------------------------: | -----------------------: | --------------------: |
| Validation     |  30.773 / 91.715 / 30.773 | 31.318 / 27.991 / 30.287 | 4.104 / 5.832 / 4.104 |
| Held-out       | 34.551 / 121.205 / 34.551 | 37.706 / 37.335 / 38.413 | 2.647 / 6.640 / 2.647 |

| Ingredient | Unit  | Planted slope | Recovered OLS slope |
| ---------- | ----- | ------------: | ------------------: |
| A          | ML    |         2.000 |               2.003 |
| B          | GRAM  |         0.000 |              -0.240 |
| C          | PIECE |         0.100 |               0.078 |

Data Evidence C sintetis; angka tersebut bukan akurasi produksi. Pada B (GRAM) held-out, Selected MAE 38.413 lebih tinggi daripada Regression 37.706 dan Baseline 37.335.

Evidence C held-out MAE berasal dari evaluasi offline pada tiga window sintetis yang ditahan untuk pengujian; angka itu berbeda dari field API. Dalam `ml-service/app/forecast.py`, fungsi `calculate_forecast` menghitung `modelMae` dan `baselineMae` sebagai mean absolute error terhadap `horizonDays` observasi terakhir pada seri input, menggunakan observasi input sebelumnya untuk melatih masing-masing metode.

**Batasan forecasting**

1. Spring mengambil ledger dari `asOfBusinessDate - 89 hari` sampai asOf inklusif. Builder mengisi nol hanya dari baris pertama di jendela sampai asOf; jendela maksimal 90 hari dan observasi minimum `max(28, 21 + horizonDays)`. Gap di dalam rentang menjadi 0; builder tidak mengisi sebelum baris pertama atau sesudah asOf. Alur ini mengasumsikan ledger mencatat semua pergerakan relevan; tidak ada tabel kalender buka/tutup venue.
2. Builder mengubah net harian negatif menjadi 0. Ledger tetap utuh. `VOID_RETURN` dicatat pada business date void, bukan tanggal `SALE_DEDUCT` awal; void belakangan tidak membalik tanggal penjualan pada seri. Ini penyederhanaan input, bukan rekonsiliasi akuntansi. Perbaikan kelak dapat mengaitkan void lewat `void_logs.order_item_id`.
3. `predictedQuantity` adalah jumlah kumulatif prediksi harian non-negatif selama horizon.
4. `modelName` adalah nama metode pemenang (`ols_weekday_trend` atau `baseline_dow_mean`); `selectedModel` adalah `REGRESSION` atau `BASELINE`. MAE dihitung pada observasi input terakhir sebanyak horizon hari; nilai lebih rendah memilih metode dan jika MAE sama (tie), REGRESSION dipilih. Evidence C menunjukkan hasil pilihan dapat lebih buruk dari kedua metode pada held-out B (GRAM): 38.413 dibanding Regression 37.706 dan Baseline 37.335.
5. Error memakai ProblemDetail tanpa properti `code`. Pre-check lokal menghasilkan 422 dengan detail `INSUFFICIENT_DATA: available=X required=Y`; upstream 422 dengan `INSUFFICIENT_DATA` atau `INVALID_SERIES` menghasilkan detail yang sama dengan kode upstream. Kegagalan upstream/transport lain, termasuk timeout, connection error, 5xx, 401/404, malformed atau incomplete 200, dan 422 tanpa kode, menghasilkan 503 dengan detail `Forecast service unavailable`. Body upstream dan nilai internal token tidak dikembalikan.
6. Skala JSON number tidak dijamin (`12.5` dapat muncul sebagai `12.500`); database menyimpan `predicted_quantity` sebagai `NUMERIC(14,3)`.
7. Route hanya `POST /api/v1/forecasts`. Tidak ada UNIQUE atau idempotensi untuk forecast; dua request sukses membuat dua baris.

### Fase 10 — Hybrid chat (Tier 2)

**FR**: FR-ML-01, FR-ML-02, FR-CHAT-01..12, BR-24.

**Status keseluruhan Fase 10: CLOSED WITH ACCEPTED DEVIATIONS (2026-12-15).** Sub-fase 10.1–10.5 diterima PM; 10.3, 10.4, dan 10.5 sudah merged ke `main`. Sub-fase 10.6 berstatus ACCEPTED_WITH_DEVIATIONS (keputusan PM): ML-02 PASS_TEKNIS_WITH_DEVIATIONS (heldout v1 tetap FAIL 89/100; heldout v2 dievaluasi satu kali di luar repositori, pooled 187/200, routed OOS 98/100); CI near-duplicate gate PASS (ruff RC 0, 44 pytest passed, normal gate RC 0); BE-04 diterima terbatas pada `chat_route_logs` (rute LOCAL dan LLM); BE-06 diterima terbatas pada live adapter smoke (`groqPrimarySmoke` dan `geminiHydrogenSmoke` dijalankan; same-provider fallback NOT tested); Benchmark pilot 11 prompt dibuka kembali oleh PM (2026-12-08) dan dieksekusi 2026-12-09 (Groq `VALID=true`, Gemini `VALID=true`, pricing `UNSET`, tanpa klaim latensi/biaya/penghematan; lihat `docs/evidence/phase10_6/benchmark_report.md`). Sub-fase 10.7 ditutup pada 2026-12-15 dengan ACCEPTED WITH DEVIATIONS; runtime profile/cookie UNVERIFIED, A14 global parity UNPROVEN/DEFERRED, no-key response truncated, video/transkrip lengkap unavailable, FR-CHAT-11/12 OPEN, and pricing UNSET.

**Status per sub-fase**

| Sub-fase      | Cakupan                                                                                         | Status                                                                                                | Komit / bukti                                                                                                                                                                                                                                                                                                    |
| ------------- | ----------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 10.1          | Fondasi database/skema chat                                                                     | ACCEPTED                                                                                              | `58f6063`                                                                                                                                                                                                                                                                                                        |
| 10.2 Round A  | Persiapan classifier                                                                            | ACCEPTED                                                                                              | hash tidak dicatat di dokumen ini                                                                                                                                                                                                                                                                                |
| 10.2 Round B1 | Persiapan classifier                                                                            | ACCEPTED                                                                                              | hash tidak dicatat di dokumen ini                                                                                                                                                                                                                                                                                |
| 10.2 Round B2 | Model K, evaluator, dan laporan validasi B2 resmi                                               | CLOSED (PM)                                                                                           | `6f37e80`, `1a555f9`                                                                                                                                                                                                                                                                                             |
| 10.2 Round C  | Endpoint internal `POST /ml/chat/classify` di ml-service                                        | ACCEPTED (PM)                                                                                         | `ce0598c`                                                                                                                                                                                                                                                                                                        |
| 10.2 Round D  | Packaging Docker dan gerbang CI; CI run #5 hijau                                                | ACCEPTED (PM)                                                                                         | `3e1f2a5`, `f27f056`                                                                                                                                                                                                                                                                                             |
| 10.3          | Spring chat API, integrasi classifier, routing ADR-011, kontrak OpenAPI, threshold milik Spring | ACCEPTED — merged ke `main` lewat PR #17                                                              | `aeb12f7` (B), `24687ab` (C), `75cace5` (D), `9e36db3` (E), `403d722` (docs); merge `6814c01`                                                                                                                                                                                                                    |
| 10.4          | BYOK Gemini/Groq                                                                                | ACCEPTED — merged ke `main` lewat PR #18; Round A–D accepted, Round E accepted with conditions        | `70ec4a7` (B), `374059a` (C), `c45de12` (D), `fca24d8` (E security/tests), `5f75e9f` (E timeout fallback); merge `66f3347`                                                                                                                                                                                       |
| 10.5          | Telemetri, spesifikasi query biaya, protokol benchmark, ADR-026                                 | ACCEPTED — merged ke `main` lewat PR #19; build-test, secret-scan, dan docker SUCCESS (dilaporkan PM) | `4663a37` (implementasi), `7e6f428` (evidence/protocol), `cf58c98` (sinkronisasi dokumen); merge `0cd5b7c8`                                                                                                                                                                                                      |
| 10.6          | Integrasi, security, acceptance, independent heldout, dan benchmark pilot                       | ACCEPTED_WITH_DEVIATIONS (keputusan PM)                                                               | ML-02 PASS_TEKNIS_WITH_DEVIATIONS (v1 tetap FAIL 89/100; v2 pooled 187/200, routed OOS 98/100); CI gate PASS; BE-04 (`chat_route_logs` only) & BE-06 (live smoke only) accepted; benchmark pilot executed & route-log validated (Groq `VALID=true`, Gemini `VALID=true`; pricing UNSET); demo & transcript/video NOT DONE (carry-over ke 10.7); theta `0.2663504950761663` |
| 10.7          | Regresi akhir, release hardening, carry-over demo/transcript, dan review README akhir           | CLOSED WITH ACCEPTED DEVIATIONS                                                                                           | -                                                                                                                                                                                                                                                                                                                |

> [!IMPORTANT] Sub-fase 10.1 hanya fondasi database/skema chat; itu bukan Spring chat API, routing, atau integrasi (10.3). Endpoint classifier ada di ml-service (10.2 Round C). Sejak PR #17 (merge `6814c01`), Spring memanggil classifier lewat `POST /api/v1/chat`.

**Status 10.3 — Spring chat API dan routing**

- `POST /api/v1/chat` anonim dan rate-limited (Redis, default 10 request/menit per IP, konfigurasi `CHAT_RATE_LIMIT_PER_MIN`). Spring adalah otoritas routing (ADR-011); klasifikasi intent dilakukan ml-service lewat `POST /ml/chat/classify`.
- Sembilan intent lokal dijawab dari data PostgreSQL. `OUT_OF_SCOPE` memakai penolakan template dan tidak boleh memanggil LLM (BR-24). `ADVANCED_CONVERSATION` dapat dieskalasikan ke jalur BYOK yang ditambahkan di 10.4. Bila classifier tidak tersedia, Spring memakai deterministic fallback maksimal lima kategori sebelum menentukan respons berikutnya.
- Route log tidak menyimpan isi pesan, prompt, maupun API key. Kegagalan insert route log bersifat fail-closed: respons 503 tersanitasi tanpa jawaban. Kode Round E (`9e36db3`) memuat perbaikan fail-closed dan `ChatRouteLogFailureIntegrationTests`.
- Regresi penuh owner-run saat 10.3 diterima: 901 tests, 0 failures, 0 errors, 1 skipped; BUILD SUCCESS (13:32 menit). Identitas test yang di-skip tidak dicatat.
- Saat 10.3 diterima belum ada: LLM/BYOK (10.4), telemetri (10.5), heldout independen dan security acceptance (10.6), regresi akhir (10.7).

**Butir terbuka dari 10.3 (PENDING PM, lihat ADR-025; belum ada keputusan tertulis yang tercatat)**

- Theta kanonik (lihat di bawah).
- Toleransi latensi: terukur `classifier_ms=2023` dan `total_elapsed_ms=2078` terhadap budget 2000 ms; test hanya membatasi classifier_ms di [1500, 2500] dan total < 3500, sehingga belum membuktikan <= 2000.
- Kebijakan unknown-intent (classifier tidak tersedia tanpa kecocokan fallback) untuk jalur LLM.
- Jawaban hanya berbahasa Indonesia; jawaban menu mengabaikan produk tanpa kategori (INNER JOIN).
- Pendekatan test rate limit (test memutasi `ChatProperties`).
- Baris `.env.example`: `ML_CLASSIFY_TIMEOUT_MS`, `CHAT_CONFIDENCE_THRESHOLD`, `CHAT_RATE_LIMIT_PER_MIN`.
- Gap dokumentasi: openapi `POST /chat` belum mendokumentasikan respons 401 untuk Bearer tidak valid.

**Status 10.4 — BYOK Gemini/Groq**

- BYOK Gemini dan Groq terintegrasi lewat Spring. Key diterima lewat header request, diteruskan ke provider untuk request terkait, dan tidak disimpan atau dicatat di database maupun log. Key melewati backend NightVenue; UI tidak boleh menyatakan bahwa key tidak pernah meninggalkan browser.
- Keamanan/privasi BYOK, granular validator/context tests, same-provider fallback, dan timeout fallback sudah diimplementasikan. Round A–D diterima PM; Round E diterima dengan kondisi. PR #18 merged (`66f3347`).
- Regresi penuh owner-run setelah perubahan timeout fallback: 1.008 tests, 0 failures, 0 errors, 7 skipped; BUILD SUCCESS. Menurut laporan 10.4, enam skip adalah opt-in LLM smoke tests dan satu skip adalah Xendit smoke test; identitas ini tidak diverifikasi ulang di 10.5.
- Groq `openai/gpt-oss-20b` berhasil lewat live adapter smoke test. Gemini lewat NightVenue `GeminiAdapter` belum berhasil diverifikasi live (upstream HTTP 503 dan timeout). Direct Google API HTTP 200 bukan bukti keberhasilan adapter NightVenue.
- Surefire melaporkan forked JVM shutdown timeout setelah BUILD SUCCESS. Thread dump menunjukkan JVM menunggu Spring shutdown hooks saat test context ditutup; penyebab pasti belum teridentifikasi; gejala tercatat sejak M5.
- Keterbatasan 10.4 (validator menolak output setelah provider menagih → token tersimpan NULL) sudah ditangani di 10.5. Jangan menulisnya sebagai gap yang masih terbuka.

**Status 10.5 — Telemetri, spesifikasi biaya, dan protokol benchmark**

- Implementasi 10.5-B (`4663a37`): migrasi V14 dengan `llm_model VARCHAR(80)`, `pricing_version VARCHAR(40)`, CHECK `ck_chat_route_logs_llm_model` dan `ck_chat_route_logs_pricing_version`; `LlmCostEstimator` (BigDecimal) dan `LlmPricingProperties` tanpa tarif default.
- Model, token, dan estimasi biaya dicatat setelah provider berhasil menjawab, sebelum validator output berjalan. Bila validator menolak jawaban yang sudah ditagih, route tetap `ADVANCED_AI_REQUIRED` tetapi provider, model, token, dan estimasi biaya tetap tercatat. Bila provider gagal, model/token/biaya NULL.
- Regresi penuh owner-run setelah 10.5-B: 1.034 tests, 0 failures, 0 errors, 7 skipped; BUILD SUCCESS (baseline 10.4: 1.008; 26 test baru). Identitas tujuh test yang di-skip tidak diverifikasi. Tujuh test Flyway yang mematok versi "13" diubah ke "14" atas persetujuan PM.
- C1: data dictionary dan sembilan query ada di `docs/evidence/phase10_5_chat_telemetry.sql` (spesifikasi query, bukan hasil pengukuran).
- C2: semantik query diuji pada PostgreSQL 17.4 dengan data sintetis, bukan database aplikasi; pengujian dijalankan agent dan diterima PM. Skenario: data kosong, semua kelompok berharga, campuran berharga/tidak berharga, overlap periode tarif, periode berurutan, tarif belum di-set, populasi P1/P2/P3, filter venue. Tarif pada fixture adalah TEST FIXTURE, bukan tarif resmi. Skenario versi tarif yang sama dengan periode berbeda tidak didemonstrasikan di laporan tersebut.
- C3: `docs/evidence/phase10_5_benchmark_protocol.md` berstatus PROTOCOL ONLY; benchmark live belum dijalankan dan ditunda ke 10.6. Set 11 prompt belum dibekukan, overlap prompt dengan train/validation/heldout belum diperiksa, kuota Groq belum diperiksa.
- PR #19 merged ke `main` (merge `0cd5b7c8`); build-test, secret-scan, dan docker SUCCESS (dilaporkan PM). Ini menutup sub-fase 10.5, bukan keseluruhan Fase 10.

**Batasan telemetri yang diterima (ADR-026)**

- Percobaan fallback yang gagal mungkin tetap ditagih tetapi tidak tercatat. Biaya terukur jalur hybrid adalah batas bawah; penghematan yang kelak dihitung dari data ini adalah batas atas.
- `chat_route_logs` tidak menyimpan jenis error, status HTTP, jumlah percobaan, atau latensi per percobaan. `llm_ms` mengukur total jalur LLM (context build dan seluruh percobaan fallback), bukan latensi satu request provider.
- Baris pra-V14 dapat memiliki `llm_provider` tanpa `llm_model`; kelompok ini dianalisis terpisah dan tidak diberi model/tarif secara asumtif.
- Belum ada tabel tarif di database. Tarif resmi UNSET sampai ada nilai, sumber resmi, versi, dan tanggal efektif yang diverifikasi. Tidak ada tarif contoh dan tidak ada klaim persentase penghematan sebelum data dan tarif valid.
- Ambang sisa waktu minimum untuk percobaan fallback belum diputuskan.
- Tidak ada klaim akurasi atau kualitas produksi dari validation set (ADR-016, ADR-024).

**Baseline evaluasi classifier dan hal yang belum ditutup**

- `val_accept_b2.jsonl` adalah validation set (seleksi model dan theta), **bukan blind test** dan bukan independent heldout. Hasil B2 bukan estimasi generalisasi.
- Independent heldout set dibuat dan dibekukan secara terpisah di luar repositori (data tidak di-commit ke repositori), bukan tidak ada; tidak dipakai untuk tuning model atau threshold.
- **Theta kanonik: `0.2663504950761663`** (keputusan PM 2026-12-15; ADR-024). Python 3.12.9/CI menghasilkan nilai ini dan cocok dengan konfigurasi Spring BigDecimal serta metadata kandidat. Python 3.10.6 menghasilkan `0.2663504950761665`, dipertahankan sebagai perbedaan reproduksi floating-point khusus platform; kedua nilai tidak dibulatkan. Manifest freeze heldout v2 eksternal yang tersedia di workspace mencatat theta `0.2663504950761663`, frozen model `chat-modelk-lr-d98a37b805f0f770`, dan hash artefak. Bukti manifest ini mendukung rekonsiliasi nilai theta yang dibekukan; artefak dasarnya tetap eksternal dan tidak membuat evaluasi blind sepenuhnya dapat direproduksi dari repository.

**DoD sub-fase 10.6 — ACCEPTED_WITH_DEVIATIONS (keputusan PM)**

- [x] Independent heldout dibuat terpisah dari train dan validation, dibekukan sebelum evaluasi, memiliki manifest/hash, dan tidak dipakai untuk tuning; dipakai sekali untuk evaluasi. (ML-02 PASS_TEKNIS_WITH_DEVIATIONS; heldout v1 tetap FAIL 89/100; heldout v2 dibuat dan dievaluasi satu kali di luar repositori)
- [x] Leakage check lintas train/validation/heldout mencakup exact duplicate, normalized duplicate, dan near-duplicate lintas-split sesuai aturan anti-leakage yang berlaku; laporan memuat pasangan yang ditolak atau pengecualian yang disetujui PM. (Leakage gate CI PASS: Ruff RC 0, 44 pytest passed, normal gate RC 0. Pengecualian near-duplicate train-validation yang disetujui PM: `tr-0723` / `va-0861`, cosine 0.9059; lihat ADR-024. Untuk pemeriksaan overlap 11 prompt benchmark, authoritative engine report menghasilkan `NO_OVERLAP_AT_THRESHOLD` atas 4.513 records dengan threshold 0.85; deviasi terdokumentasi: `val_v2.jsonl` diambil dari backup eksternal Phase 10.2, sedangkan standard CLI checker sebelumnya tidak berhasil karena `val_v2.jsonl` tidak tersedia pada path yang diharapkan.)
- [x] Evaluasi 11 intent: precision, recall, F1 per kelas, macro-F1, confusion matrix, dan perbandingan dengan keyword baseline. Semua angka dilabeli hasil data sintetis/hand-labeled, bukan akurasi produksi. (ML-02 PASS_TEKNIS_WITH_DEVIATIONS; hasil data sintetis/hand-labeled)
- [x] Uji integrasi acceptance: route lokal, refusal, `OUT_OF_SCOPE`, BYOK, `ADVANCED_AI_REQUIRED`, tanpa key, key invalid, provider failure/timeout, same-provider fallback, validator rejection. (Bukti owner-run Maven lokal tanpa live provider: `nv_full7` — 14 kelas chat/LLM, 104 test, 0 gagal/error/skip; SHA `e3b10617fac76696f9275189c7edeafa4dfc00e58a52d853570ee54ed98ef562`. `nv_full8` — ChatLlmGapIntegrationTests, 4 test, 0 gagal/error/skip; SHA `49d556849e1baea314c4fa441a6afd8803fe312c0e479ce05f178f76ef5a502d`. Cakupan tambahan: timeout LLM, same-provider fallback, validator rejection. Test baru nv_full8 memakai stub HTTP lokal pada adapter Gemini asli dengan deadline test 1000 ms; sebagian test nv_full7 me-mock adapter. Fallback live provider tidak diuji.)
- [x] Uji privasi: API key, teks pesan, dan prompt tidak muncul di log, database, route telemetry, maupun respons error. Uji juga rate limit, Redis unavailable, dan kegagalan insert route log. (Bukti `nv_full7` dan `nv_full8`: route-log columns diuji untuk rute LOCAL dan LLM; root application log DEBUG diperiksa pada jalur sukses dan kegagalan; API key, message sentinel, dan venue-context sentinel diperiksa pada jalur LLM; insert route log gagal menghasilkan 503 generik tanpa baris; rate limit menghasilkan 429 dan Redis unavailable menghasilkan 503. Batas bukti: pengujian dilakukan pada log dan skenario aplikasi yang diuji, bukan audit seluruh log sink produksi atau seluruh tabel database.)
- [x] Groq dan Gemini diuji lewat adapter NightVenue. (BE-06: `groqPrimarySmoke` dan `geminiHydrogenSmoke` dijalankan; same-provider fallback live provider NOT tested. Log BE-06 `BE06-live-smoke-20261205-113005.log` SHA `717604b08f92f353c5aa89d78a13215070e79afeacb3427e73ba510ba9b94abd`. Perilaku fallback diuji terpisah dengan stub HTTP lokal di nv_full8.)
- [x] Benchmark pilot 11 prompt — REOPENED BY PM (2026-12-08); executed 2026-12-09. Frozen prompt SHA: `1013d19288cb0928b1b817e3a5c5f8c84fa592f7c3cea670b24a63de8cafcc76`. Groq (`openai/gpt-oss-20b` pada H2): 22/22 runner operations berhasil (11 Hybrid POST ke API NightVenue + 11 direct H2 requests ke provider), seluruh HTTP 200; 11 Hybrid POST menghasilkan 9 `LOCAL`, 1 `LLM`, dan 1 `REFUSED` (satu Hybrid LLM-routed row); route-log validation `VALID=true`. Gemini (`gemini-3.5-flash-lite` pada H2): 22/22 runner operations berhasil (11 Hybrid POST ke API NightVenue + 11 direct H2 requests ke provider), seluruh HTTP 200; 11 Hybrid POST menghasilkan 9 `LOCAL`, 1 `LLM`, dan 1 `REFUSED` (satu Hybrid LLM-routed row); route-log validation `VALID=true`. Authoritative overlap engine report: `NO_OVERLAP_AT_THRESHOLD` (4.513 records, threshold 0.85), dengan deviasi terdokumentasi bahwa `val_v2.jsonl` berasal dari backup eksternal Phase 10.2 (standard CLI checker sebelumnya tidak berhasil karena `val_v2.jsonl` tidak tersedia pada path yang diharapkan). Context parity terverifikasi pada satu LLM-routed row per provider. Pricing tetap `UNSET`. Direct H2 latency tidak apples-to-apples dengan Hybrid `llm_ms`; pilot 11 prompt tidak membuktikan penghematan traffic produksi, penghematan biaya, superioritas model, atau kualitas jawaban produksi.
- [x] Biaya benchmark hanya dihitung bila tarif resmi, sumber, versi, dan tanggal efektif tersedia; jika tidak, biaya tetap UNSET/NULL tanpa angka biaya atau persentase penghematan. (COMPLIANT — pricing UNSET; tidak ada angka biaya atau klaim penghematan.)
- [x] Laporan bukti 10.6 direview PM dan Owner sebelum sub-fase dinyatakan ACCEPTED. (Evidence ML-02, CI gate, BE-04, dan BE-06 telah direview PM. Phase 10.6 diterima dengan deviasi; benchmark pilot 11 prompt kemudian dibuka kembali oleh PM (2026-12-08) dan dieksekusi 2026-12-09 (Groq `VALID=true`, Gemini `VALID=true`, pricing `UNSET`), sedangkan demo dan transcript/video tetap carry-over ke Phase 10.7.)

**DoD sub-fase 10.7 — CLOSED WITH ACCEPTED DEVIATIONS (2026-12-15)**

- [x] Regresi penuh backend dan seluruh test suite ml-service (LOCAL): Backend `1041` tests, `0` failures, `0` errors, `7` opt-in smoke skips, `BUILD SUCCESS` exit `0` (`~/nv_full_107.log`, Surefire fork-shutdown warning tercatat). ML-service: `272` tracked tests passed pada Python `3.10.6`, `ruff` clean.
- [x] CI, Docker build, dan secret scan lulus pada kandidat PR #21 (historis: `b513e3f`, head `405c9a5`; API #44, ML #15, Docker #45, Secret Scan #45) dan PR #22 (kandidat final merged `102d5f3`, head `59b82eb`; API #46, ML #17, Docker #47, Secret Scan #47) — 4/4 `SUCCESS`; Docker GHCR login skipped on PR as expected.
- [x] Konfigurasi runtime diperiksa pada kandidat rilis (`ACCEPTED WITH DEVIATION (PM 2026-12-14, ADR-027) — PARTIAL - accepted scope limitation: findings 1,3,4 FIXED; finding 2 UNVERIFIED because hosting undecided (ADR-019). Closing requires PM written acceptance of this deviation.`)
- [x] Batas keamanan/privasi, failure handling, OpenAPI, dan kontrak endpoint direview terhadap implementasi final (`ACCEPTED WITH DEVIATION (PM 2026-12-14, ADR-027) — PARTIAL - accepted scope limitation: chat-only parity proven (4 tests); A14 global DEFERRED (separate scope). Closing requires PM written acceptance.`)
- [x] Demo chat tanpa key berfungsi; bukti jalur LLM berupa transkrip/video tanpa kebocoran key (`ACCEPTED WITH DEVIATION (PM 2026-12-14, ADR-027) — PARTIAL` — no-key API demo dieksekusi 2026-12-10T08:53:58Z dengan `demo_no_key_capture_v5.sh` SHA `60cd7fa87dc41668a4075be00b4225b3dc03e65cf58c71102c491f4e4c77d526` pada venue 2: S1 `bm-01` HTTP 200 `LOCAL`/`OPENING_HOURS` [jawaban terpotong 300 karakter; jawaban asli penuh belum diverifikasi], S2 `bm-10` HTTP 200 `ADVANCED_AI_REQUIRED`/`ADVANCED_CONVERSATION`, baseline 0 -> final 2 baris ID 24 & 25, `llm_provider` NULL, `context_sha256` NULL, secret scan 0; BYOK live archive `byok_demo_20261211_144401/`: exit 0, HTTP 200 `LLM`/`GROQ`, winner `openai/gpt-oss-20b`, one new route-log row ID 26, token fields present, 64-hex `context_sha256`, leak scans 0. BYOK offline fixtures `success` and `success_120b` both use corrected intent `ADVANCED_CONVERSATION`; 11 cases passed offline. PM ratification is recorded in ADR-027; execution occurred before written PM GO and ratification does not retroactively authorize it. The historical BYOK video reference is retained, but Stage 3A.4 could not locate or reverify the file. No-key video is unavailable and a complete console transcript was not created. `FR-CHAT-12` UI button remains `OPEN` per ADR-027.)
- [x] README dan dokumentasi turunan mencerminkan status yang benar; tidak ada klaim benchmark, biaya, akurasi, atau provider yang belum dibuktikan (`PARTIAL` — Owner reviewed the reconciliation; PR #22 remains historical evidence, and this reconciliation is a direct-main update. `ADR-027` tetap `PROPOSED`; paritas global `A14` tetap `UNPROVEN / DEFERRED`; `FR-CHAT-11` dan `FR-CHAT-12` tetap `OPEN`; pricing tetap `UNSET`; required Docker and Secret Scan workflows on the documentation-only main commit passed; API and ML workflows were correctly not triggered by path filters. Formal PM/Owner final acceptance is recorded below.)
- [x] Prekondisi data venue 2 untuk demo diverifikasi read-only (`PASS` — venue 2 `Lantern Quarter`: 12 AVAILABLE tables, 20 active products, 3 active FAQs, 1 active promotion; baseline pra-demo 0 `chat_route_logs`, kini 2 baris ID 24 & 25 pasca no-key demo; tanpa seeder/write manual).
- [x] Prekondisi eksekusi demo aktual: `ACCEPTED WITH DEVIATION (PM 2026-12-14, ADR-027) —` capture script lulus safety review sebelum eksekusi, persetujuan Owner untuk setiap operasi yang mengubah state database, serta catatan bahwa waiver rebuild stack lokal merupakan amandemen eksplisit di bawah `ADR-027` (`PROPOSED`, bukan penghapusan syarat DoD awal). `sha256sum -c` reports 7/7 `OK` on committed no-key (4) and BYOK (3) archive files at commit `9cb4045`; `.gitattributes` marks `docs/evidence/** -text`. BYOK offline test exited 0 for 11 cases without curl/psql/docker shim invocation; fixtures `success` and `success_120b` use corrected intent `ADVANCED_CONVERSATION`. PM ratification is recorded; execution occurred before written PM GO, and ratification does not retroactively authorize it.
- [x] Video dari eksekusi demo nyata tersedia (`ACCEPTED WITH DEVIATION` — historical reference: `2026-12-11 14-43-49.mp4`, SHA-256 `245558326fe1104687bbf4c25014c63aedd6c333647ac11d356839bbf528696a`; the historical record says the Owner watched the full BYOK video and confirmed no key was visible. Stage 3A.4 could not locate or reverify the file in the searched workspace; its current availability and contents are not independently verified. No-key video is unavailable.)
- [x] Transcript aktual yang tersanitasi tersedia dan ditinjau sebelum dikutip sebagai bukti (`ACCEPTED WITH DEVIATION (PM 2026-12-14, ADR-027) — a complete console transcript was not created; sanitized JSON archives were accepted as substitute evidence. The referenced BYOK video file could not be located or reverified by Stage 3A.4. This is not a technical PASS for the missing transcript or video.`)
- [x] PM dan Owner memberi penerimaan akhir sub-fase 10.7 (`CLOSED WITH ACCEPTED DEVIATIONS — 2026-12-15`; CI release evidence: Docker workflow #49 SUCCESS and Secret Scan workflow #49 SUCCESS on `890c849`. API and ML push workflows were not triggered because documentation-only changes are excluded by their path filters.); FR-CHAT-11 dan FR-CHAT-12 tetap OPEN dan ditunda ke pekerjaan frontend berikutnya.

**DoD Fase 10 (keseluruhan — setiap butir ditutup berdasarkan bukti teknis atau deviasi yang secara tertulis diterima; status CLOSED WITH ACCEPTED DEVIATIONS per 2026-12-15)**

- [x] 11 intent; θ dipilih dari validation set; held-out test hanya dipakai sekali (**ACCEPTED WITH DEVIATIONS — PM 2026-12-15**. Theta kanonik `0.2663504950761663`, sesuai hasil Python 3.12.9/CI, Spring BigDecimal, candidate metadata, dan external heldout v2 freeze manifest. Python 3.10.6 `0.2663504950761665` tetap dicatat sebagai platform-specific floating-point reproduction difference; historical B2 metrics are unchanged. Heldout v1 remains `FAIL` at 89/100. Heldout v2 is a separate evaluation history created after the v1 failure and evaluated once outside the repository; previously accepted results are pooled 187/200 and routed OOS 98/100. v2 is accepted as technical evidence with an external-artifact provenance deviation. This does not establish production accuracy or a fully reproducible blind test.)
- [x] Laporan P/R/F1 per kelas, confusion matrix, baseline keyword, aturan anti-leakage (`PASS` untuk metrik tertera dan CI gates PR #22: P/R/F1 per intent, macro-F1, confusion matrix, dan exploratory keyword baseline tersedia pada `ml-service/reports/chat_classifier_b2_modelk_spec_validation.md`; data merupakan hasil validasi sintetis/hand-labeled, bukan akurasi produksi atau blind test; exact dan near-duplicate CI gates pada PR #22 lulus; keterbatasan provenance/path `val_v2.jsonl` eksternal tetap terdokumentasi sebagai deviasi Phase 10.6)
- [x] Alur: rate limit → validasi → classify → lokal / refusal / BYOK / `ADVANCED_AI_REQUIRED` (`PASS` — rate limiting berjalan sebelum parsing request body; validasi controller berjalan sebelum klasifikasi; `ChatService` menerapkan klasifikasi dan routing yang mencakup jalur `LOCAL`, `REFUSED`, `ADVANCED_AI_REQUIRED`, dan `BYOK`; `OUT_OF_SCOPE` dengan confidence di bawah θ dapat menghasilkan `ADVANCED_AI_REQUIRED`, tetapi `ChatLlmEligibility` mencegah intent `OUT_OF_SCOPE` dikirim ke LLM provider. Dibuktikan oleh `ChatApiIntegrationTests#routingThresholdsAndClassifierDownBehaviors`, `ChatApiIntegrationTests#rateLimitBurstAndOrdering`, `ChatRoutingPolicyTests`, `ChatServiceTests`, `ChatLlmGapIntegrationTests`, serta 54 targeted backend tests lokal)
- [x] Fallback Spring maksimal 5 kategori (`PASS` — `ChatFallbackCategory` mendefinisikan tepat 5 kategori, `ChatFallbackMatcher` berisi aturan deterministik terkait, `ChatFallbackMatcherTests` lulus, dan 54 targeted backend tests lokal lulus)
- [x] Keamanan BYOK backend: `X-AI-Provider` dan `X-AI-Key` hanya diterima lewat header dan disimpan in-memory selama request; skenario yang diuji tidak menampilkan key di log, respons, maupun kolom `chat_route_logs` (`PASS`, scoped to tested scenarios — `LlmSecurityAuditTests`, `ChatLlmSecurityIntegrationTests`, dan 54 targeted backend tests lokal)
- [x] Keamanan BYOK frontend: UI harus menjelaskan secara akurat bahwa key dikirim ke backend NightVenue lalu diteruskan ke provider terpilih dan tidak boleh berkata "key tidak keluar dari browser" (**ACCEPTED WITH DEVIATION — PM 2026-12-15**. Phase 10 overall scope deviation; frontend implementation is not claimed complete and no frontend wording is claimed implemented or tested. `FR-CHAT-11` and `FR-CHAT-12` remain `OPEN`. BYOK keys are transmitted to the NightVenue backend and then forwarded to the selected provider; do not claim the key never leaves the browser. Owner acceptance recorded in ADR-027 applies to its recorded Phase 10.7 deviations; ADR-027 remains `PROPOSED`.)
- [x] `chat_route_logs` tanpa isi pesan/key/konteks pada skenario yang diuji (dibuktikan `ChatRouteLogRepositoryIntegrationTests` / `ChatLlmGapIntegrationTests`, bukan audit seluruh database).
- [x] Bukti D (eksekusi benchmark pilot): benchmark pilot 11 prompt dieksekusi 2026-12-09 (Groq `VALID=true`, Gemini `VALID=true`; lihat `docs/evidence/phase10_6/benchmark_report.md` dan keterbatasannya).
- [x] Bukti D (biaya/penghematan): pricing tetap `UNSET`, sehingga angka biaya dan persentase penghematan `NOT COMPUTABLE` (**ACCEPTED WITH DEVIATION — PM 2026-12-15**; no cost, savings percentage, or ROI claim is made.)
- [x] Demo chat tanpa key berfungsi; video + transkrip aktual tersanitasi tersedia (**ACCEPTED WITH DEVIATION — PM 2026-12-15; Owner agreed.** Available evidence is the existing no-key API archive and route-log record; its checksum entries verify 4/4 files. The BYOK archive checksum entries verify 3/3 files. These checksums confirm archive integrity only. The archived S1 response is truncated to 300 characters and its complete original response is unverified. No-key video is unavailable and a complete console transcript was not created. The historical BYOK video reference (`2026-12-11 14-43-49.mp4`, SHA-256 `245558326fe1104687bbf4c25014c63aedd6c333647ac11d356839bbf528696a`) remains documented, but Stage 3A.4 could not locate or reverify the file in the searched workspace. This is an accepted Phase 10 overall scope deviation, not a technical PASS for the missing video or transcript. Phase 10 was closed with accepted deviations on 2026-12-15.)

Fase 10 dan sub-fase 10.7 ditutup pada 2026-12-15 dengan ACCEPTED WITH DEVIATIONS berdasarkan penerimaan akhir PM dan Owner. FR-CHAT-11/12 tetap OPEN dan ditunda; ADR-027 tetap PROPOSED.

### Fase 11 — Bukti, hardening, README

**DoD**

- [x] Bukti A–D memuat angka hasil pengukuran sebenarnya (ADR-016); tidak ada angka contoh — **ACCEPTED WITH LIMITATIONS**: Evidence A (concurrency: 10 test runs, 1,000 ops, 110 successes, 890 expected rejections, 0 unexpected; local API 50 samples p50/p95/p99 373/513/519 ms); Evidence B (2026-12-19 rerun: 2 webhook deliveries HTTP 200, payment/order version 0→1, 1 event, 1 settlement audit, inventory 120→120 items unchanged, ledger 6,241→6,241 rows unchanged, provider mock); Evidence C (validation confusion matrix, synthetic forecast MAE, heldout v2 UNVERIFIED); Evidence D (pricing UNSET, cost NOT COMPUTABLE). All measurements are local/seeded/synthetic; no production workload.
- [x] README: arsitektur, cara jalan, trade-off, keterbatasan jujur (BYOK, bottle QR, data sintetis)
- [x] Review index (`EXPLAIN`) pada query kritis — **ACCEPTED WITH LIMITATIONS**: 2026-12-19 run produced 14 execution plans (7 demo + 7 synthetic) on PostgreSQL 17.4 with Flyway v15; `\echo` confirms `synth_order_id=2`, `synth_shift_id=1`. Synthetic dataset is not production workload; index proposals remain unapproved; no new index/migration added.
- [ ] Deploy publik + health check pasca-deploy
- [x] Audit lintas-berkas akhir; narasi README oleh Owner + PM, agent menyuplai bukti

> **Catatan pengecualian DoD 4 (diperbarui 2026-12-30):** Phase 11 tetap `IN PROGRESS`; DoD 4 (`Deploy publik + health check pasca-deploy`) belum dicentang. Berdasarkan ADR-029, pengecualian terbatas berlaku untuk PR1, PR2-A, PR2-B1, dan PR2-B2 (per 2026-12-24, implementasi dan merge saja), serta PR #37 (2026-12-30, implementasi dan merge saja). Pengecualian PR2-B1 disetujui Owner dan PM pada 2026-12-22 untuk scope minimum-spend clarification `quickReplies` saja. Pengecualian PR #37 tidak berlaku otomatis untuk PR berikutnya, tidak menghapus kewajiban deployment publik atau health check pasca-deployment, tidak menutup Phase 11, dan tidak menghapus kewajiban menyelesaikan DoD 4 sebelum Phase 12 ditutup atau README dinyatakan portfolio-complete. PR3 tetap NOT AUTHORIZED. (Historis 2026-12-23: sebelum keputusan 2026-12-24, belum ada pengecualian DoD 4 untuk PR2-B2.)

### Fase 12 — Chat UX & Domain Conversation (Tier 2)

**Status (2026-12-30): IN PROGRESS — PR1 (#24), PR2-A (#28), AND POST-MERGE FIX (#29) MERGED; D8 TRACK B EXECUTED AND PM-ACCEPTED WITH LIMITATIONS (FROZEN/GOLD-INTENT BACKEND COMPARISON, NOT MODEL K ACCURACY); PR2-B1 IMPLEMENTED + PUSHED; OWNER-RUN FOCUSED 181/181 AND FULL 1,188 (7 SKIPPED) MAVEN BUILDS SUCCESSFUL; CLAUDE QA PASS WITH NON-BLOCKING FINDINGS (REVIEW INDEPENDENCE LIMITED); B1 MERGED (#30), PR CI 4/4 SUCCESS; PR #31 merged the documentation/governance reconciliation; ENDPOINT MODEL K VERIFICATION PASS (OpenCode owner-provided runtime report, archived at `docs/evidence/phase12/pr2b1-runtime/report.md`, cases R1–R12); PR2-B2 REOPENED for design and evaluation preparation only (historical status 2026-12-23: Owner instruction 2026-12-23; D2–D5 PM RECOMMENDED (2026-12-23) - PENDING OWNER APPROVAL; implementation NOT AUTHORIZED; DoD 4 exception NOT GRANTED); PR2-B2 IMPLEMENTATION AUTHORIZED (Owner approved D2–D5 2026-12-24; PM verdict GO WITH CONDITIONS; scoped Phase 11 DoD 4 exception granted for PR2-B2 implementation and merge only; frontend `lastIntent` UNVERIFIED); merged PR #34 (d3af880, 2026-12-24), #35 (1bb4820, 2026-12-26), #36 (dcfe67f, 2026-12-28), and #37 (e7f888e, 2026-12-30); Runtime B2 with actual Model K remains UNVERIFIED-in-repo and not archived; frontend `lastIntent`/`quickReplies` remain UNVERIFIED; PR3 NOT AUTHORIZED.**

**Riwayat status 2026-12-17:** ADR-028 keseluruhan berstatus PROPOSED; hanya pengecualian terbatas PR1 yang diterima saat itu. Phase 11 tetap menjadi gerbang default untuk scope Phase 12 lainnya; lihat pembaruan terkini di bawah dan ADR-029.

**Tujuan**: meningkatkan chatbot pelanggan NightVenue dengan memprioritaskan jalur tanpa
API key eksternal. Phase 10 tetap `CLOSED WITH ACCEPTED DEVIATIONS` per 2026-12-15;
riwayat dan deviasinya tidak diubah oleh fase ini.

**FR pendamping (usulan, belum disetujui)**: FR-CHAT-13..16 tetap berstatus usulan dan belum disetujui; persyaratan tersebut belum tercantum dalam PRD.md.

**Pelaksanaan aktual PR1 (bukan usulan):**
- PR: `#24`
- Branch: `feature/phase12-chat-area-matching`
- Commit: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`
- Base: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`
- Status PR #24 pada 2026-12-17: OPEN, belum merged. Status dan bukti merge wajib diperbarui setelah merge benar-benar terjadi.
- Update 2026-12-18: PR #25 merged 2026-12-18 03:15 WIB (`eea77d06d7568319e5888a4c8d2edbc56d6ef6de`); PR #24 merged 2026-12-18 03:45 WIB (`942a1ac2eeff1e5fa228dc0704f8b9e037a33ea9`).

**Scope aktual PR1 (area-specific minimum spend + controlled NLG):**
- Deterministic whole-token/whole-phrase matching untuk nama area `venue_tables`.
- Jawaban minimum-spend spesifik per area (identik, bervariasi, nol, campuran nol+positif).
- Multi-area eksplisit → klarifikasi deterministik.
- Tiga varian bahasa Indonesia deterministik untuk area yang ter-resolve.
- Pesan asli pelanggan diteruskan ke jalur LOCAL dan FALLBACK.
- Perilaku venue-wide (legacy) dipertahankan bila tidak ada area unik yang cocok.
- Data dari `findActivePublicTables(venueId)` yang sudah ada dipakai ulang.
- **Tidak ada** query database tambahan, migrasi, perubahan Model K, ML-service, OpenAPI, ChatResponse, atau panggilan LLM eksternal.

**Yang TIDAK diimplementasikan di PR #24 (didefer):**
- Category matching (D1). `ChatRepository.findActiveProductsWithCategory` tetap tidak memfilter `c.is_active`. D1 tetap `DEFERRED — OUTSIDE PR #24`.
- `quickReplies`, `lastIntent`, konteks satu giliran, `effectiveIntent` (PR2).
- Reorder konteks BYOK, FAQ retrieval untuk LLM (PR3).
- Semua item di "Explicit exclusions" ADR-028 §9.

**Deviasi baseline (D8 — historical retrospective-evaluation plan; executed with limitations):**
Baseline 30–50 pertanyaan yang dibekukan sebelum PR1 **tidak tercapai**; evaluasi retrospektif Track B dijalankan pada 30 pertanyaan dan PM menerimanya dengan batasan pada 2026-12-21. Perbandingan backend menggunakan frozen/gold expected intents dari test-only stub, bukan Model K, sehingga tidak mengukur akurasi klasifikasi Model K. Hasil terkoreksi: baseline 16 FAIL / 13 PASS / 1 UNRESOLVED; PR1 6 FAIL / 23 PASS / 1 UNRESOLVED; delta 10 IMPROVED / 19 SAME / 1 UNRESOLVED / 0 WORSE. D8-24 tetap unresolved; adjudikasi koreksi laporan masih menunggu independent re-review. Rincian protokol, batasan, dan bukti tercatat di `docs/DECISIONS.md`, ADR-028 §6 D8 dan `docs/evidence/phase12/d8/`.

**Snapshot prasyarat implementasi PR1 (2026-12-17; historical; later decisions are recorded in dated updates below):**
1. Phase 11 belum CLOSED (IN PROGRESS), tetap gerbang default Phase 12; pengecualian PR1 tidak berubah.
2. ADR-028 keseluruhan tetap PROPOSED; hanya pengecualian terbatas PR1 yang diterima melalui addendum 2026-12-17.
3. D1 `DEFERRED`; D2–D5 `PENDING PM` (PR2); D6 `PENDING PM`; D7: deviasi PR1 DITERIMA TERBATAS (implementation model NOT VERIFIED; independensi reviewer NOT ESTABLISHED). Penugasan author/reviewer untuk PR berikutnya tetap PENDING PM. D8 `PM APPROVED — RETROSPECTIVE EVALUATION PLAN; EXECUTION REQUIRED BEFORE PR2`.
4. Otorisasi PM/Owner eksplisit untuk PR1 diberikan 2026-12-17.
   Otorisasi ini hanya merupakan persetujuan atas pengecualian urutan Phase 11 untuk PR1, bukan persetujuan merge PR #24.
5. D7: deviasi PR1 DITERIMA TERBATAS (implementation model NOT VERIFIED; independensi reviewer NOT ESTABLISHED). Penugasan author/reviewer untuk PR berikutnya tetap PENDING PM. Penulis PR1 dilaporkan OpenCode (execution tool); reviewer dilaporkan Claude dengan keterbatasan sebagaimana ADR-028 addendum.
6. Penulis dan reviewer wajib merupakan model yang berbeda untuk setiap PR Phase 12. Untuk PR1, independensi belum terbukti karena implementation model NOT VERIFIED. Deviasi D7 diterima secara terbatas untuk PR1 saja dan tidak berlaku untuk PR berikutnya.

**Register keputusan Phase 12 (diperbarui)**

| ID | Keputusan | Status |
|----|-----------|--------|
| D1 | Koreksi retrieval kategori nonaktif | **DEFERRED — OUTSIDE PR #24** |
| D2 | `lastIntent` opsional dan desain ulang contract test | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D3 | Kebijakan OOS: Option A atau Option B | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D4 | Bukti kelanjutan satu giliran | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D5 | `effectiveIntent` dan semantik `intent`/telemetry/serialisasi | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D6 | Penomoran fase dan heading fitur ditunda | PENDING PM |
| D7 | Deviasi PR1 | DITERIMA TERBATAS (implementation model NOT VERIFIED; independensi reviewer NOT ESTABLISHED). Penugasan author/reviewer untuk PR berikutnya tetap PENDING PM. |
| D8 | Evaluasi retrospektif Track B, 30 pertanyaan | EXECUTED; PM ACCEPTED WITH LIMITATIONS (gold-intent backend comparison, not Model K accuracy); D8-24 unresolved; corrected-report re-review pending |

**Usulan PR2 ADR-028 (2026-12-16; superseded for PR2-A only by the approved scope below):** Clarification, Quick Replies & One-Turn Context.
**PR3 — BYOK LLM Context Improvement** (NOT AUTHORIZED)

#### Snapshot tata kelola PR2-A — 2026-12-21 (historical; superseded by merge/status updates below)

- PR1 (`#24`) is merged.
- D8 Track B is **ACCEPTED WITH LIMITATIONS** by the PM. It compares backend behavior under frozen gold intents and does not evaluate Model K accuracy.
- The PM approved ADR-028 scope and policy for **PR2-A only**, limited to existing `MINIMUM_SPEND` and `VENUE_AREA` behavior. The full rules and exclusions are recorded in the ADR-028 PR2-A addendum in `docs/DECISIONS.md`.
- Snapshot 2026-12-21 (historical): PR2-A implementation was **in progress**. PR2-A was later merged (#28), followed by the post-merge fix (#29). Phase 12 is not marked complete.
- Responsibility assignment: Codex — implementation author; Claude — sole independent code reviewer and QA. GitHub Copilot — documentation/evidence support; GPT — PM approval; Rangga — Owner. Claude's independent review and QA have not yet occurred.
- Phase 11 remains **IN PROGRESS**; DoD 4 remains unchecked. The ADR-029 exception applies only to PR2-A and does not close Phase 11.
- Pada snapshot 2026-12-21, PR2-B dan PR3 masih **NOT AUTHORIZED**. Status tersebut kemudian diperbarui secara terbatas untuk PR2-B1 melalui extension ADR-029 tanggal 2026-12-22; PR2-B2 dan PR3 tetap tidak diotorisasi untuk implementasi.

#### Pembaruan tata kelola PR2-B1 — 2026-12-22

- PR1 (`#24`), PR2-A (`#28`), dan post-merge fix (`#29`) merged ke `main`.
- PR2-B1 dibatasi pada `quickReplies` untuk klarifikasi minimum spend area. PR2-B2 dan PR3 tidak termasuk scope.
- **REPOSITORY-VERIFIED:** branch `feature/phase12-pr2b-chat-ux`, base `9a3fe013ee5e3b1896238073593b04852de777c9`, tiga commit di atas base. Feature commit `ae3e120f2e19442d26ef35d2360f659d3e363c8e` sudah di-push; remote branch cocok. B1 kemudian merged ke `main` (PR #30, merge `cfde96cc52d5f14af55fcf29c81edfb8316a34b3`).
- **OWNER-CONFIRMED; Surefire reports inspected:** focused Maven 181 tests, 0 failures/errors/skips; full Maven 1,188 tests, 0 failures/errors, 7 skipped; kedua run `BUILD SUCCESS`. Owner menjalankan suite; hasil ini bukan GitHub Actions.
- Claude melaporkan `PASS WITH NON-BLOCKING FINDINGS`; independensi review terbatas karena Claude ikut planning. Celah eksplisit pada test punctuation/Unicode dilaporkan non-blocking.
- **PENDING (historical, superseded):** uji `/api/v1/chat` dengan Model K aktual dan seeded venue areas. GitHub Actions PR CI pada head `0657cf7`: `build-test`, `docker`, `secret-scan`, `lint-test` success. Superseded by OpenCode owner-provided runtime verification 2026-12-23: backend runtime PASS using actual Model K classifier; cases R1–R12 archived at `docs/evidence/phase12/pr2b1-runtime/report.md`. PR #31 merged the documentation/governance reconciliation.
- **UNVERIFIED:** frontend consumption/rendering `quickReplies`; sebab Surefire fork-JVM shutdown warning. Rincian tujuh skip tercatat pada `docs/DECISIONS.md`.
- Phase 11 tetap `IN PROGRESS`; DoD 4 tetap terbuka. (Historis 2026-12-22/2026-12-23, superseded 2026-12-24:) ADR-029 exception hanya berlaku bagi PR1, PR2-A, dan PR2-B1. PR2-B2 REOPENED for design and evaluation preparation only (Owner instruction 2026-12-23); implementation NOT AUTHORIZED; tidak ada implementasi, perubahan API, atau perubahan routing dari B2. (Status kini per 2026-12-24: D2–D5 OWNER APPROVED, PM GO WITH CONDITIONS, PR2-B2 implementation AUTHORIZED dengan pengecualian DoD 4 terbatas untuk B2 saja.) PR3 `NOT AUTHORIZED`. Tidak ada implementation PR baru untuk B1.

---

## 3. Fitur Ditunda (di luar scope fase aktif; memerlukan persetujuan PM)

Reservasi, recipe versioning, last call, void anomaly, reaktivasi botol email, simulasi what-if, loyalty, transfer stok, password recovery, refund, laporan penjualan, split per item, VOID per item, re-issue QR token.

---

## 4. Urutan Potong

1. Tier 1 **tidak pernah** dipotong.
2. Potong Tier 2 dari belakang: Fase 10 sebelum Fase 9.
   Usulan perubahan (PENDING PM, D6): Fase 12 dipotong sebelum Fase 9. Usulan ini belum berlaku sampai D6 diputuskan PM; status Fase 10 tetap `CLOSED WITH ACCEPTED DEVIATIONS`.
3. Bukti A dan B tidak boleh dilewati.
4. Bila ragu, potong fitur, bukan test.

Kesiapan: `CORE_PORTFOLIO_READY` = Tier 1 + Bukti A/B + deployment + README + understanding gate. `FULL_NIGHTVENUE_READY` = core + Tier 2 + Bukti C/D. Memotong Tier 2 tidak membatalkan status core.
