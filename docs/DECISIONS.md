# DECISIONS — Architecture Decision Records NightVenue

Satu-satunya tempat ADR. `APPLICATION_ARCHITECTURE.md` hanya menunjuk ke sini.

**Aturan membuka ulang keputusan** (dari PM sync): hanya untuk (1) celah keamanan, (2) risiko korupsi data, (3) batasan deployment yang mustahil, (4) kegagalan performa yang *terukur*, (5) requirement yang saling bertentangan. Alasan seperti "framework lain lebih keren" tidak valid. ADR baru diajukan tertulis ke PM sebelum diimplementasikan.

| ADR | Judul | Status |
|---|---|---|
| 001 | Business Day Cutoff | Accepted |
| 002 | Cashier Shift dan Batas Business Day | Accepted |
| 003 | Stock-at-Order + atomic conditional UPDATE | Accepted |
| 004 | VOID sebagai kompensasi (disposition + exactly-once) | Accepted |
| 005 | Model pembayaran: Order 1:N Payment | Accepted; provider-specific clauses partially superseded by approved ADR-022 |
| 006 | Webhook: signature vs idempotency | Accepted; provider-specific clauses partially superseded by approved ADR-022 |
| 007 | Uang dan kuantitas | Accepted |
| 008 | Dua repo, modular monolith Spring, ML di repo backend | Accepted |
| 009 | Same-origin lewat Next.js rewrites, refresh token cookie | Accepted |
| 010 | Customer terpisah dari user | Accepted |
| 011 | Hybrid chat routing | Accepted |
| 012 | Spring deterministic fallback (bukan classifier kedua) | Accepted |
| 013 | BYOK: jalur key, penyimpanan, teks UI | Accepted |
| 014 | Batas FastAPI dan aturan evaluasi ML | Accepted |
| 015 | Forecasting dibandingkan baseline | Accepted |
| 016 | Kebijakan metrik jujur | Accepted |
| 017 | Scope Month-1, deferred scope, urutan potong | Accepted |
| 018 | Kebijakan versi framework | Accepted |
| 019 | Target hosting backend | **Proposed** (diputuskan setelah spike Phase 1) |
| 020 | Verifikasi kepemilikan botol (QR token) | Accepted |
| 021 | Phase 5C VOID dan SERVE | Accepted |
| 022 | Xendit Payment Requests v3, M3-A/V9 scope, and M4 contract notes | **Approved with binding notes** |
| 023 | Runbook operasional: diagnostik read-only untuk payment QRIS Xendit yang belum tuntas (M5-C) | Accepted |
| 024 | Model K untuk Chat Intent Classifier dan Validasi B2 | Accepted untuk konfigurasi Model K, dataset kanonik, protokol validasi B2, pengecualian near-duplicate, dan endpoint classifier internal (Round B2 CLOSED, Round C dan Round D diterima PM; Round D: komit 3e1f2a5 dan f27f056, CI run #5 hijau). Nilai theta kanonik untuk Spring: `0.2663504950761663` (keputusan PM 2026-12-15; lihat status update di akhir ADR ini). |
| 025 | Phase 10.3 Spring Chat API: implementasi routing, kontrak error, dan route log fail-closed | Accepted (implementasi; PR #17 merged) — butir PENDING 1–7 tetap terbuka |
| 026 | Phase 10.5 Telemetri chat: model dan versi tarif, estimasi biaya, dan semantik NULL | Accepted — PR #19 merged (`0cd5b7c8`) |
| 027 | Phase 10.7 backend-only API demo, contract-documentation limitation, and acceptance deviations | **PROPOSED** |
| 028 | Phase 12 Chat UX & Domain Conversation | **PROPOSED overall; greeting/farewell addendum ACCEPTED scoped (2026-12-30); limited PR1 exception, PR2-A scope, PR2-B1 slice, and PR2-B2 approval (2026-12-24, PM GO WITH CONDITIONS) recorded in dated addenda; no overall acceptance** |
| 029 | Phase 11 DoD 4 deferral exception for Phase 12 work | Accepted — scoped exceptions for PR1, PR2-A, PR2-B1, PR2-B2 (2026-12-24), and PR #37 (2026-12-30) only; Phase 11 remains IN PROGRESS |

---

## PM Decision — Idempotency-Key on POST /orders (Phase 5A)

Approved for Phase 5A. `POST /api/v1/orders` requires a UUID `Idempotency-Key` for both table and walk-in orders. Scope is `ORDER_OPEN`, with identity `(scope, user_id, key)`; the cashier identity comes only from the JWT. The normalized request hash uses `venueId|tableId|customerId`, with null values represented by `-`.

An identical retry returns HTTP 201 and the original creation-time response snapshot without creating another order, consuming another sequence value, or touching the table. Reusing the key with a different normalized payload returns 422. The snapshot is stored and replayed through the normal response serializer.

Records are retained for at least 24 hours. Cleanup is deferred; after a record is actually removed, replay of an old key is no longer guaranteed. This decision reverses the earlier required-list that omitted order opening and extends item 4 of the Phase 5 Definition of Done in PHASES.md.

---

## PM Decision — Tax Base and Financial Calculations (Phase 5B)

The service-charge and tax calculation base is a NightVenue product rule decided by PM. It is not sourced from PRD/ADR-007 and is not a statement about Indonesian tax law.

The approved formula is:

```text
base = subtotal - discount_amount
service_charge_amount = applyBps(base, service_charge_bps)
tax_amount = applyBps(base, tax_rate_bps)
total_due = base + service_charge_amount + tax_amount
```

`MoneyMath.applyBps(base, bps)` uses BigDecimal, divides by 10000 with `RoundingMode.HALF_UP`, and converts with `longValueExact()`.

---

## ADR-001 — Business Day Cutoff

### Status
Accepted.

### Context
Nightlife venues operate beyond calendar midnight. An order at 02:00 may operationally belong to the same venue night that started at 20:00 on the previous calendar date.

### Decision
Each venue defines `timezone` and `business_day_cutoff_hour` (0–23, default demo `6`).

A canonical `BusinessDateService` calculates the operational date:

```text
local         = instant.atZone(venue.timezone)
business_date = local.toLocalDateTime().minusHours(cutoffHour).toLocalDate()
```

`LocalDateTime` subtracts wall-clock hours across DST transitions; `ZonedDateTime.minusHours` subtracts elapsed hours and can assign the wrong business date.

| Waktu lokal (Asia/Jakarta), cutoff = 6 | business_date |
|---|---|
| 2026-10-24 02:30 | 2026-10-23 |
| 2026-10-24 05:59:59 | 2026-10-23 |
| 2026-10-24 06:00:00 | 2026-10-24 |
| 2026-10-23 20:00 | 2026-10-23 |

Kasus DST (pembuktian mengapa `LocalDateTime` wajib):

| Instant (UTC) | Zona venue | cutoff | Waktu lokal | business_date |
|---|---|:-:|---|---|
| 2026-03-08T10:00:00Z | America/New_York | 6 | 2026-03-08 06:00 EDT (DST mulai 07:00Z) | 2026-03-08 |

`ZonedDateTime.minusHours(6)` pada kasus ini menghasilkan 2026-03-07 (salah).

Cutoff `0` berarti sama dengan tanggal kalender. Tidak ada modul lain yang boleh menghitung business date sendiri; waktu "sekarang" selalu dari `Clock` yang diinjeksi (agar boundary dapat diuji).

Records yang butuh pengelompokan hari operasional menyimpan `business_date` **saat dibuat** dan tidak pernah dihitung ulang. Tabel mana yang menyimpan, beserta alasannya per tabel, ada di `DATABASE.md` bagian "Audit business_date".

### Consequences
- Laporan, shift reconciliation, forecasting, dan analisis pembayaran memakai Business Date.
- Tengah malam kalender tidak otomatis membuat hari operasional baru.
- Order yang dibuka sebelum cutoff dan dibayar sesudahnya: `orders.business_date` = saat dibuka, `payments.business_date` = saat dibayar. Keduanya benar menurut definisinya dan dapat berbeda satu hari. Laporan wajib menyebut basis yang dipakai.
- Mengubah `business_day_cutoff_hour` venue tidak mengubah record lama.

Decision is locked.

---

## ADR-002 — Cashier Shift dan Batas Business Day

### Status
Accepted.

### Context
A cashier may open a shift before midnight and continue working after midnight.

### Decision
One cashier shift belongs to exactly **one Business Date**, inherited from its opening time. Calendar midnight does not split a shift. A shift must not silently remain open beyond the next Business Day cutoff: when the cutoff is reached while the shift is still `OPEN`, status becomes `MANAGER_REVIEW` and reconciliation must be explicitly resolved.

Catatan implementasi (menutup celah yang tidak tertulis di dokumen PM):

1. **Atribusi kas memakai `payments.shift_id`, bukan `business_date`.** Karena order dan pembayaran bisa melewati cutoff, mengagregasi kas per tanggal akan salah attribusi. `expected_cash = opening_float + SUM(amount) payment CASH berstatus PAID dengan shift_id = shift ini`.
2. **Pengecekan cutoff ada di jalur request**, bukan hanya di job. Pembuatan payment menolak (409 `SHIFT_NOT_OPEN`) jika `shift.status != OPEN` atau `shift.business_date != businessDate(now)`. Job terjadwal hanya membalik status OPEN → MANAGER_REVIEW; ia tidak menjadi satu-satunya penjaga.
3. Satu cashier hanya boleh punya satu shift `OPEN` (partial unique index).
4. Status: `OPEN → SUBMITTED → RECONCILED` (jalur normal) dan `OPEN → MANAGER_REVIEW → RECONCILED` (jalur cutoff). Pada jalur cutoff, kas aktual dimasukkan oleh Manager saat review.
5. Variance = `actual_cash − expected_cash`. Catatan review wajib bila variance ≠ 0 atau shift berasal dari jalur cutoff.
6. Konsekuensi operasional yang diterima: kasir yang masih bekerja saat cutoff harus submit dan membuka shift baru.

### Consequences
- Midnight does not split reports.
- Shift yang tidak selesai menjadi exception operasional yang terlihat.
- Review manager dapat diaudit.

Cakupan Month-1: shift hanya merekonsiliasi **kas** (CASH). Tip, cover charge, dan bottle service sebagai alur uang tersendiri **tidak dimodelkan**. Alasan nightlife untuk shift reconciliation tetap berlaku sebagai narasi, tetapi README tidak boleh mengklaim fitur yang tidak ada.

### Addendum v2.1 (ADR-002)
Aturan CASH berlaku untuk **semua role**: setiap payment CASH harus teratribusi ke shift `OPEN` milik pemrosesnya. Manager/Admin yang menerima tunai membuka shift sendiri ("role ≠ mode kerja"). Review shift tidak boleh dilakukan oleh pemilik shift (BR-30).

---

## ADR-003 — Stock-at-Order dan atomic conditional UPDATE

### Status
Accepted.

### Context
Minuman dibuat sebelum tagihan dibayar. Memotong stok saat pembayaran sukses membuka celah antara validasi dan pemotongan (oversell). Bahan seperti es dan vodka adalah baris panas; optimistic locking menghasilkan retry berantai.

### Decision
- Stok dipotong **saat item diterima ke order** (status `ORDERED`), dalam transaksi DB yang sama dengan insert item. "Order" pada istilah Stock-at-Order berarti penerimaan item ke tab, karena tab nightlife dibuka lalu ditambah bertahap.
- Pemotongan memakai `UPDATE inventory_items SET quantity = quantity - :need WHERE id = :id AND quantity >= :need`. `rows = 0` → 409 `INSUFFICIENT_STOCK` dan seluruh transaksi rollback.
- Bahan diproses terurut `ingredient_id ASC` untuk mencegah deadlock.
- Setiap perubahan menulis `inventory_transactions` (`balance_after`, `business_date`).
- Lokasi yang dipotong: satu lokasi `BAR` per venue (BR-26).
- Tidak ada Redis distributed lock tanpa bukti pengukuran.

### Consequences
- Webhook pembayaran tidak punya efek samping inventory.
- Wajib ada jalur kompensasi (ADR-004).
- Optimistic `@Version` tetap dipakai untuk entitas jarang bentrok.

### Addendum v2.1 (ADR-003): urutan operasi
`order_items` di-INSERT lebih dulu dalam transaksi yang sama sehingga `order_item_id` ada untuk `reference_id` ledger; kegagalan stok me-rollback seluruh transaksi termasuk order item. Baris order dikunci (`FOR UPDATE`) di awal. Pasangan (item, bahan) diurutkan menurut `inventory_items.id` ASC lalu `order_item_id` ASC agar satu ledger row tetap menunjuk satu item. Urutan lock global: `orders` → `payments` → `inventory_items` (ID menaik).

---

## ADR-004 — VOID sebagai kompensasi

### Status
Accepted. Memperhalus teks PM sync pada satu titik (lihat "Koreksi").

### Context
Stock-at-Order mengharuskan jalur pengembalian. Namun alasan Stock-at-Order adalah minuman *sudah dibuat* sebelum dibayar. Mengembalikan semua bahan ke stok pada setiap VOID akan mencatat stok untuk minuman yang sudah dituang.

### Decision
`POST /api/v1/orders/{orderId}/void` dengan `reason` wajib dan `disposition`:

| Status item saat void | disposition | Efek stok |
|---|---|---|
| `ORDERED` (belum disajikan) | `RESTORED` (default) | Dikembalikan lewat `VOID_RETURN` |
| `ORDERED` | `WASTED` (hanya Manager/Admin) | Tidak dikembalikan; dicatat sebagai waste di `void_logs` |
| `SERVED` | selalu `WASTED` | Tidak dikembalikan |

Aturan:
1. **Pengembalian dihitung dari ledger**, bukan dari recipe saat ini: baris `SALE_DEDUCT` milik item dibalik (`VOID_RETURN` dengan delta lawan). Perubahan recipe di antara order dan void tidak memengaruhi hasil.
2. **Exactly-once**: `void_logs.order_item_id` unik, dan transisi status order memakai conditional UPDATE (`WHERE status = 'OPEN'`) sebagai gerbang sebelum stok disentuh. Request VOID kedua → 409, stok tidak berubah.
3. Payment guard for PENDING/PAID transactions: deferred to Phase 6. Not implemented in Phase 5C. Order yang sudah dibayar belum punya jalur VOID; koreksi = refund (deferred).

Update 2026-11-13: guard implemented in Phase 6; see ADR-021 addendum.
4. Void di atas `venues.void_manager_approval_threshold` oleh CASHIER → 403 `MANAGER_APPROVAL_REQUIRED`; Manager/Admin yang mengeksekusi. Nilai ambang adalah konfigurasi (angka seed hanya contoh demo).
5. Month-1 mengimplementasikan VOID **seluruh order**. Skema (`order_items.status = VOIDED`, `void_logs` per item) sudah siap untuk item-level VOID; keterbatasan ini didokumentasikan di README.
6. Seluruh langkah dalam satu transaksi, ditutup dengan baris di `audit_logs`.

### Consequences
- Tidak ada double-restock, dibuktikan test.
- Keputusan RESTORED vs WASTED ada di tangan staf, bukan ditebak sistem; ini asumsi yang harus dijelaskan owner.

### Koreksi terhadap teks PM sync
Teks PM: "restore recipe ingredients" tanpa syarat. Itu bertentangan dengan alasannya sendiri (minuman dibuat sebelum dibayar). Diperbaiki dengan `disposition` dan pengembalian berbasis ledger.

---

## ADR-005 — Model pembayaran

### Status
Accepted. Provider-specific clauses are **partially superseded** by approved ADR-022 only; the payment-domain decisions below remain in force.

### Decision
- Historical v2.1 provider-specific decision, retained for audit: canonical methods were `CASH`, `CARD_EDC`, and `QRIS_MIDTRANS`; only QRIS used a webhook; Midtrans was behind `PaymentGateway` alongside a fake test implementation. This provider choice is partially superseded by approved ADR-022 and does not change legacy V8 rows. Note: `PaymentGateway` and `XenditPaymentRequestsV3Adapter` as named here were never implemented; the actual QRIS entry point is `QrisPaymentCreator` → `XenditClient` (raw RestClient, no SDK) — see ADR-022 addendum.
- Legacy method `QRIS_MIDTRANS` remains valid. The Xendit method/provider mapping follows the schema decisions approved in ADR-022 / V9. The domain rules in this ADR remain unchanged.
- Status payment: `PENDING, PAID, FAILED, EXPIRED, CANCELLED, REFUNDED`. `REFUNDED` dicadangkan untuk fitur refund yang deferred.
- **Order → Payment adalah 1:N** secara permanen. Order `PAID` saat `SUM(PAID) >= total_due` dan syarat minimum spend terpenuhi. Pembayaran dengan nominal (split by amount) didukung backend sejak Month-1; UI split-bill dan `payment_allocations` (split per item) deferred.
- `amount` payment ≤ sisa tagihan saat dibuat (422 bila melebihi). Kembalian tunai adalah urusan UI.
- Settlement yang datang untuk order `VOIDED` tetap dicatat (`payments.status = PAID`), order tidak berubah, dan `audit_logs` menerima aksi `PAYMENT_ON_CLOSED_ORDER` untuk ditangani manual (BR-21).
- The historical Midtrans provider choice is partially superseded by approved ADR-022; preserve legacy Midtrans rows and behavior.

**Preserved domain decisions:** Order 1:N Payment, split-payment-by-amount rules, amount reservation, order-row locking, concurrency invariants, settlement-on-VOIDED audit behavior, and the rule that external calls run outside locked database transactions.

### Consequences
Skema tidak perlu diubah ketika split-bill UI dibangun.

### Addendum v2.1 (ADR-005): konkurensi payment
- `amount ≤ total_due − SUM(PAID) − SUM(PENDING)`; PENDING menahan sisa.
- Pembuatan payment diserialkan lewat `SELECT ... FOR UPDATE` pada baris order. `Idempotency-Key` tidak menggantikan ini (hanya melindungi request identik).
- Historical v2.1 provider-specific flow, retained for audit: Midtrans was called between TX1 and TX2; a definite call failure was recorded as `FAILED`, and a PENDING payment without a provider reference was scheduled for expiry.
- The TX1/provider-call/TX2 shape remains a domain boundary, but provider-specific failure handling is superseded by approved ADR-022. An ambiguous Xendit Create must never trigger an automatic second Create: keep business status `PENDING`, keep the reservation active and BR-20 VOID protection active, and represent recovery separately. `PENDING_MANUAL_REVIEW` is not a payment business status. The operator/reconciliation procedure is OPEN.

---

## ADR-006 — Webhook: signature vs idempotency

### Status
Accepted. The distinction between sender verification and event deduplication remains in force. Midtrans-specific signature, status API, and event-key clauses are **partially superseded** by approved ADR-022 only.

### Decision
Dua mekanisme menyelesaikan dua masalah berbeda dan keduanya wajib; exact provider authentication and event-key contracts remain provider-specific:

| Mekanisme | Masalah yang diselesaikan | Tidak menyelesaikan |
|---|---|---|
| Verifikasi `signature_key` (SHA-512 dari `order_id + status_code + gross_amount + serverKey`) | Pengirim palsu / payload dimodifikasi | Pengiriman ulang notifikasi yang sah |
| Unique `(provider, event_key)` di `payment_events` | Notifikasi sah yang terkirim berkali-kali | Pengirim palsu |

The historical Midtrans Status API confirmation and signature formula are not Xendit contracts. Provider status confirmation, callback verification, and event-key shape for Xendit remain OPEN until verified. The state-machine principle that rejects backward transitions (for example, settlement followed by pending → `IGNORED_STALE`) remains applicable.

Note (2026-11-13): code-level callback-token verification (x-callback-token), Status API verification and event-key construction are implemented (ADR-022 addendum). The OPEN status above now refers to unvalidated provider-side event semantics and real provider behavior, not to missing code.

The historical `event_key = transaction_id + ':' + transaction_status + ':' + status_code` is Midtrans-specific and is not adopted for Xendit without provider-contract verification.

### Consequences
Satu panggilan eksternal tambahan per webhook. Panggilan HTTP dilakukan di luar transaksi DB yang memegang lock.

### Addendum v2.1 (ADR-006): semantik `payment_events`
`payment_events` = satu record kanonik per `event_key` (hasil dedup), bukan log setiap pengiriman. Duplikat memakai `INSERT ... ON CONFLICT DO NOTHING` (bukan menangkap exception, karena transaksi PostgreSQL batal pada pelanggaran unique). Enum `result`: `PROCESSED`, `IGNORED_STALE`, `REJECTED`. `IGNORED_DUPLICATE` dihapus. Duplikat teramati lewat log terstruktur; tabel receipt ditunda.

---

## ADR-007 — Uang dan kuantitas

### Status
Accepted.

### Decision
Uang: `BIGINT` rupiah. Kuantitas bahan: `NUMERIC(14,3)` di DB, `BigDecimal` di Java. `double`/`float` dilarang. Pajak/service dalam basis point; pembulatan satu fungsi terpusat dengan unit test.

---

## ADR-008 — Dua repo, modular monolith, ML di repo backend

### Status
Accepted.

### Decision
`nightvenue-frontend` dan `nightvenue-backend` (berisi `api/`, `ml-service/`, `infra/`). Tidak ada repo ketiga. Spring Boot adalah modular monolith package-by-feature; tidak ada microservice Java.

### Consequences
Kontrak FE–BE lewat OpenAPI: tipe TypeScript digenerate dari spesifikasi backend dan CI frontend gagal bila berubah tanpa pembaruan.

---

## ADR-009 — Same-origin dan token

### Status
Accepted.

### Decision
Browser hanya memanggil origin frontend; Next.js `rewrites` meneruskan `/api/*` ke Spring Boot. Access token JWT pendek disimpan di memori. Refresh token acak, hash-nya di Redis dengan rotasi, dikirim sebagai cookie `httpOnly; Secure; SameSite=Lax`. Reuse refresh token → seluruh sesi user dicabut.

### Consequences
Menghindari cookie lintas-situs. Seluruh panggilan API frontend harus lewat proxy.

### Addendum Phase 3 — Refresh Token Rotation and Reuse Policy

**Kebijakan reuse: STRICT.** Reuse refresh token (token yang sudah dipakai dan dirotasi dipakai lagi) mencabut **seluruh** sesi user (semua family), bukan hanya family tempat reuse terjadi. Alasan: token baru tidak dapat dikembalikan ke client karena hanya hash yang disimpan server.

**Penyimpanan tombstone:** Token lama yang sudah dirotasi **tidak langsung dihapus**. Statusnya diubah menjadi `USED` dengan TTL sisa dari token asli. Ini memungkinkan deteksi reuse sampai TTL habis. Tanpa tombstone, reuse tidak dapat dibedakan dari token random yang tidak dikenal.

**Atomicity rotasi:** Operasi rotasi (validasi token lama → tandai USED → buat token baru → perpanjang family TTL) **WAJIB atomik** menggunakan Redis Lua script. Pola GET→DEL→SET biasa rentan race condition pada concurrent refresh (dua tab, retry otomatis). `MULTI/EXEC` tidak cukup karena tidak mendukung conditional write berdasarkan hasil read.

**Resolusi IP untuk rate limiting:** Karena arsitektur Next.js rewrite, Spring melihat IP proxy. Gunakan `server.forward-headers-strategy=native` dengan `server.tomcat.remoteip.internal-proxies` dari env `APP_TRUSTED_PROXIES`. Dilarang membaca `X-Forwarded-For` secara manual atau menggunakan `ForwardedHeaderFilter` (tidak punya daftar proxy tepercaya, bisa di-spoof client).

**Konsekuensi operasional:** Dua request refresh paralel dengan token sama (dua tab, retry otomatis) menyebabkan yang kalah memicu reuse → seluruh sesi user dicabut. Frontend **WAJIB** single-flight refresh (queue request, jangan paralel). Keterbatasan ini didokumentasikan di `APPLICATION_ARCHITECTURE.md`.

---

## ADR-010 — Customer terpisah dari user

### Status
Accepted.

### Decision
Tabel `customers` dengan `user_id` nullable, agar tamu walk-in dapat memiliki botol tanpa akun login. Verifikasi usia disimpan sebagai flag + pemeriksa + waktu; **nomor identitas tidak disimpan**.

---

## ADR-011 — Hybrid chat routing

### Status
Accepted.

### Context
Chat harus tetap menjadi fitur utama (bukan FAQ statis), dapat dicoba recruiter tanpa API key, dan tidak membakar token untuk pertanyaan berulang.

### Decision
```text
Spring /api/v1/chat → rate limit → validasi input → FastAPI /ml/chat/classify
  intent lokal & confidence >= θ   → jawab dari PostgreSQL (0 token LLM)
  OUT_OF_SCOPE & confidence >= θ   → penolakan template (0 token LLM)
  ADVANCED_CONVERSATION atau confidence < θ
        → ada BYOK? LLM dengan konteks tepercaya + validasi output
        → tidak ada? ADVANCED_AI_REQUIRED
  FastAPI tidak tersedia → ADR-012
```
Sebelas intent: `OPENING_HOURS, VENUE_AREA, MENU_INFORMATION, BOTTLE_KEEPING, MINIMUM_SPEND, PROMOTION, TABLE_AVAILABILITY, RESERVATION, GENERAL_VENUE_INFORMATION, ADVANCED_CONVERSATION, OUT_OF_SCOPE`.

Aturan:
- θ dipilih dari **validation set** dan dicatat di sini setelah Phase 9. Nilai awal development hanya placeholder konfigurasi, bukan klaim.
- Classifier adalah mekanisme routing, **bukan batas keamanan**. Batas keamanan: konteks LLM hanya data publik venue, LLM tidak punya tool tulis, output divalidasi, rate limit.
- Karena reservasi deferred: `RESERVATION` dijawab dengan teks kebijakan, dan `TABLE_AVAILABILITY` menjawab **status meja saat ini**, bukan ketersediaan tanggal mendatang.
- Pemetaan intent → sumber data ada di `APPLICATION_ARCHITECTURE.md`.

### Consequences
Dua jalur kode, keduanya wajib diuji. Chat tidak memengaruhi transaksi: kegagalan chat tidak boleh menyentuh order/payment.

---

## ADR-012 — Spring deterministic fallback

### Status
Accepted.

### Decision
Bila FastAPI timeout/tidak tersedia, Spring memakai aturan regex/keyword **maksimal lima kategori**: jam buka, alamat venue, minimum spend, area venue, kebijakan bottle keeping. Dilarang: classifier Java kedua berisi 10–15 intent atau tiruan NLP. Tidak cocok → ada BYOK ? LLM : `ADVANCED_AI_REQUIRED`.

---

## ADR-013 — BYOK

### Status
Accepted.

### Decision
- Penyimpanan di browser: `sessionStorage` default; opsi "Ingat di perangkat ini" → `localStorage` dengan peringatan. Tidak ada klaim bahwa penyimpanan browser aman atau terenkripsi.
- Key dikirim di header `X-AI-Key` (+ `X-AI-Provider: GEMINI|GROQ`) ke Spring Boot, diteruskan ke provider untuk request itu saja. **Key transit melalui server NightVenue.**
- Server tidak menyimpan, tidak mencatat, dan tidak memasukkan key ke error telemetry. Test wajib membuktikan key tidak muncul di log, DB, atau respons.
- Teks UI yang akurat: *"Your API key is sent to NightVenue's backend for the current AI request and forwarded to the selected provider. NightVenue does not persist the key server-side."* Kalimat "key never leaves the browser" **dilarang** karena salah.
- `LlmProvider` adalah interface dengan dua implementasi (Gemini, Groq).

---

## ADR-014 — Batas FastAPI dan evaluasi ML

### Status
Accepted.

### Decision
FastAPI hanya: `POST /ml/chat/classify`, `POST /ml/forecast/inventory`, dan `GET /health`. Dilarang: auth, checkout, payment, mutasi inventory/bottle, aturan bisnis transaksional. Hanya dapat dijangkau dari jaringan Docker dengan `X-Internal-Token`. Kegagalan FastAPI tidak boleh menghentikan transaksi inti.

Evaluasi classifier (TF-IDF + Logistic Regression atau sekelas): training set, validation set, held-out test set, distribusi kelas, baseline keyword classifier, accuracy, precision/recall/F1 per kelas, confusion matrix, keterbatasan. **Aturan kebocoran**: set uji tidak boleh klon template dari set latih (hanya beda nama venue); wajib berisi parafrase tak terlihat dan campuran bahasa. Set uji sebaiknya ditulis terpisah dari set latih (idealnya oleh orang/agent berbeda). Dokumen menyebut: *"Evaluated using synthetic / hand-labeled portfolio data."*

Model dilatih offline, artefak (`joblib`) dibangun ke image; hanya memuat artefak buatan sendiri.

---

## ADR-015 — Forecasting dan baseline

### Status
Accepted.

### Decision
Model (regresi dengan fitur hari-dalam-minggu + tren) dibandingkan dengan baseline sederhana (rata-rata hari-yang-sama, moving average, atau minggu lalu). Respons memuat `modelMae` dan `baselineMae` dan model terpilih. Minimal 28 hari data, selain itu 422. Data konsumsi diagregasi per `business_date` dari ledger (`SALE_DEDUCT` dan `VOID_RETURN`). Data historis bersifat sintetis dan harus dilabeli demikian.

### Addendum v2.1 (ADR-015): rumus konsumsi
`net_consumption = -(SUM(delta WHERE type IN ('SALE_DEDUCT','VOID_RETURN')))`. Contoh: −10 dan +4 → 6.

---

## ADR-016 — Kebijakan metrik jujur

### Status
Accepted.

### Decision
Tidak ada angka kinerja, akurasi, atau penghematan di README atau dokumen sebelum diukur oleh test/benchmark NightVenue sendiri. Angka contoh dari DeepSeek (12,847 request; p95 342 ms; akurasi 87,3%; hemat 99,5%) adalah contoh *format bukti*, bukan hasil, dan tidak boleh disalin.

Bukti wajib: A (konkurensi inventory), B (idempotensi webhook), C (evaluasi ML), D (analisis biaya hybrid chat). Detail di `PRD.md` bagian 10.

---

## ADR-017 — Scope Month-1, deferred, urutan potong

### Status
Accepted.

### Decision
- **Tier 1 — Nightlife Transaction Core** dan **Tier 2 — AI/ML Differentiator** adalah target Month-1.
- **Deferred** (tidak boleh menghambat Tier 1/2, tidak boleh masuk diam-diam): reservasi, recipe versioning, last call, void anomaly detection, reaktivasi botol via email, simulasi what-if jam sibuk.
- **Deferred tambahan (tidak tercantum di dokumen PM; default Claude, perlu konfirmasi Owner di PRD OD-7)**: loyalty, transfer stok gudang→bar, password recovery, refund, laporan penjualan, split-bill per item (`payment_allocations`), VOID per item.
- **Urutan potong** bila terlambat: Tier 1 tidak boleh dipotong; Tier 2 dipotong dari belakang (Phase 10 sebelum Phase 9). Bukti A dan B (Phase 11) tidak boleh dilewati walau Tier 2 belum lengkap.
- 30 hari adalah target siklus engineering pertama, bukan alasan memalsukan logika transaksi.

### Addendum v2.1 (ADR-017): dua tingkat kesiapan
`CORE_PORTFOLIO_READY` = Tier 1 + Bukti A/B + deployment + README + understanding gate. `FULL_NIGHTVENUE_READY` = core + Tier 2 + Bukti C/D. Memotong Tier 2 tidak membatalkan status core.

---

## ADR-018 — Kebijakan versi framework

### Status
Accepted.

### Decision
Versi lama dalam draft (Next.js 14, Spring Boot 3.3, Python 3.11) tidak dipakai tanpa verifikasi. Phase 1 memilih rilis stabil yang saat itu masih didukung (utamakan LTS, hindari release candidate dan major yang deprecated), mencatat dan mem-pin versinya di `CONTEXT.md`. Setelah Phase 1, upgrade major memerlukan review eksplisit.

---

## ADR-019 — Target hosting backend

### Status
**Proposed.** Tidak dikunci dari asumsi free-tier lama.

### Decision
Phase 1 menjalankan spike ke 1–2 kandidat dan mencatat RAM, cold start, biaya, dukungan Spring + FastAPI + PostgreSQL + Redis eksternal, secret, health check, dan kebutuhan outbound provider. Referensi outbound Midtrans adalah historis. Xendit Create integration (M3-B) is implemented in code (ADR-022) but live provider traffic — including the Xendit sandbox smoke test — requires separate provider-traffic authorization; the hosting target for that outbound traffic is still undecided. Hasil menggantikan status ADR ini. Frontend: Vercel kecuali ada blocker nyata. Demo publik wajib untuk portfolio; fallback bila hosting gagal: video demo + panduan menjalankan lokal.

---

## ADR-020 — Verifikasi kepemilikan botol

### Status
Accepted.

### Decision
Saat deposit, server membuat token acak 128-bit, menyimpan **hash SHA-256**-nya (`bottle_vaults.qr_token_hash`), dan mengembalikan token mentah **sekali** untuk dicetak sebagai QR pada label. "Redemption" berarti menuang dari vault. Redeem mensyaratkan: (1) token QR valid, (2) `orders.customer_id` = pemilik vault, (3) `ownerConfirmed = true` dari kasir. Setiap redemption mencatat pelaku dan konfirmasi di `bottle_vault_transactions`.

### Consequences
Ini bukti penguasaan label + pencocokan data, **bukan autentikasi kuat**: siapa pun yang memegang label dan dikonfirmasi kasir dapat redeem. Keterbatasan ditulis di README. Penerbitan ulang token untuk label hilang deferred.

### Addendum v2.1 (ADR-020): deposit exactly-once
`bottle_vaults.source_order_item_id` UNIQUE; deposit memakai `Idempotency-Key`; produk botol wajib `quantity = 1` per order item di Month-1 (satu botol fisik = satu order item). Unit-level deposit ditunda.

### Phase 7 addendum (dated 2026-11-14)
Keputusan implementasi Phase 7 Bottle Keeping (D1-D13):
1. D1: Customer pemilik botol diambil strictly dari order.customer_id pada order berstatus PAID. Walk-in order tanpa customerId (null) ditolak dan tidak dapat melakukan deposit pada versi ini. Request body deposit tidak memuat customerId.
2. D2: Snapshot idempotency BOTTLE_DEPOSIT dan BOTTLE_REDEEM tidak pernah menyimpan raw token. Replay deposit mengembalikan data vault dan penanda bahwa token sudah pernah diterbitkan. Penerbitan ulang token (token re-issue) ditunda.
3. D3: voidOrder mengunci baris order terlebih dahulu. Jika order memiliki order_item dengan item_type = 'BOTTLE_REDEMPTION', void langsung ditolak dengan HTTP 409 Conflict sebelum proses restore atau mutasi stok apa pun, terlepas dari disposition RESTORED atau WASTED. Reservasi idempotency di-rollback mengikuti pola transaksi Phase 5C. Tidak ada kompensasi volume vault pada void.
4. D4: Redeem hanya diperbolehkan pada order dengan status OPEN atau PARTIALLY_PAID.
5. D5: Order item redemption disisipkan lewat jalur khusus (bypassing addItems dan pemotongan stok/recipe).
6. D6: Background scheduler bottle expiry dikontrol oleh property tersendiri (nightvenue.bottle.expiry.enabled) dengan default disabled, terpisah total dari scheduler payment reconciliation. Validasi expiry pada jalur request tetap aktif.
7. D7: Durasi retensi penyimpanan botol adalah 30 hari kalender berdasarkan keputusan Owner (D7). Nilai ini dibaca dari property konfigurasi (nightvenue.bottle.retention-days), bukan kolom baru pada tabel venues. expiry_date = business date saat deposit + 30 hari. Botol tetap dapat di-redeem sepanjang hari expiry_date; botol dianggap kedaluwarsa hanya jika businessDate > expiry_date. Jika property tidak disetel, aplikasi gagal start saat bootstrap.
8. D8: Isolasi venue: vault.venue_id harus sama dengan order.venue_id pada saat redeem. Staf harus memiliki akses venue yang sesuai via VenueAccessService.
9. D9: Redeem mensyaratkan order.total_due > 0 (ditolak 422 BusinessRuleViolation bila total_due <= 0). Tidak ada endpoint close order.
10. D10: Harga item redemption selalu unit_price = 0 dan line_total = 0. Tidak ada biaya servis atau harga botol pada redemption.
11. D11: Deposit hanya valid untuk order_item dengan item_type = 'PRODUCT' dan status bukan 'VOIDED'.
12. D12: Tidak ada penambahan endpoint verifikasi usia customer di Phase 7. Pengujian mengandalkan fixture/seeder.
13. D13 (Option B): Pada tabel bottle_vault_transactions, kolom performed_by nullable hanya untuk type = 'EXPIRE' yang dipaksakan oleh CHECK constraint ck_bv_tx_actor. Transaksi manusia (DEPOSIT, REDEEM, RELEASE, ADJUST) wajib memiliki performed_by NOT NULL. Audit log untuk EXPIRE menggunakan actor_user_id = null.
14. Mekanisme konkurensi: Operasi deposit dan redeem mengunci baris order terkait (SELECT ... FOR UPDATE) terlebih dahulu. Settlement payment meng-UPDATE baris orders yang sama, sehingga secara mekanis terserialisasi di belakang lock tersebut. Keterbatasan yang diketahui: tidak ada pengujian balapan payment-vs-redeem yang ditambahkan, konsisten dengan dokumentasi keterbatasan pada Phase 6.

---

## ADR-021 — Phase 5C VOID dan SERVE

### Status
Accepted.

### Decision
- Phase 5C voids the entire OPEN order; it serves one ORDERED item. SERVE allows parent status OPEN, PARTIALLY_PAID, or PAID; VOIDED and REFUNDED are rejected.
- VOID defaults omitted disposition to RESTORED in application logic. The database has no default. SERVED items are always logged as WASTED. `approved_by` is set to the executing Manager/Admin only when subtotal is strictly above the venue threshold.
- VOID precedence is request/header validation; order read and venue authorization; CASHIER explicit WASTED rejection; idempotency reserve/replay; order lock; OPEN status check; cashier threshold/SERVED approval check; execute.
- Restore uses original SALE_DEDUCT ledger rows, one VOID_RETURN per row, with matching void_log reference. Missing deductions fail and roll back the transaction. Global ordering is `inventory_items.id ASC`, then `order_item_id ASC`, then ledger ID; inventory locks are acquired once per inventory ID in ascending order.
- Partial loss of SALE_DEDUCT rows is not detectable from the current schema; only zero SALE_DEDUCT rows for an ORDERED+RESTORED item is enforced.
- Table release skips null table IDs. A non-null table must transition OCCUPIED to AVAILABLE exactly once; zero rows is an invariant failure and rolls back VOID.
- `ManagerApprovalRequired` maps to HTTP 403 with `MANAGER_APPROVAL_REQUIRED`. Idempotency reservation, response, and all business effects share one transaction.
- Payment guard for PENDING/PAID transactions: deferred to Phase 6. Not implemented in Phase 5C.

**Phase 6 implementation note (dated 2026-11-13).** The BR-20 payment guard is now implemented: `OrderLifecycleService.voidOrder()` (`OrderLifecycleService.java:89`) rejects VOID with `Conflict("Order has active payments")` while holding the order row lock and before the OPEN-status gate, via `PaymentRepository.existsActiveByOrder()` (`PaymentRepository.java:42`, `status IN ('PENDING','PAID')`). This preserves the Phase 5C historical deferral above as a record of what was true then. Evidence: `PaymentIntegrationTests.void_withPaidPayment_409` and `void_withPendingPayment_409` (`PaymentIntegrationTests.java:696,708`) confirm VOID is rejected with 409 when a PENDING or PAID payment exists. Related Phase 6 evidence: order settlement releases the table only when `fullyPaid` (`PaymentService`), so an unresolved PENDING Xendit row keeps the table OCCUPIED. VOID of an order with settled payment remains refund-territory (refund DEFERRED, no milestone assigned).

### Consequences
The payment-vs-VOID race and payment state guard are Phase 6 responsibilities. PARTIALLY_PAID orders have no cancellation path until refund support exists.

---

## ADR-022 — Xendit Payment Requests v3 (M3-A/V9 approval and M4 contract)

### Status
**Approved with binding notes (PM FINAL SYNC).** M3-A, V9, and their schema tests are approved in the specified commit order. This does not authorize starting M3-B implementation or M4 provider traffic.

### Context
The Phase 6 documentation currently contains Midtrans-specific behavior that must not be presented as the planned Xendit contract. V1–V8 are immutable, and the V8 schema contains legacy `QRIS_MIDTRANS` data and constraints.

### Proposed decision
- Use Xendit Payment Requests v3 for the approved M3-A/V9 scope. M4 implementation remains future work under the contract below.
- Preserve the domain decisions from ADR-005/006: Payment 1:N, split-payment-by-amount, amount reservation, order locking, concurrency invariants, deduplication principles, and audit behavior. ADR-005 and ADR-006 are only partially superseded for provider-specific clauses.
- Keep `provider_order_id` for legacy Midtrans values; V9 adds `provider_reference_id` for NightVenue's Xendit `reference_id` and nullable `provider_request_id` for Xendit's `payment_request_id`. `provider_transaction_id` remains nullable; its exact Xendit `payment_id` mapping is OPEN_QUESTION for M4.
- Do not assume Get Payment Request can query by `reference_id`; its documented path requires `payment_request_id`.
- An ambiguous Create outcome never triggers automatic Create retry. Initially keep payment status `PENDING`, the amount reservation active, and BR-20 VOID protection in force. M4 may move `AMBIGUOUS` to `PAID` only after authenticated and correlated provider evidence; do not force `charge_state=ACCEPTED` to permit that status.
- The M4 contract must permit nullable or populated `provider_request_id` for `AMBIGUOUS`, so an authenticated Xendit webhook can recover `payment_request_id`. Correlation uses `reference_id`, `business_id`, `currency`, `amount`, `payment_id`, and `payment_request_id`.
- M4 must validate the webhook callback token and protect against duplicate events. Preserve the unique `(provider, event_key)` guard; exact Xendit event-key construction remains OPEN.

Note (2026-11-13): code-level callback-token verification (x-callback-token), Status API verification and event-key construction are implemented (ADR-022 addendum). The OPEN status above now refers to unvalidated provider-side event semantics and real provider behavior, not to missing code.
- V9 adds `AMBIGUOUS` while keeping V1–V8 unchanged. Its status matrix permits `AMBIGUOUS` with `PAID` after the application has verified settlement evidence.
- M3-B implementation is not part of this closure. Keep unverified QRIS request/action shape, expiry, Create idempotency, and other provider-specific semantics open.
- Frontend receives safe QR data from NightVenue only, polls the NightVenue payment GET endpoint, and never calls Xendit directly. QR rendering details remain open until the QRIS Indonesia response is verified.

### Consequences
The approved commit order is M3-A only, then V9 plus `PaymentSchemaMigrationTests`, then documentation and `.env.example`. Full regression must pass before commits; preserve unrelated worktree changes, do not stage unrelated files, and do not push to main.

### PM Decision Addendum — M4-A (approved)

- The V8 `payment_events.payment_id NOT NULL` contract remains unchanged. After callback authentication and successful Status API verification, a genuinely unmatched callback is acknowledged with HTTP 200, creates no event/payment/order row, and emits a sanitized warning. No V10 migration is authorized for unmatched events.
- A locally terminal `FAILED`, `EXPIRED`, or `CANCELLED` payment never transitions to `PAID` in M4-A, even when Xendit reports `SUCCEEDED`. Record a linked `REJECTED` event, an anomaly, and a sanitized manual-review warning. Do not change `PaymentStateMachine`.
- Authenticated, correlated, Status-API-verified `SUCCEEDED` may recover `SENDING`/`NOT_SENT` to `status=PAID`, `charge_state=AMBIGUOUS`, and the verified request ID in one conditional update. The reference, request ID, amount, currency, country, type, channel, and provider status must match; never force `ACCEPTED`.
- Status API 404, timeout, connection errors, 5xx, 401/403, or malformed responses cause HTTP 503 and no event/payment mutation. 404 never means payment failure or expiry.
- M4-A handles documented `payment.capture` and `payment.failure` payloads under top-level `event` and nested `data`. Do not infer `payment_request.expiry` fields; defer it to M4-B reconciliation.

### PM Closure — M4-A/M4-B (approved)

- Reconciliation defaults (D1, approved): `enabled=false`, `fixedDelay=PT5M`, `minAge=PT1H`, `batchSize=50`, `maxPerCycle=10`. Initial operational defaults, not guaranteed SLAs. Scheduling stays disabled by default; do not auto-enable it in production configuration.
- Provider `CANCELED` (D2, approved): no payment status mutation, no event insertion, one sanitized warning per cycle reporting affected payment IDs for manual review. `PaymentStateMachine` is not modified for `PENDING -> CANCELLED`; reservations remain held and BR-20 may block VOID until the row is manually resolved.
- SENDING / missing `provider_request_id` (D3, approved): never polled, never marked FAILED/EXPIRED/PAID from elapsed time; manual review only. Recovery through the webhook remains allowed only with verified provider evidence and reference correlation.
- Terminal resurrection (D4, REJECTED): FAILED/EXPIRED/CANCELLED never become PAID. The M4-A policy stands: unchanged payment plus a linked `REJECTED` event and anomaly.
- Payment request ID mismatch (D5): a Status API response whose `id` differs from the requested ID is MALFORMED and can never settle or mutate a payment (unit test `statusApi_responseIdDifferentFromRequestedId_isMalformed`, integration test `paymentRequestIdMismatchResponseNeverMutatesOrSettles`).
- SENDING + verified `payment.failure` (D6, approved): the settlement CAS writes `charge_state=AMBIGUOUS` together with `status=FAILED` in one conditional update. `AMBIGUOUS` records the unknown local Create acknowledgement while the payment outcome has been independently verified as FAILED. Verified against the committed V9 constraints on Testcontainers PostgreSQL (no SQLSTATE 23514); see `paymentFailureOnSendingRowWritesV9ValidFailedOutcome`.
- Reconciliation events use `event_key = reconcile:<providerStatus>:<payment_request_id>:<payment_id>` so one outcome cannot shadow a later one; the scheduler is conditional on `enabled=true` and multi-instance safety relies on the settlement CAS, not a distributed lock.
- No automatic local QRIS expiry assumption: `payment_request.expiry` stays acknowledged with 200 and no change; expiry is only resolved through the verified Status API.

### Implementation status addendum (dated 2026-11-13)

Written from committed source; supersedes nothing above and does not resolve any OPEN item.

Reading note: the Status and Proposed decision statements above record the original M3-A/V9 approval boundary and are retained for audit. Subsequent PM approvals authorized M3-B implementation and M4-A/M4-B implementation as described below; they did not authorize live provider traffic. The earlier statement that exact Xendit event-key construction remains OPEN refers to provider-side event semantics. Code-level event-key construction is now implemented; provider-side semantics remain unvalidated pending approved sandbox testing.

**Implemented (M3-B + V9, Phase 6 implementation):** the QRIS create orchestrator is `QrisPaymentCreator` (`QrisPaymentCreator.java:36-57`) — provider gate (`XenditProperties.isConfigured`, `XenditProperties.java:59-61`), then TX1 → `XenditClient.createQris` (`xendit/XenditClient.java:62-88`) → TX2. TX1/TX2 live in `QrisCreateTransactions` (`QrisCreateTransactions.java:75-135` begin, `:144-202` finish): TX1 reserves the idempotency key, locks the order row, validates the remaining balance, inserts the `SENDING` payment with `charge_started_at`, and commits; TX2 applies `finalizeCharge` as a version-guarded compare-and-set and completes the idempotency snapshot in the same transaction. The provider HTTP client is a raw `RestClient` (no SDK, no `PaymentGateway` interface, no adapter class); `buildCreatePayload` (`XenditClient.java:129-138`) sends `reference_id`, `type`, `country`, `currency`, `request_amount`, `channel_code` and its exact shape remains UNVERIFIED until the sandbox smoke test.

**Implemented (M4-A — webhook authentication, Status API verification, settlement):** `XenditWebhookController` (`/api/v1/webhooks/xendit`, `XenditWebhookController.java:31-62`) verifies the `x-callback-token` with a constant-time comparison, supports `payment.capture` and `payment.failure`, and requires a non-blank `payment_request_id`; it then performs an independent `GET /v3/payment_requests/{id}` Status API verification (`XenditClient.getPaymentRequest`, `:90-121`) before any settlement. `XenditWebhookService.apply/applyTransaction` (`XenditWebhookService.java:62-127`) validates correlation, applies the conditional settlement (`payments.applyVerifiedStatus`, `:104`), settles the order (`orders.applySettlement`, `:112`), releases the table when the order is fully paid, and records the deduplicated `payment_events` row (`:127`).

**Implemented (M4-B — opt-in reconciliation):** `PaymentReconciliationService.reconcile()` (`PaymentReconciliationService.java:62-88`) selects queryable candidates, re-verifies each one through the Status API outside any transaction or row lock, settles `SUCCEEDED`/`FAILED`/`EXPIRED` through the same settlement path, treats provider `CANCELED` as a per-cycle no-op warning, and warns about unqueryable PENDING rows. The scheduler is gated by `nightvenue.payment.reconciliation.enabled=true` and the default is `enabled=false` (`PaymentReconciliationProperties.java:15`, `PaymentReconciliationScheduler.java:13`).

**Event key:** code-level construction exists in both paths — webhook `event + ":" + requestId + ":" + payment_id|capture_id` (`XenditWebhookService.java:72`) and reconciliation `reconcile:<providerStatus>` prefixed by the same builder (`PaymentReconciliationService.java:128-130`), both persisted under the unique `(provider, event_key)` guard. What remains unvalidated is the **provider-side** event semantics (which provider fields identify one business event) until approved sandbox testing; the code-level construction is implemented, not absent.

**Still OPEN / not validated against the real provider:** the Xendit sandbox smoke test (`XenditSmokeTest` is skipped by design via `@EnabledIfSystemProperty`), provider-side event semantics, provider `CANCELED` local handling, `provider_transaction_id` ↔ Xendit `payment_id` mapping, QRIS request/action payload shape, expiry semantics, and Create idempotency guarantees. Local test evidence at baseline `ec3cd9e`: `PaymentRunbookQueriesIntegrationTests` (8 tests) and `PaymentConcurrencyIntegrationTests` (6 tests) run on Testcontainers PostgreSQL; full suite `Tests run: 570, Failures: 0, Errors: 0, Skipped: 1` (the single skip is `XenditSmokeTest`, by design).

## ADR-023 — Runbook operasional: diagnostik read-only untuk payment QRIS Xendit yang belum tuntas (M5-C, approved)

### Konteks

M4-A/M4-B (settlement + reconciliation) dan M5-A/M5-B meninggalkan beberapa kategori baris
payment yang belum tuntas (SENDING, AMBIGUOUS tanpa request id, key idempotency in-flight).
Keputusan ini mendokumentasikan diagnostik **read-only** untuk operator. Semua query di bawah
telah diverifikasi terhadap V4/V6/V8/V9 dan dieksekusi pada PostgreSQL Testcontainers oleh
`PaymentRunbookQueriesIntegrationTests` (SQL di file ini identik dengan SQL yang dijalankan test).
Tidak ada pernyataan UPDATE/DELETE/INSERT operasional di runbook ini.

### Fakta schema/source yang menjadi dasar (terverifikasi)

- Predikat "active payment" = `status IN ('PENDING','PAID')` — persis
  `PaymentRepository.sumActiveByOrder()` (PaymentRepository.java:60-67) dan
  `existsActiveByOrder()` (PaymentRepository.java:42-49).
- BR-28: outstanding = `orders.total_due - sumActiveByOrder(orderId)` (QrisCreateTransactions.java:110-113).
- BR-20: `voidOrder` menolak VOID bila `existsActiveByOrder(orderId)` true, sambil memegang lock
  order, sebelum gerbang status OPEN (OrderLifecycleService.java:87-92).
- `payments.amount BIGINT`, `orders.total_due BIGINT`, `orders.paid_total BIGINT` (V8:27, V6:16-17).
- `payments.charge_state`, `payments.charge_started_at`, `payments.provider_request_id` (V8:33-34; V9 menambah
  `provider_reference_id`, `provider_request_id VARCHAR(39)`, `qr_payload`).
- `ck_payments_charge_started` (V8:61-63) hanya mewajibkan `charge_started_at` NOT NULL untuk
  `SENDING`; baris `NOT_SENT` boleh memiliki `charge_started_at` NULL — karena itu Q1/Q2
  memakai `(charge_started_at IS NULL OR charge_started_at < now() - interval '1 hour')`.
- `idempotency_keys`: `response_status INT` nullable, `created_at TIMESTAMPTZ NOT NULL` (V4:29-38)
  → diagnostik usia in-flight key didukung schema.
- **Tidak ada** job cleanup idempotency di production source; hanya komentar "eligible for cleanup
  ... deferred" (IdempotencyRepository.java:15-17). Key in-flight bisa bertahan tanpa batas waktu.
- Kandidat reconciliation = Q3, mirror persis `findXenditReconciliationCandidates()`
  (PaymentRepository.java:102-112). Scheduler default `enabled=false` (PaymentReconciliationProperties.java:18-34);
  mengaktifkannya adalah keputusan operasional terpisah. Provider `CANCELED` = no-op dengan
  warning tersanitasi (PaymentReconciliationService.java:114-118).

### Q1 — Stuck SENDING / NOT_SENT

```sql
-- Q1: Xendit QRIS rows stuck in SENDING / NOT_SENT (threshold = now - min_age)
SELECT id, charge_state, charge_started_at, provider_reference_id
FROM payments
WHERE provider = 'XENDIT'
  AND method = 'QRIS'
  AND status = 'PENDING'
  AND charge_state IN ('SENDING', 'NOT_SENT')
  AND (charge_started_at IS NULL OR charge_started_at < now() - interval '1 hour')
ORDER BY charge_started_at ASC NULLS LAST, id ASC;
```

Catatan: operator dapat menyesuaikan interval waktu (default minAge reconciliation adalah 1 jam / PT1H).
Baris ini tidak selectable oleh reconciliation (Status API tidak bisa dipanggil tanpa
`provider_request_id`; `findXenditReconciliationCandidates` mengecualikan SENDING/NOT_SENT).
Recovery via webhook hanya mungkin bila provider benar-benar membuat Payment Request dan
callback membawa `reference_id` yang berkorelasi (`nv_pay_<id>`). Dari state DB saja, baris
tidak dapat diklasifikasikan aman sebagai "belum dibayar": provider mungkin sudah membuat
request (read timeout) atau belum (connect failure) — M5-B membuktikan keduanya menghasilkan
state DB yang sama.

### Q2 — AMBIGUOUS tanpa provider_request_id

```sql
-- Q2: Xendit QRIS AMBIGUOUS rows without provider_request_id (threshold = now - min_age)
SELECT id, charge_state, charge_started_at, provider_reference_id
FROM payments
WHERE provider = 'XENDIT'
  AND method = 'QRIS'
  AND status = 'PENDING'
  AND charge_state = 'AMBIGUOUS'
  AND provider_request_id IS NULL
  AND (charge_started_at IS NULL OR charge_started_at < now() - interval '1 hour')
ORDER BY charge_started_at ASC NULLS LAST, id ASC;
```

Reconciliation tidak dapat memquery baris ini — mengaktifkan reconciliation TIDAK membantu.
Connect failure dan read timeout tidak dapat dibedakan dari state tersimpan (keduanya
menghasilkan AMBIGUOUS tanpa request id). Recovery via webhook bersifat kondisional: butuh
callback asli dari provider yang membawa `reference_id` yang dapat dipakai dan lolos verifikasi
Status API. Bila tidak ada webhook, TIDAK ada prosedur release otomatis yang disetujui.

### Q3 — Kandidat reconciliation (operational equivalent under default config)

```sql
-- Q3: reconciliation candidates (operational equivalent of PaymentRepository.findXenditReconciliationCandidates under the default reconciliation config (minAge PT1H, batchSize 50); production reads these values from configuration)
SELECT id
FROM payments
WHERE provider = 'XENDIT'
  AND method = 'QRIS'
  AND status = 'PENDING'
  AND charge_state IN ('ACCEPTED', 'AMBIGUOUS')
  AND provider_request_id IS NOT NULL
  AND charge_started_at IS NOT NULL
  AND charge_started_at < now() - interval '1 hour'
ORDER BY charge_started_at ASC, id ASC
LIMIT 50;
```

Jangan disederhanakan atau diperluas. Scheduler tidak jalan kecuali `enabled=true`; itu
keputusan aktivasi operasional terpisah, bukan default.

### Q4 — Order dengan reservasi payment aktif (BR-28 / BR-20)

```sql
-- Q4: order totals, active payment reservations (BR-28) and unresolved Xendit rows (BR-20)
SELECT o.id AS order_id,
       o.venue_id,
       o.status AS order_status,
       o.total_due,
       o.paid_total,
       COALESCE(a.active_total, 0) AS active_reservation_total,
       o.total_due - COALESCE(a.active_total, 0) AS outstanding_amount,
       COALESCE(x.unresolved_xendit, '') AS unresolved_xendit_payments
FROM orders o
LEFT JOIN (
    SELECT order_id, SUM(amount) AS active_total
    FROM payments
    WHERE status IN ('PENDING', 'PAID')
    GROUP BY order_id
) a ON a.order_id = o.id
LEFT JOIN (
    SELECT order_id, string_agg(id::text || ':' || charge_state, ', ' ORDER BY id) AS unresolved_xendit
    FROM payments
    WHERE provider = 'XENDIT'
      AND method = 'QRIS'
      AND status = 'PENDING'
    GROUP BY order_id
) x ON x.order_id = o.id
ORDER BY o.id ASC;
```

`active_reservation_total` memakai predikat persis `sumActiveByOrder()` (`PaymentRepository.java:60-67`) — jangan mengartikan
"reservasi aktif" secara berbeda. Baris PENDING Xendit yang belum tuntas (Q1/Q2) ikut
memasukkan `active_reservation_total`: itu yang membuat sisa balance berkurang (BR-28) dan
`existsActiveByOrder` true sehingga BR-20 memblokir VOID. `unresolved_xendit_payments`
berformat `<payment_id>:<charge_state>` (diurutkan berdasarkan payment ID).

**Catatan:** Q4 menghasilkan laporan **GLOBAL** di semua venue (tidak ada filter `venue_id`).
Operator yang ingin melihat satu venue saja dapat menambahkan `WHERE o.venue_id = <id>`
pada query, namun bentuk yang diedit tersebut **tidak** dicakup oleh test integrasi.

### Q5 — Idempotency key in-flight

```sql
-- Q5: in-flight idempotency keys (response_status IS NULL, threshold = now - min_age)
SELECT key, scope, user_id, request_hash, created_at
FROM idempotency_keys
WHERE response_status IS NULL
  AND created_at < now() - interval '1 hour'
ORDER BY created_at ASC;
```

Kolom `created_at` ada (V4), jadi diagnostik usia valid. **Tidak ada** job cleanup yang
berjalan; komentar 24-hour cleanup eligibility (IdempotencyRepository.java:15-17) hanya
dokumentasi deferral. Key in-flight bisa tetap unresolved tanpa batas waktu sampai mekanisme
recovery yang disetujui ada (M5-B: CAS-fence dan kegagalan TX2 internal meninggalkan key
in-flight permanen).

### Q6 — Kandidat queryable untuk verifikasi provider (CANCELED)

```sql
-- Q6: queryable PENDING Xendit candidates for read-only provider Status API verification
-- Note: Provider CANCELED is only visible through the provider Status API, not through this query.
SELECT id, provider_request_id, charge_started_at, charge_state
FROM payments
WHERE provider = 'XENDIT'
  AND method = 'QRIS'
  AND status = 'PENDING'
  AND provider_request_id IS NOT NULL
ORDER BY charge_started_at ASC NULLS LAST, id ASC;
```

PENTING: `CANCELED` adalah hasil dari Status API provider, bukan state yang bisa disimpulkan
dari baris PENDING lokal. Query ini hanya menyediakan daftar kandidat yang bisa diverifikasi
read-only ke provider. Kebijakan reconciliation saat ini memperlakukan provider CANCELED
sebagai no-op dengan warning tersanitasi (satu per siklus, PaymentReconciliationService.java:114-118):
payment lokal tetap PENDING, reservasi tetap terpegang, BR-20 dapat terus memblokir VOID,
dan tidak ada prosedur release lokal yang disetujui. Jangan merekomendasikan mutasi manual
ke CANCELLED.

**Catatan:** Q6 sengaja **lebih luas dari Q3** — tidak ada *age cutoff*, tidak ada filter
`charge_state`, dan tidak ada `LIMIT`. Q6 **bukan** daftar kandidat reconciliation; ia hanya
menampilkan baris PENDING Xendit yang memiliki `provider_request_id` untuk pemeriksaan
read-only ke Status API provider.

### Batas recovery (wajib dibaca operator)

- Baris dengan `provider_request_id`: dapat dipulihkan oleh webhook terautentikasi dengan
  verifikasi Status API independen, atau oleh reconciliation bila diaktifkan dan memenuhi
  kriteria kandidat. Reconciliation tidak aktif secara default — itu keputusan aktivasi terpisah.
- Baris tanpa `provider_request_id`: tidak bisa diambil lewat query GET-by-request-id yang
  diimplementasikan. Recovery webhook bersifat kondisional (provider harus benar-benar membuat
  request dan mengirim callback dengan `reference_id` yang dapat dipakai) dan TIDAK dijamin.
- Kegagalan TX2 setelah provider konfirmasi: TX2 dapat rollback sehingga baris kembali
  SENDING/PENDING tanpa `provider_request_id` dan tanpa `qr_payload`; klien bisa jadi tidak
  pernah menerima QR. Meski recovery via callback secara teoretis mungkin, TIDAK ada jalur
  pembayaran pelanggan yang terjamin ketika QR tidak pernah diterima. Jangan disebut reliably
  recoverable.
- Fencing 409: klien bisa menerima 409 PAYMENT_STATE_CONFLICT padahal webhook sudah men-settle;
  key yang sama bisa terus mengembalikan 409 PAYMENT_IN_PROGRESS sampai ada mekanisme
  cleanup/recovery yang disetujui. Operator wajib memeriksa baris payment aktual sebelum
  menyarankan retry, dan TIDAK boleh menyuruh klien membuat Idempotency-Key baru sebelum
  status payment diperiksa.
- Respons provider 401/403 saat ini diklasifikasikan AMBIGUOUS. Apakah penolakan autentikasi
  membuktikan tidak ada request dibuat masih UNVERIFIED, menunggu investigasi sandbox yang
  disetujui. Jangan reklasifikasi di tugas ini.

### Konsekuensi occupancy meja (table stays OCCUPIED)

Bukti kode produksi (`TableRepository.java:51-64`, `OrderLifecycleService.java:89-91,125-127`,
`PaymentService.java:157-160`) menunjukkan:

- Meja berubah **OCCUPIED** saat order dibuka (`occupyIfAvailable`, status AVAILABLE → OCCUPIED).
- Meja dilepaskan (**OCCUPIED** → AVAILABLE) hanya pada dua jalur:
  1. **VOID** (`voidOrder`): setelah gate **BR-20** (`existsActiveByOrder` true → blokir),
     lalu `releaseIfOccupied` (baris 125-127).
  2. **Settlement penuh** (`createPayment`): saat `fullyPaid` true (hanya status `PAID`
     dihitung, `PENDING` dikecualikan), lalu `releaseIfOccupied` (baris 157-160).

**Akibatnya:** Baris payment PENDING yang belum tuntas (termasuk Xendit PENDING dengan
atau tanpa `provider_request_id`, yaitu Q1/Q2/Q3) dihitung sebagai *active* oleh
`existsActiveByOrder` / `sumActiveByOrder` (predikat `status IN ('PENDING','PAID')`).
Hal ini:
- **Mereservasi balance** (BR-28: `outstanding = total_due - sumActiveByOrder`).
- **Memblokir VOID** (BR-20: `existsActiveByOrder` true → `Conflict("Order has active payments")`).
- **Menahan meja di status OCCUPIED** — meja tidak bisa dilepaskan sampai order mencapai
  PAID penuh (semua PENDING jadi PAID) atau di-VOID (harus lolos BR-20, artinya tak ada
  payment PENDING/PAID).

Tidak ada prosedur otomatis yang disetujui untuk melepaskan meja dari OCCUPIED saat
masih ada payment PENDING yang tidak tuntas.

### Operasi yang dilarang (semua kategori di atas)

- UPDATE langsung ke `payments.status` atau `payments.charge_state`.
- Mengisi `provider_request_id` atau `qr_payload` secara manual.
- Menandai payment PAID, FAILED, EXPIRED, atau CANCELLED secara manual.
- Me-release order/meja dengan melewati BR-20.
- Settlement manual di luar `XenditWebhookService` / `PaymentReconciliationService`.

UPDATE manual ke PAID dapat membuat `orders.paid_total`, status order, rekaman audit
(`PAYMENT_SETTLED`), dan release meja tidak konsisten. Untuk baris yang belum tuntas, aksi
yang disetujui saat ini adalah eskalasi ke owner/PM untuk investigasi; tidak ada prosedur
release otomatis yang disetujui.

---

## Changelog v2.1 (semantic audit PM)

| # | Perubahan | Lokasi |
|---|---|---|
| 1 | Deposit botol exactly-once (UQ, Idempotency-Key, quantity = 1) | DATABASE, APPLICATION_ARCHITECTURE, UML, PRD BR-29, FR-BTL-01/07 |
| 2 | Role tidak hierarkis; hapus pewarisan | UML, PRD |
| 3 | Invarian konkurensi payment dan pola TX1/Midtrans/TX2 | ADR-005, APPLICATION_ARCHITECTURE 7.3, PRD BR-28, FR-PAY-09 |
| 4 | Semantik `payment_events` (ON CONFLICT DO NOTHING, hapus `IGNORED_DUPLICATE`) | ADR-006, DATABASE, PRD FR-PAY-04 |
| 5 | `CORE_PORTFOLIO_READY` vs `FULL_NIGHTVENUE_READY` | PRD bagian 14, ADR-017 |
| 6 | Urutan Stock-at-Order: order item sebelum ledger | ADR-003, APPLICATION_ARCHITECTURE 7.2, UML 4.1 |
| 7 | Semua CASH butuh shift pemrosesnya; reviewer bukan pemilik | PRD BR-22/BR-30, ADR-002 |
| 8 | Rumus konsumsi bersih forecasting | ADR-015, APPLICATION_ARCHITECTURE 7.7 |
| 9 | `DESIGN_SYSTEM.md` = gerbang implementasi frontend, bukan backend | PRD, PHASES, AI_PERAN |
| 10 | Daftar konsep understanding gate eksplisit | AI_PERAN bagian 2 |
| 11 | Semua path publik memakai `/api/v1/*` | APPLICATION_ARCHITECTURE, UML |
| 12 | Referensi PRD ke AI_PERAN diperbaiki (bagian 2) | PRD bagian 14 |
| OD-11 | Keterbatasan minimum spend dan batas Month-1 | PRD |

Catatan: butir 7 (reviewer bukan pemilik shift, BR-30) dan aturan urutan lock global adalah tambahan Claude dari konsekuensi langsung delta; PM perlu mengonfirmasi.

## Changelog v2.2 (PM final sync)

| # | Perubahan | Lokasi |
|---|---|---|
| 1 | PM approves M3-A, V9 and schema tests; M3-B implementation remains out of scope | ADR-022, PRD, APPLICATION_ARCHITECTURE |
| 2 | ADR-005/006 tetap berlaku untuk keputusan domain; hanya klausul provider-specific yang partially superseded | DECISIONS |
| 3 | Ambiguous Create does not retry; M4 may settle `AMBIGUOUS` to `PAID` only after authenticated, correlated evidence | ADR-005, ADR-022, DATABASE, PRD |
| 4 | V9 adds `AMBIGUOUS`, nullable request ID and Xendit reference ID; V1–V8 unchanged | ADR-022, DATABASE, PHASES |
| 5 | M4 correlation fields, callback token validation and duplicate protection are binding; Xendit `payment_id` mapping remains open | PHASES, APPLICATION_ARCHITECTURE, UML, PRD |
| 6 | Snap.js dihapus dari rencana Xendit; QR aman dari backend, polling GET NightVenue, tanpa interval atau bentuk payload asumsi | FRONTEND_SCOPE.md, DESIGN_SYSTEM.md |

Approved commit order: M3-A only; V9 plus `PaymentSchemaMigrationTests`; then documentation and `.env.example`. Full regression must pass before commits. Do not stage unrelated files or push to main.

---

## ADR-024 — Model K untuk Chat Intent Classifier dan Validasi B2

### Status
Accepted untuk konfigurasi Model K, dataset kanonik, protokol validasi B2, pengecualian near-duplicate, dan endpoint classifier internal (Round B2 CLOSED, Round C dan Round D diterima PM; Round D: komit 3e1f2a5 dan f27f056, CI run #5 hijau). Nilai theta kanonik untuk Spring: `0.2663504950761663` (keputusan PM 2026-12-15; lihat status update di akhir ADR ini).

### Context
Phase 10 membutuhkan classifier intent untuk 11 kelas: `OPENING_HOURS`, `VENUE_AREA`, `MENU_INFORMATION`, `BOTTLE_KEEPING`, `MINIMUM_SPEND`, `PROMOTION`, `TABLE_AVAILABILITY`, `RESERVATION`, `GENERAL_VENUE_INFORMATION`, `ADVANCED_CONVERSATION`, `OUT_OF_SCOPE`. Classifier harus dapat dilatih ulang secara deterministik, dikemas ke dalam Docker image, dan diverifikasi dengan evaluator resmi di CI (fase 10.2). Dataset pelatihan kanonik: `train_v2.jsonl` (887 records; SHA-256: `41177db35fac9331e9e0ded94cb298c21f7521d47d6db571db6fdc9b4928f3b6`). Validation set B2 untuk seleksi theta: `val_accept_b2.jsonl` (296 records; SHA-256: `b8bcd2f611f7ca6e84ad8745c288edc8b019137ec12b4c32b387ac3abd1f71ef`). Held-out evaluation set merupakan gerbang independen Fase 10.6 dan belum ada di repositori ini.

### Decision
- **Arsitektur Model K**: TF-IDF + Logistic Regression. Artefak dibangun offline dengan `scripts/build_chat_model.py --out-dir models/chat_modelk_spec` dan dikemas ke Docker image saat build; tidak di-commit ke Git.
- **Model version**: `chat-modelk-lr-d98a37b805f0f770` (deterministik: diverifikasi dengan pelatihan berulang pada `train_v2.jsonl`).
- **Confidence threshold (θ)**: MENUNGGU KEPUTUSAN PM. Nilai evaluasi B2 menurut platform: Python 3.10.6 menghasilkan `0.2663504950761665`; Python 3.12.9 menghasilkan `0.2663504950761663`. Perbedaan ada pada digit ke-16 (floating-point platform). Nilai tidak dibulatkan; keputusan nilai kanonik untuk konfigurasi Spring (10.3) diserahkan ke PM.
- **val_accept_b2.jsonl** adalah validation set (dipakai untuk perbandingan model dan pemilihan theta), sehingga hasilnya optimistis dan bukan estimasi generalisasi.
- **Metrik evaluasi B2 pada theta terpilih** (validation set, bukan generalization estimate):
  - Raw 11-class accuracy: `0.912162`; macro-F1: `0.892131`
  - Local macro-F1 (routed): `0.893748`
  - OOS recall (routed): `0.972222`; OOS precision: `0.954545`
  - False-local rate: `0.039370`; correct local coverage: `0.887574`
  - Counts: train=887, val=296, local=169, advanced=19, oos=108
- **Leakage policy**: `val_accept_b2.jsonl` dikonstruksi dari `val_accept.jsonl` (300 records) dengan mengeluarkan 4 record (`va-0670`, `va-0698`, `va-0890`, `va-0934`) yang normalized text-nya sama persis dengan normalized text di `train_v2.jsonl`. Near-duplicate exception yang didokumentasikan: `tr-0723` / `va-0861` (`OUT_OF_SCOPE`, cosine `0.9059`) — diizinkan oleh PM.
- **CI gates (Fase 10.2 Round D)**: ruff, pytest, exact leakage check, near-duplicate gate, Model K build, B2 evaluator reproducibility check, Docker build, container smoke tests. CI GREEN pada commit `f27f056`, runner ubuntu-24.04, Python 3.12.9 (CI run #5).

### Related ADRs
- ADR-011 relates to hybrid chat routing (11 intent, θ, jalur lokal/BYOK/ADVANCED_AI_REQUIRED).
- ADR-014 implements batas FastAPI dan aturan evaluasi ML (leakage, baseline, label sintetis).
- ADR-017 clarifies Scope Month-1, deferred scope, urutan potong.

### Consequences
- Model K artefak tidak di-commit; harus dibangun ulang di setiap Docker image build.
- Theta canonical menunggu keputusan PM sebelum dapat dikonfigurasi di Spring (Fase 10.3).
- Metrik B2 adalah validation set yang dipakai untuk perbandingan model dan pemilihan theta, sehingga hasilnya optimistis dan bukan estimasi generalisasi; generalization estimate membutuhkan held-out evaluation (Fase 10.6).
- Sub-fase 10.3 (Spring chat API) belum diimplementasikan; ADR-011 routing belum aktif di production.

### Open items
- Nilai theta kanonik untuk Spring (10.3): MENUNGGU KEPUTUSAN PM (nilai platform di atas).
- LABEL_GUIDE reservation clarification (butuh persetujuan PM terpisah).
- Carry-over logger.exception dan test jalur 500 di chat_classify.py.
- Timeout total chat 2000 ms (Fase 10.3).
- Held-out evaluation set: Fase 10.6, belum ada di repo.
- Telemetry (Bukti D): Fase 10.5.
- Independent heldout evaluation: Fase 10.6.
- Spring chat API, BYOK, `chat_route_logs`: Fase 10.3–10.5, belum dimulai.

### Catatan pembaruan (Phase 10.3)

Baris-baris ADR-024 yang menyatakan Spring chat API/routing belum diimplementasikan menggambarkan keadaan saat ADR-024 ditulis. Status implementasi kini dilacak di ADR-025. Catatan ini tidak mengubah keputusan ADR-024.

**Catatan pembaruan (setelah merge PR #19, `0cd5b7c8`):** sub-fase 10.3 (PR #17, `6814c01`), 10.4 (PR #18, `66f3347`), dan 10.5 (PR #19, `0cd5b7c8`) sudah merged ke `main`. Baris ADR-024 yang menyatakan Spring chat API, BYOK, atau `chat_route_logs` belum diimplementasikan atau belum dimulai menggambarkan keadaan saat ADR-024 ditulis dan dipertahankan sebagai riwayat. Keputusan ADR-024, termasuk status theta kanonik MENUNGGU KEPUTUSAN PM, tidak berubah oleh catatan ini.

---

## ADR-025 — Phase 10.3 Spring Chat API: implementasi routing, kontrak error, dan route log fail-closed

### Status

Accepted (implementasi) — sub-fase 10.3 diterima PM dan merged ke `main` lewat PR #17 (merge `6814c01`). Butir PENDING 1–7 di bawah tetap terbuka sampai ada keputusan tertulis PM; status Accepted tidak berlaku untuk butir tersebut. Riwayat: status awal Proposed (diusulkan, menunggu persetujuan PM, docs/README.md aturan 1). Terkait ADR-011, ADR-012, dan ADR-024. ADR ini tidak mengubah atau menggantikan ADR mana pun.

### Context

**Pembaruan status implementasi:** Phase 10.3 sudah merged ke `main` lewat PR #17 (merge `6814c01`); komit meliputi Round B `aeb12f7`, C `24687ab`, D `75cace5`, E `9e36db3`, dan dokumentasi `403d722`. Paragraf di bawah mempertahankan teks asli dan menggambarkan keadaan saat ADR ditulis (komit lokal, belum di-push, belum diterima PM).

Phase 10.3 Round B, C, dan D sudah di-commit lokal (`aeb12f7`, `24687ab`, `75cace5`). Kode Round E (perbaikan fail-closed pada route log dan test kegagalannya) di-commit lokal sebagai komit terpisah. Semuanya belum di-push dan belum diterima PM.

### Terimplementasi (komit `75cace5` kecuali disebut lain), menunggu konfirmasi PM

- Spring adalah satu-satunya otoritas routing; field `requiresLlm` dari classifier diabaikan.
- θ dibaca dari konfigurasi sebagai BigDecimal dan tidak dibulatkan. Nilai default konfigurasi saat ini `0.2663504950761663` (nilai Python 3.12.9/CI) adalah default sementara, bukan keputusan kanonik.
- Nilai route yang dipakai mengikuti CHECK V13: `LOCAL`, `FALLBACK`, `REFUSED`, `ADVANCED_AI_REQUIRED`. LLM tidak dipakai di 10.3.
- `OUT_OF_SCOPE` tidak pernah memanggil LLM (BR-24). `OUT_OF_SCOPE` di bawah θ menjadi `ADVANCED_AI_REQUIRED`. Classifier tidak tersedia tanpa kecocokan fallback menjadi `ADVANCED_AI_REQUIRED` dengan intent, confidence, dan modelVersion null serta `ml_available=false`.
- Kontrak request: body `{"venueId": long, "message": string}`. Respons 422 untuk venueId null atau <= 0 dan message null, kosong, atau lebih dari 500 code point. Respons 400 untuk JSON rusak atau tipe salah. Venue tidak dikenal dan venue nonaktif menghasilkan 404 yang identik.
- Rate limit dijalankan sebelum body diparse, di namespace Redis sendiri. Redis tidak tersedia menghasilkan 503 "Chat service temporarily unavailable".
- Kegagalan insert route log bersifat fail-closed: respons 503 tersanitasi, tanpa `answer`, tanpa baris tersimpan. Dibuktikan oleh `ChatRouteLogFailureIntegrationTests` (kegagalan database nyata lewat constraint sementara) dan pulih ke 200 setelah gangguan dihapus.
- `ChatServiceUnavailable` sengaja dilempar tanpa cause, karena `ApiExceptionHandler` (HIGHEST_PRECEDENCE) menelusuri cause chain dan akan menimpa penanganan 503 khusus chat. Hal ini terbukti pada kasus Redis tidak tersedia.
- Teks pesan, `X-AI-Key`, `ML_INTERNAL_TOKEN`, `Authorization`, dan prompt tidak disimpan atau dicatat, baik di log maupun di `chat_route_logs`. Ada test privasi di `ChatApiIntegrationTests` dan `ChatRouteLogFailureIntegrationTests`.

### PENDING PM (belum diputuskan)

1. Theta kanonik dari dua nilai ADR-024: `0.2663504950761665` (Python 3.10.6) dan `0.2663504950761663` (Python 3.12.9).
2. Toleransi latensi: terukur `classifier_ms=2023` dan `total_elapsed_ms=2078` terhadap budget 2000 ms. Test hanya membatasi classifier_ms di [1500, 2500] dan total < 3500, jadi belum membuktikan <= 2000.
3. Kelayakan LLM untuk unknown-intent (classifier tidak tersedia dan tanpa kecocokan fallback) pada 10.4.
4. Jawaban saat ini hanya berbahasa Indonesia, dan jawaban menu mengabaikan produk tanpa kategori (INNER JOIN).
5. Pendekatan test rate limit: test memutasi `ChatProperties`, `application-test.yml` tidak diubah.
6. Baris `.env.example`: `ML_CLASSIFY_TIMEOUT_MS`, `CHAT_CONFIDENCE_THRESHOLD`, `CHAT_RATE_LIMIT_PER_MIN`.
7. Gap dokumentasi: respons 401 untuk POST /chat (Bearer tidak valid) belum ditulis di openapi.

### Consequences

- Belum ada BYOK atau LLM; jalur tersebut dikerjakan di 10.4.
- Kegagalan chat tidak menyentuh order atau payment (ADR-011).
- Regresi penuh (owner-run, `./mvnw -B clean test`): Tests run: 901, Failures: 0, Errors: 0, Skipped: 1; BUILD SUCCESS; 13:32 menit. Test yang di-skip tidak diidentifikasi di sini.

**Status Update (2026-12-11, historical PENDING list above preserved):**
- Item 7 (`401` pada `POST /chat`): 401 declared in `api/src/main/resources/static/openapi.yaml:129` (since `c45de12`, Phase 10.4), so item 7 was already resolved in doc terms before 10.7 but never marked; runtime behavior is tested by `ChatApiIntegrationTests#securityRules` (invalid Bearer -> `401`).
- A14 **UNPROVEN / DEFERRED**; PENDING 1–6 OPEN.

---

## ADR-026 — Phase 10.5 Telemetri chat: model dan versi tarif, estimasi biaya, dan semantik NULL

### Status
Accepted — isi dan status disetujui PM (keputusan D10). Diimplementasikan dan merged ke `main` lewat PR #19 (merge `0cd5b7c8`). Terkait ADR-011, ADR-016, ADR-024, dan ADR-025. ADR ini tidak mengubah atau menggantikan ADR mana pun.

### Context
Phase 10.4 menambahkan jalur LLM BYOK, tetapi `chat_route_logs` (V13) belum dapat menjawab pertanyaan PM: berapa permintaan selesai lokal, berapa yang butuh LLM, berapa token, berapa latensi jalur LLM, dan berapa biaya yang dapat dihitung. Ada dua kekurangan: model yang benar-benar menjawab tidak tersimpan, dan token yang sudah ditagih provider hilang bila validator output menolak jawaban. Implementasi ada di komit `4663a37` (branch `feature/phase10-5-chat-telemetry`, parent `66f3347`). Spesifikasi query analisis dan protokol benchmark ada di `docs/evidence/`.

### Keputusan
1. Migrasi V14 (`V14__chat_route_logs_telemetry.sql`) menambah `llm_model VARCHAR(80)` dan `pricing_version VARCHAR(40)`, keduanya nullable, dengan CHECK `ck_chat_route_logs_llm_model` (`llm_model IS NULL OR llm_provider IS NOT NULL`) dan `ck_chat_route_logs_pricing_version` (`pricing_version IS NULL OR estimated_cost_usd IS NOT NULL`). Panjang 80 mengikuti pola ID model Groq.
2. `llm_model` diisi dari `LlmOutcome` (model yang benar-benar menjawab), bukan dari urutan konfigurasi fallback. Bila provider gagal, tidak ada model tersimpan.
3. Token, model, dan estimasi biaya dicatat di dalam cabang `llmOutcome.succeeded()` sebelum validator output memeriksa jawaban. Bila validator menolak, route tetap `ADVANCED_AI_REQUIRED` dengan `llm_provider`, `llm_model`, token, dan biaya terisi (provider sudah menagih). Bila provider gagal, model, token, dan biaya NULL. Ini menggantikan keterbatasan 10.4 "token tersimpan NULL".
4. `pricing_version` disimpan bersama estimasi. Tidak ada tarif default di kode maupun `application.yml` (`LlmPricingProperties` tanpa default). Estimasi kosong bila token NULL atau negatif, model tidak dikenal, atau tarif belum di-set. Harga tetap UNSET sampai owner memberi tarif, URL sumber resmi, dan tanggal efektif; kandidat tarif yang dikutip dalam percakapan tidak dipakai.
5. `NUMERIC(12,6)` dipertahankan. Estimasi per baris bersifat informatif dan tidak pernah di-SUM sebagai angka utama. Biaya agregat dihitung sekali per kelompok (provider, model, periode tarif) sebagai total token x tarif per juta, dibulatkan sekali di agregat akhir (6 desimal). Bila ada kelompok tanpa tarif atau ambigu, agregat USD tidak dikembalikan (NULL).
6. Semantik NULL: tanpa panggilan provider berarti nol yang diketahui hanya untuk analisis (tidak disimpan sebagai 0). Provider dipanggil dengan usage atau tarif tidak diketahui berarti NULL, tidak pernah nol rekaan. Populasi: P1 (`llm_provider IS NULL`), P2 (provider terisi, salah satu token NULL), P3 (provider terisi, kedua token terisi); definisi dan query ada di spesifikasi query.
7. `llm_ms` = `total_llm_path_latency_ms`: timer dimulai sebelum `llmContextBuilder.build(...)` dan berhenti setelah `llmFallbackExecutor.generate(...)`, sehingga mencakup context build dan semua percobaan fallback; bukan `LlmResponse.latencyMs`.
8. Baris pra-V14 tetap memiliki `llm_model` NULL dan dilaporkan sebagai kelompok terpisah (unknown/pre-V14), dikeluarkan dari kelompok berharga (keputusan PM D8).

### Batasan yang diterima
- Percobaan fallback yang gagal mungkin ditagih tetapi tidak tercatat. Biaya jalur hibrida karenanya batas bawah, dan penghematan apa pun adalah batas atas.
- Tabel tidak menyimpan jenis error, status HTTP, jumlah percobaan, atau latensi per percobaan. Kegagalan provider hanya terlihat sebagai `ADVANCED_AI_REQUIRED` dengan `llm_provider` terisi dan token NULL.
- Baris pra-V14 memiliki `llm_provider` tanpa `llm_model`.
- Tidak ada tabel tarif di database.
- Tidak ada klaim akurasi atau kualitas produksi (ADR-016). Tidak ada persentase penghematan sebelum benchmark dijalankan dan tarif resmi terverifikasi.

### Alternatif yang ditolak
- Memperlebar `NUMERIC` agar estimasi per baris cukup presisi untuk di-SUM.
- `SUM(estimated_cost_usd)` sebagai angka utama (membawa pembulatan per baris dan menyembunyikan baris tanpa tarif).
- Tarif default di kode atau `application.yml`.
- Menyimpan teks pesan atau detail error di `chat_route_logs`.

### Consequences
- Regresi penuh owner-run (`./mvnw -B clean test`): 1.034 tests, 0 failures, 0 errors, 7 skipped, BUILD SUCCESS (baseline 10.4: 1.008). Identitas test yang di-skip tidak dinyatakan di sini.
- Tujuh test Flyway yang mematok versi "13" diubah menjadi "14" atas persetujuan PM. Asersi test D5 diganti namanya menjadi `validatorRejectionDegradesSafelyAndRecordsBilledTokens`.
- Spesifikasi query dan protokol benchmark ada di `docs/evidence/`. Semantik query diuji pada PostgreSQL 17.4 dengan data sintetis (bukan database aplikasi); laporan pengujian dijalankan agent dan diterima PM. Tarif pada fixture adalah TEST FIXTURE, bukan tarif nyata.

### PENDING PM
1. Benchmark pilot dijalankan di Phase 10.6 (set prompt belum dibeku, overlap dengan data train/validation/heldout belum diperiksa, kuota Groq belum diperiksa).
2. Tarif resmi (nilai, URL sumber, tanggal efektif, versi) belum diberikan; harga UNSET.
3. Ambang sisa waktu minimum untuk percobaan fallback belum diputuskan.
4. Verifikasi live Gemini lewat adapter NightVenue dikerjakan di Phase 10.6.

**Status Update (2026-12-11, historical PENDING list above preserved):**
- Benchmark pilot 11 prompt selesai dieksekusi pada 2026-12-09 (`docs/evidence/phase10_6/benchmark_report.md`; Groq `VALID=true`, Gemini `VALID=true`), dan integrasi live Gemini didukung oleh bukti `BE-06` serta pilot Phase 10.6.
- Pricing tetap `UNSET`; ambang sisa waktu minimum fallback (`PENDING 3`) tetap `OPEN`.

---

## ADR-027 — Phase 10.7 backend-only API demo, contract-documentation limitation, and acceptance deviations

**Status:** `PROPOSED` (PM ratification and Owner deviation sign-off recorded; formal ADR acceptance remains pending)
**Date:** 2026-12-10
**Related:** ADR-024, ADR-025, ADR-026, `docs/PHASES.md`, `docs/PRD.md`, `docs/APPLICATION_ARCHITECTURE.md`

### 1. API-level demo scope
- An API-level demonstration (`POST /api/v1/chat`) is accepted for **backend** Phase 10.7 acceptance only.
- It does **not** prove the existence or functioning of a frontend UI.
- `FR-CHAT-12` ("Try Demo Chat" frontend button) remains **OPEN** until a frontend exists and is tested. Owner acceptance of this deferral is required before Phase 10 overall is `CLOSED`.

### 2. OpenAPI implementation
- The specification at `api/src/main/resources/static/openapi.yaml` is a **hand-written static YAML**; the `springdoc` dependency is absent from `api/pom.xml` and `pom.xml`.
- Frontend type-diff checks against static `openapi.yaml` do not establish backend implementation/spec parity; PRD `A14` global parity remains **UNPROVEN / DEFERRED** (four local contract tests cover chat only).
- PM has chosen documentation correction rather than introducing `springdoc` in Phase 10.7. Permanent PRD and architecture corrections were reviewed by the Owner; formal ADR-027 acceptance remains pending.

### 3. Phase 10.6 harness deviation
- `BenchmarkH2ContextHarness.java` was not archived in tracked repository history.
- While context parity was reported in Phase 10.6 benchmark evidence, its generation is not fully reproducible from a clean checkout.
- Phase 10.6 remains `ACCEPTED_WITH_DEVIATIONS`; no replacement evidence is invented.

### 4. Explicit DoD amendment — local demo stack rebuild
- **Original DoD wording:** required rebuilding the local stack from approved source.
- **Amendment (PM-approved; Owner final acceptance pending):** PM waives rebuilding the existing isolated local demo stack (`nv106`) for this demonstration because no tracked runtime build-input difference was found against `4b4ba77` and running image metadata was inspected.
- **Limitation:** Existing images (`nv106-api`, `nv106-ml-service`) were originally built from a working tree, so exact image provenance is not fully proven; do not describe them as reproducibly built or provenance-verified.
- **Scope:** This waiver applies **only** to the existing local demo stack. The GitHub Docker CI build (`docker.yml`) remains mandatory.

### 5. Theta and previous ADRs
- **ADR-024 theta (`0.2663504950761663`):** Remains `MENUNGGU KEPUTUSAN PM` until an explicit PM decision is recorded, `nv_freeze.py` enforces/validates it, and the freeze manifest confirms it.
- **ADR-025:** `PENDING 1` remains `OPEN` (depends on theta); `PENDING 2–7` remain `OPEN`.
- **ADR-026:** `PENDING 1` (benchmark execution) is addressed by `docs/evidence/phase10_6/`; `PENDING 4` (Gemini live integration) is addressed by BE-06 and Phase 10.6 pilot; `PENDING 2` (pricing) remains `UNSET`; `PENDING 3` remains `OPEN`.

**Status Update (2026-12-10, historical pending list above preserved):**
- Benchmark pilot 11 prompt dieksekusi pada 2026-12-09 (`docs/evidence/phase10_6/benchmark_report.md`; Groq `VALID=true`, Gemini `VALID=true`).
- Frozen prompts (`docs/evidence/phase10_6/benchmark_prompts_FROZEN_v1.json`) dan authoritative overlap engine report (`docs/evidence/phase10_6/overlap_report.json`) tersedia, dengan deviasi eksternal `val_v2.jsonl` tetap dipertahankan.
- Integrasi live Gemini didukung oleh bukti `BE-06` dan pilot Phase 10.6.
- Pricing tetap `UNSET`; fallback threshold (`ADR-026 PENDING 3`) tetap `OPEN`.
- Lihat `ADR-027` (`PROPOSED`) serta bukti `docs/evidence/phase10_6/` dan `docs/evidence/phase10_7/`.

**Status Update (2026-12-11, original):**
- **No-key API demo (`2026-12-10T08:53:58Z`):** Dieksekusi dengan `demo_no_key_capture_v5.sh` (SHA `60cd7fa87dc41668a4075be00b4225b3dc03e65cf58c71102c491f4e4c77d526`) pada venue 2. S1 (`bm-01`) mengembalikan HTTP 200 `LOCAL`/`OPENING_HOURS` (`s1_sanitized.json` terpotong 300 karakter; jawaban asli penuh belum diverifikasi); S2 (`bm-10`) mengembalikan HTTP 200 `ADVANCED_AI_REQUIRED`/`ADVANCED_CONVERSATION`. Baseline 0 -> final 2 baris (`chat_route_logs` ID 24 & 25), `llm_provider` NULL, `context_sha256 IS NOT NULL` false, secret scan count 0. Arsip bukti: `docs/evidence/phase10_7/no_key_demo_20261210/`. `sha256sum -c` reports 7/7 `OK` on the committed no-key (4) and BYOK (3) archive files at commit `9cb4045`; `.gitattributes` marks `docs/evidence/** -text`.
- **Belum selesai saat pembaruan awal:** BYOK demo belum dijalankan; console transcript dan video belum tersedia; `ADR-027` tetap `PROPOSED` menunggu penerimaan.

**Status Update (2026-12-11, BYOK evidence sync):**
- BYOK offline `test_demo_byok_v1.sh`: exit 0, 11 cases (success, success_120b, 9 negative); no curl/psql/docker shim invoked.
- BYOK live archive `docs/evidence/phase10_7/byok_demo_20261211_144401/`: exit 0, HTTP 200, route `LLM`, provider `GROQ`, winner `openai/gpt-oss-20b`, one new route-log row ID 26, token fields present, 64-hex `context_sha256`, and in-memory/file leak scans 0. All three archive checksum entries verify. Groq console call count was `NOT CHECKED`.
- Offline `success` and `success_120b` fixtures were corrected to intent `ADVANCED_CONVERSATION`; offline suite remains 11 cases, exit 0.
- Execution is recorded as **executed before written PM GO; ratified afterward as technical evidence**. The ratification does not retroactively authorize execution. PRD `A14` global implementation/spec parity remains **UNPROVEN / DEFERRED**.
- Video: `2026-12-11 14-43-49.mp4`, SHA-256 `245558326fe1104687bbf4c25014c63aedd6c333647ac11d356839bbf528696a`, stored outside the repository, terminal-only. Owner watched the full video and confirmed no key is visible.
- Owner sign-off (verbatim, 2026-12-12): "Saya (Rangga, Owner) sudah membaca ADR-027 dan menerima deviasi yang tercatat di dalamnya, 2026-12-12."

### Historical deviations submitted for PM acceptance (resolved 2026-12-14)
Status akhir tiap deviasi dicatat pada blok `PM FINAL ACCEPTANCE — PHASE 10.7 DEVIATIONS` di bawah.
- Runtime prod profile/cookie: `UNVERIFIED` (hosting undecided per ADR-019).
- `A14` global: `DEFERRED` (chat-only parity proven; global parity separate scope).
- BYOK executed before written PM GO (ratified as evidence only).
- Transcript console lengkap tidak dibuat (bukti = arsip JSON tersanitasi + video 11 detik).
- `FR-CHAT-12` frontend: `OPEN`.
- Pricing: `UNSET`.
- Groq console count: `NOT CHECKED`.

### PM Ratification — Phase 10.7 BYOK Live Evidence
Date: 2026-12-12

PM accepts the 2026-12-11 Groq BYOK live execution as technical
evidence, with an explicit governance deviation.

- HTTP 200, route LLM, provider GROQ, winner model
  openai/gpt-oss-20b.
- Sanitized response and route-log evidence are archived.
- Execution occurred before written PM GO. Ratification accepts
  the resulting technical evidence; it does not retroactively
  authorize the execution.
- One route-log row does not prove exactly one upstream attempt.
- Groq console call count remains NOT CHECKED.
- Pricing remains UNSET.
- Same-provider live fallback remains NOT TESTED.
- Phase 10.6 BE-06 and benchmark pilot satisfy the agreed
  Gemini evidence scope; no additional Gemini live run is required.
- A14 global parity remains UNPROVEN / DEFERRED.
- Docker Compose is local-development configuration only.
- Production hosting/profile/environment remain UNVERIFIED
  pending ADR-019.
- The local rebuild waiver applies only to the existing isolated
  nv106 demo stack.

### PM FINAL ACCEPTANCE — PHASE 10.7 DEVIATIONS
Date: 2026-12-14
Decision: ACCEPTED WITH DEVIATIONS

1. Runtime `prod` profile/cookie remains `UNVERIFIED` (hosting undecided per ADR-019).
2. `A14` global OpenAPI parity remains `UNPROVEN / DEFERRED` (chat-only parity proven via 4 `ChatOpenApiContractTests`).
3. BYOK live execution (`byok_demo_20261211_144401/`) occurred before written PM GO and is ratified as technical evidence only; does not retroactively authorize execution.
4. Full console transcript was not created (substitute evidence = sanitized JSON archives + 11s BYOK video `2026-12-11 14-43-49.mp4`).
5. `FR-CHAT-12` frontend UI button remains `OPEN`.
6. Pricing remains `UNSET`, Groq console call count remains `NOT CHECKED`, and same-provider live fallback remains `NOT TESTED`.

Acceptance boundary:
- Status of `ADR-027` remains `PROPOSED` (not `ACCEPTED`).
- One route-log row does not prove exactly one upstream provider attempt.
- No production-accuracy, cost, or savings claim is made.

## PM FINAL DISPOSITION — PHASE 10 OVERALL REMAINING ITEMS
Date: 2026-12-15
Decision: ACCEPTED WITH DEVIATIONS

This is the PM disposition for the three remaining Phase 10 overall DoD items. It is separate from, and does not replace or amend, the existing `PM FINAL ACCEPTANCE — PHASE 10.7 DEVIATIONS` block above. Phase 10 and Phase 10.7 are `CLOSED WITH ACCEPTED DEVIATIONS` as of 2026-12-15.

1. **Canonical theta and heldout histories — ACCEPTED WITH DEVIATIONS.** Canonical Spring theta is exactly `0.2663504950761663` (Python 3.12.9/CI), consistent with Spring BigDecimal configuration and candidate metadata. Python 3.10.6 `0.2663504950761665` remains documented as a platform-specific floating-point reproduction difference; neither value is rounded and historical B2 metrics are unchanged. The external heldout v2 freeze manifest present in the workspace records theta `0.2663504950761663`, frozen model `chat-modelk-lr-d98a37b805f0f770`, and artifact hashes. Heldout v1 remains `FAIL`, 89/100. Heldout v2 is a separate evaluation history created after the v1 failure; the previously accepted results are pooled 187/200 and routed OOS 98/100. v2 is accepted as technical evidence with a provenance deviation because its underlying artifact is external to the tracked repository. This does not establish production accuracy or a fully reproducible blind test.
2. **BYOK frontend security — ACCEPTED WITH DEVIATION.** Accepted as a Phase 10 overall scope deviation. Frontend implementation and security wording are not claimed complete, implemented, or tested. `FR-CHAT-11` and `FR-CHAT-12` remain `OPEN`. BYOK keys are transmitted to the NightVenue backend and then forwarded to the selected provider; no claim is made that the key never leaves the browser. Owner explicitly agreed to the Phase 10 and 10.7 closure on 2026-12-15; this does not constitute frontend completion or a frontend security PASS. ADR-027 retains its formal status `PROPOSED`.
3. **Pricing and savings — ACCEPTED WITH DEVIATION.** Accepted as a Phase 10 overall scope deviation. Pricing remains `UNSET`; cost and savings remain `NOT COMPUTABLE`. No cost, savings percentage, or ROI claim is permitted or made.

## PM FINAL DISPOSITION — PHASE 10 OVERALL DEMO EVIDENCE
Date: 2026-12-15
Decision: ACCEPTED WITH DEVIATION
Owner: Explicitly agreed to this Phase 10 overall demo deviation on 2026-12-15.

This disposition applies to the Phase 10 overall demo DoD. It is separate from the existing `PM FINAL ACCEPTANCE — PHASE 10.7 DEVIATIONS` block and does not change Phase 10.7's recorded disposition. `ADR-027` remains `PROPOSED`.

- The existing no-key API archive and route-log evidence are accepted as the available demonstration evidence. The no-key archive checksum entries verify 4/4 files; the BYOK archive entries verify 3/3 files. These checksums establish archive file integrity only.
- The archived no-key S1 response is truncated to 300 characters; the complete original response has not been verified.
- A no-key video is unavailable. A complete console transcript was not created.
- The historical BYOK video reference (`2026-12-11 14-43-49.mp4`, SHA-256 `245558326fe1104687bbf4c25014c63aedd6c333647ac11d356839bbf528696a`) remains in the records. The Stage 3A.4 audit could not locate the actual file in the searched workspace and did not reverify it.
- These limitations are accepted as a Phase 10 overall scope deviation. They are not a technical PASS for the missing video or transcript requirements. No missing artifact is represented as available.

## PM AND OWNER FINAL ACCEPTANCE — PHASE 10 AND PHASE 10.7
Date: 2026-12-15
Decision: Phase 10 and Phase 10.7 are CLOSED WITH ACCEPTED DEVIATIONS.

PM final acceptance was granted and the Owner explicitly agreed to this final Phase 10 and Phase 10.7 acceptance on 2026-12-15. The accepted deviations are recorded above and below, including the external heldout v2 artifact provenance; incomplete demo evidence (no-key S1 response truncated to 300 characters, complete original response unverified, no-key video unavailable, complete console transcript unavailable, and historical BYOK video not located or reverified); and the Phase 10.7 BYOK pre-GO execution ratified as evidence only. These limitations are not technical PASS claims.

FR-CHAT-11 and FR-CHAT-12 remain OPEN and are deferred to future frontend work. Pricing remains UNSET; costs and savings are NOT COMPUTABLE. Production prod profile/cookie behavior remains UNVERIFIED. A14 global OpenAPI parity remains UNPROVEN / DEFERRED; chat-only parity is covered by four local contract tests. ADR-027 remains formally PROPOSED.

### ADR-024 status update — 2026-12-15
Canonical Spring theta is 0.2663504950761663 (Python 3.12.9/CI), consistent with Spring BigDecimal configuration, candidate metadata, and the external heldout v2 freeze manifest. Python 3.10.6 0.2663504950761665 remains a platform-specific floating-point reproduction difference; neither value is rounded. Earlier ADR-024 decision history and values are retained above. This update does not claim the heldout artifacts are repository-contained or fully reproducible.

---

## ADR-028 — Phase 12 Chat UX & Domain Conversation

**Status:** `PROPOSED overall`. Limited PR1 exception, PR2-A scope/policy, PR2-B1 `quickReplies` slice, and PR2-B2 approval (2026-12-24, PM `GO WITH CONDITIONS`) are recorded in dated addenda; this is not blanket acceptance. PR3 remains unauthorized.
**Date:** 2026-12-16
**Related:** ADR-011, ADR-012, ADR-013, ADR-016, ADR-024, ADR-025, ADR-026, ADR-027, `docs/PHASES.md`, `docs/PRD.md`

The original proposal is dated 2026-12-16. Its scope and status statements below describe that proposal at the time; later dated addenda authorize only their explicitly limited scopes. ADR-028 remains PROPOSED overall.

### 1. Context
Phase 10 introduced hybrid chat: Model K classification in FastAPI, Spring Boot as routing authority, local PostgreSQL-backed answers, optional BYOK LLM escalation, and deterministic Spring fallback. The current local path answers nine local intents but does not support entity-specific area/category answers or bounded one-turn conversational continuity. A local FAQ implementation already exists for selected intents; the remaining FAQ gap is its absence from the BYOK LLM context. At the time ADR-028 was drafted (2026-12-16), Phase 11 was IN PROGRESS and remained the default Phase 12 gate; the limited PR1 exception was unchanged. This historical status was not evidence acceptance. Later dated addenda record the current limited exceptions. Phase 10 remains `CLOSED WITH ACCEPTED DEVIATIONS` as of 2026-12-15; its history, accepted deviations, pricing `UNSET`, `FR-CHAT-11/12` OPEN, and ADR-027 status are not changed by this ADR.

### 2. Goals and scope
The goal is to improve the NightVenue customer chatbot, prioritizing the path without an external API key. The original proposed scope consists of exactly three sequential PRs (PR1, PR2, PR3 below). At the time this proposal was written, no section was an accepted decision and the documentation did not authorize implementation. Later dated addenda record narrow exceptions and approvals only for their named scopes.

### 3. Proposed architectural decisions
- Preserve Model K, canonical theta `0.2663504950761663`, the FastAPI classification contract, and Spring Boot as the system of record and routing authority.
- Add deterministic whole-token/whole-phrase matching for active venue area names and active product category names. Area is a distinct, non-blank `venue_tables.area` value belonging to active tables, not an independent database entity.
- `VIP` must never match `VVIP`, and `VVIP` must never match `VIP`. Multi-word names such as `Main Floor` must be supported.
- A unique match returns only the corresponding database-backed answer; an ambiguous match requests clarification; no match preserves safe existing behavior.
- `lastIntent` is proposed as an untrusted client hint. Only valid local `ChatIntent` values may be considered; invalid and non-local values are ignored. There is no persistent conversation memory.
- Preserve the existing local FAQ implementation. Add retrieval of all active FAQs for the target venue to `LlmContextBuilder` for BYOK context only, in deterministic order; no semantic relevance algorithm is proposed.
- Reorder BYOK context to venue profile, address and opening hours, active promotions, active FAQs, active tables, active products. The current code places tables and products before promotions; the reorder is intentional.
- Replace `break` with skip-and-continue truncation while preserving the configured 4,000-code-point budget.
These proposed architectural decisions remain proposals except where a later dated addendum explicitly accepts a limited scope. No proposal outside those addenda is approved.

### 4. Original proposed PR1–PR3 scope (2026-12-16; later addenda are separately scoped)
| PR | Proposed branch | Proposed scope |
|----|-----------------|----------------|
| PR1 | `feature/phase12-chat-area-category` | Pass the customer message into local answer handling; active area/category matching with token/phrase boundaries; VIP/VVIP distinction; multi-word names; unique match only; clarification on ambiguity; safe no-match behavior; VVIP inserted explicitly in tests; D1 recorded as unresolved. |
| PR2 | `feature/phase12-chat-context-ux` | Deterministic clarification; proposed optional `quickReplies` and `lastIntent`; safe validation of client-supplied intent; bounded one-turn context; static OpenAPI update only after the API design is approved; D2–D5 unresolved; BR-24 not weakened. |
| PR3 | `feature/phase12-chat-llm-context` | Preserve local FAQ behavior; retrieve all active FAQs for the target venue in deterministic order for BYOK context; explicit context reorder; preserve 4,000-code-point budget; skip-and-continue truncation; update context tests. This PR improves BYOK context only, not the no-key path. |

### 5. API compatibility considerations
Current contract: `POST /api/v1/chat` uses `ChatRequest` (`venueId`, `message`, both required) and `ChatResponse` (`answer`, `route`, `intent`, `confidence`, `modelVersion`, `quickReplies`), documented in the hand-written static `api/src/main/resources/static/openapi.yaml`. `quickReplies` is a required non-null array, empty when no suggestions apply, with at most three `{label, message}` items; labels are capped at 80 Unicode code points and messages at 500. Frontend consumption/compatibility remains unverified. The existing `ChatOpenApiContractTests` treats every Java record component of `ChatRequest` as required, so an explicit design/test decision is required before an optional `lastIntent` can be implemented; this issue is not fixed by this ADR.

PR2-B2 API candidates, not approved: `lastIntent` is optional and validated; `effectiveIntent` is a candidate only until D5 is approved. `intent` continues to mean the original Model K classifier prediction. The meaning of `chat_route_logs.intent` is unchanged and no database migration is proposed. Serialization semantics for `effectiveIntent` remain an open decision under D5.

### 6. BR-24/OOS safety
BR-24 is not amended by this ADR. `OUT_OF_SCOPE` never calls an LLM, and no LLM call is allowed for any context-resolution exception. D3 remains unresolved: Option A permits only qualifying low-confidence `OUT_OF_SCOPE` continuations to resolve locally with all safety conditions and an explicit narrow BR-24 amendment; Option B never overrides any `OUT_OF_SCOPE` prediction. Any future narrow BR-24 amendment requires explicit approval, and its tests must be written and executed before merge, not before implementation.

### 7. Privacy and telemetry
Do not persist user messages, API keys, or raw conversation context. No database migration is proposed. Persistence of effective intent is not proposed without a separate approval. If effective intent is not persisted separately, that limitation must be documented rather than implied to be covered by `chat_route_logs.intent`.

### 8. Baseline evaluation
A separate 30–50 customer-question set must be created and frozen before PR1. It is separate from Model K heldout data and must not be used to tune Model K, classifier training, or theta. Minimum fields: input message, venue fixture, expected intent, expected area/category where applicable, expected factual result, and expected clarification behavior. Failure categories: wrong intent; wrong area/category; missing FAQ information; missing clarification; unsupported or invented factual answer. Creator, labeler, freezer, evaluator, and acceptance owner are `PENDING PM` (D8). No accuracy percentage, savings figure, or evaluation result is asserted before an actual evaluation.

### 9. Explicit exclusions
- Model K retraining or threshold changes.
- Changes to FastAPI, `ml-service`, or the classifier contract.
- NER, Transformer, PAX, DAY_TIME, or additional ML models.
- Employee/internal inventory chat.
- Semantic cache.
- Ollama or local LLM hosting.
- Database schema changes and Flyway migrations.
- Order, payment, and authentication changes.
- Persistent multi-turn conversation memory.

### 10. D1–D8 decision register
| ID | Decision | Status |
|----|----------|--------|
| D1 | Inactive-category retrieval fix: include in PR1 or separate approved bug-fix PR | DEFERRED — OUTSIDE PR #24 |
| D2 | Optional `lastIntent` contract and contract-test redesign | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D3 | OOS policy: Option A (narrow BR-24 amendment) or Option B (never override) | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D4 | Explicit one-turn continuation evidence | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D5 | `effectiveIntent` candidate, `intent` semantics, route-log semantics, serialization | OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS (previous D4-c deferral and 2026-12-23 PM recommendation remain in historical record) |
| D6 | Phase numbering and deferred-feature heading | PENDING PM |
| D7 | Deviasi PR1 | DITERIMA TERBATAS (implementation model NOT VERIFIED; independensi reviewer NOT ESTABLISHED). Penugasan author/reviewer untuk PR berikutnya tetap PENDING PM. |
| D8 | Baseline question-set ownership and evaluation | EXECUTED; PM ACCEPTED WITH LIMITATIONS; frozen/gold-intent backend comparison, not Model K accuracy; D8-24 unresolved; corrected-report re-review pending |

Recommendations, if recorded elsewhere, are proposals and must not be presented as approved decisions.

### 11. Consequences and limitations
PR1 and PR2 are intended to improve the no-key customer experience; PR3 affects only optional BYOK context. No production accuracy, cost-saving, or hallucination-free guarantee is implied. Baseline and post-change evaluation must use the same frozen question set. Backward compatibility for existing clients is required; missing optional fields must behave as before. Implementation remains inside the current Spring Boot/PostgreSQL architecture.

### 12. Approval gates
1. Phase 11 completion and acceptance by default.
2. ADR-028 acceptance.
3. D1–D8 decisions resolved and recorded.
4. A frozen customer-question baseline.
5. Explicit PM/Owner GO for each PR.
6. Independent reviewer assignment; author ≠ reviewer.
Documentation proposal approval does not equal implementation approval.

---

### ADR-028 Addendum — Limited PR1 Exception (2026-12-17)

**Overall ADR-028 status:** `PROPOSED`. The 2026-12-17 addendum records `ACCEPTED WITH LIMITED PR1 EXCEPTION` for PR1 only. It does not approve the remaining Phase 12 proposal.

This addendum records a narrow, documented exception to the approval gates in §12.
It does **not** constitute blanket acceptance of ADR-028 or authorization of Phase 12.

#### 1. Limited Phase 11 Exception
- Phase 11 belum CLOSED (IN PROGRESS), tetap gerbang default Phase 12; pengecualian PR1 tidak berubah. All five DoD items remain open; this status update does not accept evidence.
- A one-time exception was authorized by Owner (Rangga) on 2026-12-17 for PR1 only.
- The exception applies **only** to the PR1 described below.
- It does not waive Phase 11 for PR2, PR3, or any other Phase 12 work.
- No Phase 11 completion or acceptance is claimed or implied.

#### 2. Actual PR1 Scope (source of truth: implementation)
- PR: `#24`
- Title: `feat(chat): area-specific minimum spend with controlled wording`
- Branch: `feature/phase12-chat-area-matching`
- Final commit: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`
- Base: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`

Implemented:
- Deterministic whole-token/whole-phrase matching for active venue table areas (`venue_tables.area`).
- Area-specific minimum-spend answers: identical, varying, zero, mixed zero+positive.
- Multiple distinct area mentions → deterministic clarification ("Saya menemukan beberapa area yang cocok: {areas}. Area mana yang Anda maksud?").
- Three deterministic Indonesian wording variants per factual type (seeded by `venueId|normalizedMessage|normalizedArea|facts`).
- Original customer message passed to both LOCAL and FALLBACK answer paths.
- Existing venue-wide behavior preserved when no unique area matched or message blank.
- Reuses existing `findActivePublicTables(venueId)` result — no new query, no migration.
- No Model K, FastAPI, ml-service, OpenAPI, ChatResponse, or external LLM changes.

NOT implemented (deferred):
- Category matching — `ChatRepository.findActiveProductsWithCategory` still does not filter `c.is_active`. D1 is **DEFERRED — OUTSIDE PR #24**.
- `quickReplies`, `lastIntent`, bounded one-turn context, `effectiveIntent` (PR2 scope).
- BYOK context reorder, FAQ retrieval for LLM (PR3 scope).
- All explicit exclusions in §9.

#### 3. D1 Disposition
**DEFERRED — OUTSIDE PR #24**
- PR #24 does not fix inactive-category retrieval.
- Category matching is not part of PR #24.
- D1 must be separately resolved and approved before any future implementation that relies on active-category filtering.
- Do not mark D1 as fixed or completed.

#### 4. PR2 and PR3
- Remain **unauthorized**.
- D2–D5 remain `PENDING PM` for future PR2 design and approval.
- PR3 is not authorized and must not be inferred as approved by this limited exception.
- No implementation or authorization of: `lastIntent`, `quickReplies`, persistent conversation history, bounded multi-turn memory, BYOK context reordering, FAQ context retrieval changes.

#### 5. D6 and D7 — Actual PR1 Roles
- **D6 — Phase numbering / deferred heading**: No decision has been made to renumber phases or rename the deferred-feature heading. Status: `PENDING PM`. The current numbering and heading were preserved without a decision.
- **D7 — Implementation author / reviewer**:
- Execution tool: OpenCode.
- Reported reviewer: Claude (with disclosed limitations: contributed to earlier planning/prompt preparation; did not execute tests; not every test file reviewed line by line).
- **Implementation model: NOT VERIFIED**. The exact model/provider used for the implementation session that produced commit `4a0d76e` cannot be verified from available metadata.
- Author/reviewer independence is not established. Do not claim independent review.
- The D7 deviation acceptance applies only to PR1. The PR1 implementation model remains NOT VERIFIED and reviewer independence remains NOT ESTABLISHED; this acceptance does not approve D7 for subsequent PRs.
- Future PR author/reviewer assignments remain subject to explicit approval. Author ≠ reviewer strictly enforced.

#### 6. D8 — Replacement Evaluation Plan (approved 2026-12-17; historical plan)
The original requirement to freeze a 30–50 customer-question baseline before PR1 was not met. This is recorded as an accepted timing deviation. PM approved the replacement plan below; at the time, execution was required before PR2 authorization.

1. Freeze a separate 30–50 customer-question evaluation set before PR2.
2. Keep it separate from Model K heldout, training, validation, and tuning data.
3. Minimum fields: input message, venue fixture, expected intent, expected area, expected factual result, expected clarification behavior.
4. Expected result and expected clarification behavior must be set or approved by Owner and PM before the dataset is frozen.
5. The question author and labeling process must not be controlled solely by the PR1 implementation author.
6. Execute the same frozen set against:
   - Base `main`: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a`
   - PR1 implementation: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`
7. The dataset must include the known edge cases:
   - `VIPnya` when stored area is `VIP`.
   - Unknown area `VVIP`.
   - Common-word area names such as `Bar`.
   - No area mention.
   - Exact single-area match.
   - Multiple distinct area mentions.
   - Overlapping area names.
   - Zero, positive, and mixed minimum-spend values.
8. Report failures by category:
   - Wrong intent
   - Wrong area
   - Incorrect factual result
   - Missing clarification
   - Unsupported or invented factual answer
9. Do not tune Model K, classifier training, or theta using this set.
10. Describe the result as a **retrospective comparative evaluation**, not a pre-PR1 baseline.
11. No accuracy percentage, savings figure, or evaluation result is asserted before the evaluation has actually run.
12. The replacement evaluation is a prerequisite for PR2 authorization.

##### D8 Track B execution and disposition (2026-12-21)

The 30-case retrospective paired evaluation was executed against baseline `bb311de493f89880b4f5f8e7497ba21b4c14ed5a` and PR1 `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd`. It used a test-only frozen gold-intent stub, not Model K, and therefore does not evaluate classifier accuracy. The PM accepted Track B with limitations; this is not a prospective baseline frozen before PR1.

Corrected adjudication: baseline 16 FAIL / 13 PASS / 1 UNRESOLVED; PR1 6 FAIL / 23 PASS / 1 UNRESOLVED; delta 10 IMPROVED / 19 SAME / 1 UNRESOLVED / 0 WORSE. D8-24 remains unresolved. The corrected report/adjudication records that its independent re-review is still pending; acceptance with limitations does not erase this status or the observed gaps. See `docs/evidence/phase12/d8/results/D8_TRACK_B_COMPARISON.md` and `D8_TRACK_B_CORRECTION_ADJUDICATION.md`.

#### 7. Review and CI Evidence (verified)
Commit `4a0d76e` GitHub Actions:
- CI — Spring Boot API: `build-test` — success.
- CI — ML Service: `lint-test` — success.
- Docker Build & Push (GHCR): `docker` — success.
- Secret Scanning (Gitleaks): `secret-scan` — success.

Do not claim the local 1,079-test backend suite was run after the final wording/test fix (it was reported before that fix). Do not claim Owner approval for merging PR #24.

#### PR #24 Temporal Status
At the time of this addendum (2026-12-17), PR #24 was `OPEN`. It was not merged or completed. The PR status and final merge evidence must be updated in a later documentation change after actual merge.

Update 2026-12-18: PR #25 merged 2026-12-18 03:15 WIB (`eea77d06d7568319e5888a4c8d2edbc56d6ef6de`); PR #24 merged 2026-12-18 03:45 WIB (`942a1ac2eeff1e5fa228dc0704f8b9e037a33ea9`).

#### 8. Known PR1 Limitations (documented, not fixed)
- `VIPnya` does not match stored area `VIP` (no stemming/substring matching).
- Common-word area names may match messages where the word is not intended as an area.
- Unknown area name falls back to venue-wide minimum-spend answer.
- Existing venue-wide zero-minimum-spend output may still display `Rp 0`.

These are documented limitations; no implementation changes are made in this documentation task. Do not claim they are harmless or fully evaluated.

---

## ADR-029 — Phase 11 DoD 4 deferral exception for Phase 12 work

**Status:** `ACCEPTED (Owner decision); PM acknowledgement for PR2-A and scoped extensions for PR2-B1 (2026-12-22), PR2-B2 (2026-12-24), and PR #37 (2026-12-30) only`. ADR-028 remains `PROPOSED` overall; this ADR does not close Phase 11.
**Date:** 2026-12-19; amended 2026-12-22, 2026-12-24, 2026-12-30
**Related:** ADR-019, ADR-028, `docs/PHASES.md`

### Context
Phase 11 DoD 4 ("Deploy publik + health check pasca-deploy") remains open because hosting is undecided (ADR-019). Phase 11 remains the default gate for Phase 12 work except for the separately dated, limited exceptions recorded for PR1, PR2-A, PR2-B1, and PR2-B2 (2026-12-24).

### Decision
#### Original decision (2026-12-19; historical record)

- Owner (Rangga) granted a scoped deferral exception to the Phase 11 DoD 4 gate for **PR2-A**. At the time, the Owner also named PR2-B and PR3 as intended scopes pending PM written confirmation.
- **Exception scope at that date:** `PR2-A`; the intended PR2-B/PR3 scopes were not authorized without PM confirmation.
- **Condition on DoD 4:** DoD 4 (public deploy + post-deploy health check) must be completed before Phase 12 is closed and before the README is presented as portfolio-complete.
- **PM acknowledgement on 2026-12-19:** PM (GPT) accepted the narrow exception for **PR2-A only**. Phase 11 stayed `IN PROGRESS`; DoD 4 remained open; this acknowledgement did not extend to other scope.

#### Terms after the 2026-12-22 amendment (historical; superseded by 2026-12-24 amendment)

- Phase 11 remains `IN PROGRESS`. DoD 4 is **not** checked.
- PM acknowledgement covers the original PR2-A exception and the narrowly scoped PR2-B1 extension below only. PR2-B2 implementation and PR3 remain unauthorized.
- DoD 4 must be completed before Phase 12 closes and before the README is presented as portfolio-complete.
- These exceptions do not constitute blanket acceptance of ADR-028. No approval is given here for Model K, theta, BR-24, `ml-service`, or unrelated API/database scope.

### Amendment — PR2-B1 only (2026-12-22)

Owner and PM approved an extension of the Phase 11 DoD 4 deferral for **PR2-B1 only**, limited to minimum-spend area-clarification `quickReplies`. Phase 11 remains `IN PROGRESS`; DoD 4 remains open and unchecked. This extension does not authorize PR2-B2 implementation or PR3 and is not blanket acceptance of ADR-028. It does not approve changes to Model K, theta, BR-24, `ml-service`, migrations, or other unrelated scope.

### Amendment — PR2-B2 only (2026-12-24)

Owner approved D2–D5 and PM issued `GO WITH CONDITIONS` for **PR2-B2 only** (bounded one-turn continuation with optional `lastIntent=MINIMUM_SPEND`, `LOCAL` + raw `VENUE_AREA` + single active area + narrow filler whitelist; `effectiveIntent` internal; `intent` stays raw). A scoped Phase 11 DoD 4 deferral exception is granted for PR2-B2 implementation and merge only. Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN` and unchecked. PR3 remains `NOT AUTHORIZED`. This extension is not blanket acceptance of ADR-028 and does not approve changes to Model K, theta, BR-24, `ml-service`, or database migrations.

#### PR2-B1 delivery and evidence status (2026-12-22)

- **REPOSITORY-VERIFIED:** branch `feature/phase12-pr2b-chat-ux`, base `9a3fe013ee5e3b1896238073593b04852de777c9`, three commits above base; feature commit `ae3e120f2e19442d26ef35d2360f659d3e363c8e` is pushed to the matching remote branch. PR2-B1 was later merged into `main` (PR #30, merge `cfde96cc52d5f14af55fcf29c81edfb8316a34b3`).
- **OWNER-CONFIRMED; existing Surefire reports inspected:** focused Maven command `./mvnw -Dtest=ChatAnswerServiceTests,ChatServiceTests,ChatOpenApiContractTests,ChatLlmServiceTests,ChatTelemetryServiceTests test` — 181 tests, 0 failures, 0 errors, 0 skipped; `BUILD SUCCESS`.
- **OWNER-CONFIRMED; existing Surefire reports inspected:** full `./mvnw test` run on 2026-12-22 — 1,188 tests, 0 failures, 0 errors, 7 skipped; `BUILD SUCCESS`. Six `LlmProviderSmokeTest` methods (`geminiThreeFiveSmoke`, `groqPrimarySmoke`, `geminiHydrogenSmoke`, `geminiThreeEightSmoke`, `groqOneTwentySmoke`, `qwenSmoke`) were skipped because system property `llm.smoke` was absent. `XenditSmokeTest.singleCreateAgainstProviderSandbox` was skipped because `xendit.smoke` was absent.
- Owner reported a Surefire fork-JVM shutdown warning after successful completion; its cause is **UNVERIFIED**. The warning is not recorded as a test failure.
- **OWNER-CONFIRMED review report:** Claude reported `PASS WITH NON-BLOCKING FINDINGS`; review independence is limited because Claude participated in planning. The reported non-blocking finding includes missing explicit punctuation/Unicode edge-case tests. Do not describe this as a fully independent review.
- **PENDING:** real `/api/v1/chat` endpoint verification using the actual Model K classifier and seeded venue areas. GitHub Actions PR CI on head `0657cf7`: `build-test`, `docker`, `secret-scan`, `lint-test` succeeded.
- **UNVERIFIED:** frontend consumption/rendering of `quickReplies`. Do not claim frontend compatibility.
- **OWNER-CONFIRMED:** implementation author is Antigravity. Git commit author metadata is not evidence of which agent implemented the change.

### Consequences
- Phase 11 remains `IN PROGRESS` with DoD 4 open.
- **Risk:** deployment or production-configuration issues may be discovered late, after Phase 12 changes are built.
- **Mitigation:** DoD 4 (public deploy + post-deploy health check) must be completed before Phase 12 is closed and before the README is presented as portfolio-complete.

---

## ADR-028 Addendum — PR2-A Minimum-Spend and Area-Resolution Scope (2026-12-21)

**Status:** PM accepted this PR2-A scope and policy only. ADR-028 remains `PROPOSED` overall, except for its previously recorded limited PR1 exception and this accepted PR2-A scope.
**Related:** ADR-028, ADR-029, `docs/PHASES.md`, D8 Track B evidence in `docs/evidence/phase12/d8/results/`

### Decision and relationship to the original proposal

The original ADR-028 proposal defined PR2 as clarification UX, optional `quickReplies` and `lastIntent`, safe validation of client-supplied intent, and bounded one-turn context; D2–D5 were unresolved. Its general matching and no-match behavior also allowed existing venue-wide behavior to remain. Those statements remain in the ADR as historical proposals, not accepted requirements.

The PM-approved PR2-A scope below conflicts with and supersedes those proposals only for PR2-A. It does not silently amend the original proposal or accept the remaining ADR-028 scope. PR2-A is limited to existing `MINIMUM_SPEND` and `VENUE_AREA` behavior:

1. Exact active-area matches may be answered directly.
2. Candidate-only normalization may remove at most one explicitly allowed terminal suffix: `-nya`, `'s`, `nya`, or `lah`.
3. After normalization, require full exact area-name equality. Do not use fuzzy matching, arbitrary stemming, or global substring matching.
4. A unique token-boundary partial candidate requires user confirmation before returning a price. `Bar` may suggest `Bar Side`; `floor` may suggest `Main Floor`.
5. `VVIP` must not match `VIP`.
6. Unknown areas such as `Skybox` must not receive an unrelated area's price. Disclose that the area is not found, list available active areas, and request a choice.
7. Multiple area mentions require the customer to select one before answering a single-area minimum-spend question.
8. Do not silently select an area or provide a venue-wide price summary when the user asks about a specific unresolved area.
9. For a zero-minimum area, say that no minimum spend applies rather than representing zero as a minimum-spend price in a single-area answer.
10. For mixed-minimum areas such as VIP, communicate that some tables have no minimum while other tables have the positive configured range.
11. Preserve existing venue scoping and deterministic database-backed answers.

### Explicit exclusions

- No Model K changes or retraining.
- No theta changes.
- No ML service changes.
- No new intents or classifier taxonomy.
- No database migration or API contract change.
- No PR2-B, PR3, quick replies, or conversation memory.

D8 Track B was accepted by the PM with limitations and does not evaluate Model K accuracy. This 2026-12-21 addendum records only the PR2-A policy and scope; PR2-A had not started at the time. PR2-B and PR3 were unauthorized at that date. A separate PR2-B1-only exception was recorded on 2026-12-22 under ADR-029; it does not widen or rewrite this PR2-A approval.

### PR2-A responsibility assignment

| Responsibility | Assigned agent |
|---|---|
| Documentation/evidence correction | GitHub Copilot |
| Implementation author | Codex |
| Sole independent code reviewer and QA | Claude |
| PM approval | GPT |
| Owner | Rangga |

Claude is the sole independent reviewer and is assigned QA/regression verification for Codex's implementation. GitHub Copilot supports documentation and evidence. These are assignments; no independent review or QA execution is claimed as completed.

### ADR-028 PR2-A Addendum: amendment to rule 8 (2026-12-22)

For MINIMUM_SPEND with no matched area, no area marker and 2+ unresolved
meaningful tokens, the venue-wide summary is returned, prefixed with a
disclaimer that an unlisted area is not available. One unresolved token
still returns the unknown-area response without prices.

PM: approved. Owner: approved (2026-12-22).
Known limitation: the generic-token list is incomplete.

The PR2-B1 extension and evidence record are maintained under ADR-029 above. The PR2-A addendum and its exclusions remain limited to the PR2-A scope as approved on 2026-12-21; the later PR2-B1 exception does not widen or rewrite that approval.

### Phase 12 PR2 split status (2026-12-22)

- **PR2-B1:** minimum-spend area clarification `quickReplies` only; implementation authorized under the ADR-029 extension and merged (PR #30, merge `cfde96cc52d5f14af55fcf29c81edfb8316a34b3`); PR CI succeeded; PR #31 merged the documentation/governance reconciliation; **backend runtime verification using actual Model K classifier: PASS** (OpenCode owner-provided runtime report, 2026-12-23; archived at `docs/evidence/phase12/pr2b1-runtime/report.md`, cases R1–R12). No further implementation PR planned for B1.
- **PR2-B2:** `lastIntent`, `effectiveIntent`, bounded one-turn continuation, and associated D2–D5 decisions. `DEFERRED` by PM on 2026-12-22 (option D4-c: keep B1 `quickReplies`). Reopened by Owner instruction 2026-12-23 for **design and evaluation preparation only**; D2–D5 are reopened for PM/Owner decisions, not accepted automatically. Previous D4-c deferral remains in the historical record. Evaluation dataset preparation is permitted. **Implementation is NOT AUTHORIZED yet.** No B2-specific Phase 11 DoD 4 implementation exception has been granted.
- **PR3:** `NOT AUTHORIZED`.


### ADR-028 Addendum — PR2-B1 Runtime Evidence (2026-12-23)

**Status:** Record of owner-provided runtime verification; does not change ADR-028 overall `PROPOSED` status.
**Date:** 2026-12-23
**Related:** ADR-028, ADR-029, `docs/PHASES.md`, `docs/evidence/phase12/pr2b1-runtime/`

#### Runtime verification scope

OpenCode owner-provided read-only runtime verification against `POST http://localhost:8080/api/v1/chat` using the actual Model K classifier (`chat-modelk-lr-d98a37b805f0f770`), venueId 2, 12 cases R1–R12, paced at 8-second intervals after a 65-second initial wait. No source code, documentation, model, theta, BR-24, or database changes were made. No Maven tests were executed. No Docker images were rebuilt.

#### Results (full detail in archived report)

| Case | Message class | HTTP | Route | Intent | quickReplies | Outcome |
|---|---|---|---|---|---|---|
| R1 | Opening hours | 200 | LOCAL | OPENING_HOURS | 0 | PASS |
| R2 | Minimum spend VIP | 200 | LOCAL | MINIMUM_SPEND | 0 | PASS — Rp 5.000.000 |
| R3 | Minimum spend VIP + Main Floor | 200 | LOCAL | MINIMUM_SPEND | 2 | PASS — clarification quickReplies |
| R4 | Venue areas | 200 | LOCAL | VENUE_AREA | 0 | PASS — Main Floor, VIP, Bar Side |
| R5 | Tax question | 200 | LOCAL | VENUE_AREA | 0 | FINDING-01 — misclassified as VENUE_AREA (confidence 0.2799); OPEN |
| R6 | Gibberish | 200 | REFUSED | OUT_OF_SCOPE | 0 | PASS — safe refusal |
| R7 | Invalid venue 999999 | 404 | — | — | — | PASS — Venue not found; no route-log row |
| R8 | 501-char message | 422 | — | — | — | PASS — validation error; no route-log row |
| R9 | Minimum spend VVIP | 200 | LOCAL | MINIMUM_SPEND | 3 | PASS — safe unknown-area clarification; no VIP price leaked |
| R10 | Minimum spend VIPnya | 200 | LOCAL | MINIMUM_SPEND | 0 | PASS — Rp 5.000.000 |
| R11 | Minimum spend Bar | 200 | LOCAL | MINIMUM_SPEND | 1 | PASS — Bar Side clarification |
| R12 | Minimum spend Skybox | 200 | LOCAL | MINIMUM_SPEND | 3 | PASS — safe unknown-area clarification |

All 10 successful chat responses produced `ml_available=true` route-log rows with `classifier_ms` populated; R7 and R8 created no route-log rows.

#### Archived evidence

`docs/evidence/phase12/pr2b1-runtime/`:
- `report.md` — full runtime report
- `results.jsonl` — per-request records (payload, HTTP status, complete raw body, parsed fields)
- `api-container.log` — complete API container logs captured for privacy search
- `test_phrases.txt` — phrases used in privacy log search
- `privacy_matches.txt` — privacy grep output (empty)
- `db_rows.txt` — full `chat_route_logs` rows after tests
- `SHA256SUMS.txt` — SHA-256 checksums for all archived files

Checksums verified with `sha256sum -c`; all OK.

#### Privacy

Complete available API container logs were searched (no 30-minute restriction) for all 12 actual test-message phrases. Matches: 0; output empty. This negative log search covers only the available API container logs for the listed phrases; it does not prove absence of message text in every other form of storage, telemetry, or log location.

#### Known findings

- **FINDING-01 (OPEN — classifier quality):** R5 tax question `"Berapa pajak yang dikenakan di venue ini?"` classified as `VENUE_AREA` (confidence 0.2799) and answered with an area list. Pre-existing classifier-quality finding; no Model K or theta changes made.
- **FINDING-02 (UNVERIFIED):** BR-24 behavior with an actual BYOK key has not been verified at runtime. No credentials used or invented.
- **FINDING-03 (UNVERIFIED):** Frontend `quickReplies` consumption/rendering has not been verified.

#### Route-log controls

Two earlier `FALLBACK` route-log entries (IDs 2 and 3, `ml_available=false`) are classifier-down controls from before this verification, not positive Model K tests.

#### Disposition

PR2-B1 backend runtime acceptance: PASS. Phase 12 is not declared complete by this verification. PR2-B2 remains governed by the separate PR2-B2 governance update below. PR3 remains `NOT AUTHORIZED`.

### PR2-B2 Governance Update (2026-12-23)

**Record:** Owner instruction dated 2026-12-23.

- PR2-B2 is **REOPENED for DESIGN AND EVALUATION PREPARATION ONLY**.
- D2–D5 are **reopened for PM/Owner decisions**, not accepted automatically.
- Previous D4-c deferral (PM, 2026-12-22: keep B1 `quickReplies`) remains in the historical record.
- Evaluation dataset preparation is **permitted**.
- **Implementation is NOT AUTHORIZED yet.**
- No B2-specific Phase 11 DoD 4 implementation exception has been granted.
- PR3 remains **NOT AUTHORIZED**.

No implementation PR for B1 or B2 is created by this update.

### ADR-028 Addendum — PR2-B2 PM Recommendations (2026-12-23)

**Status:** `PM RECOMMENDED (2026-12-23) - PENDING OWNER APPROVAL`. Not Owner approval. ADR-028 remains `PROPOSED` overall.

- **D2:** `lastIntent` optional; only `MINIMUM_SPEND`; anything else grants no override; no migration.
- **D3:** never override `OUT_OF_SCOPE`; no LLM call for it; theta unchanged.
- **D4:** stateless untrusted client hint; cannot prove provenance, freshness, one-time use, or originating venue.
- **D5:** `effectiveIntent` internal; raw Model K `intent` stays in response/telemetry.
- **Scope:** continuation applies only to raw `VENUE_AREA >= theta`, exactly one active area in the current venue, approved filler list; none when classifier is down.

**Gates as of 2026-12-23 (historical; superseded):**
- PR2-B2 implementation: `NOT AUTHORIZED`
- PR2-B2 DoD 4 exception: `NOT GRANTED`
- Phase 11: `IN PROGRESS`, DoD 4 `OPEN`
- Frontend `quickReplies`/`lastIntent` consumption: `UNVERIFIED`

### ADR-028 Addendum — PR2-B2 Approval & PM GO WITH CONDITIONS (2026-12-24)

**Status:** Owner approved D2–D5 for PR2-B2 implementation on 2026-12-24; PM verdict `GO WITH CONDITIONS`. ADR-028 remains `PROPOSED` overall. Previous statuses (including D4-c deferral 2026-12-22 and PM recommendations 2026-12-23) remain in the historical record above.

**Decisions and binding constraints:**
- **D2:** `lastIntent` optional; accepted value is `MINIMUM_SPEND` only; do not print `lastIntent` in `toString`.
- **D3:** override applies only on the `LOCAL` path with raw intent `VENUE_AREA`, valid `MINIMUM_SPEND` hint, and D4 conditions met. Never alter `OUT_OF_SCOPE`, `ADVANCED_CONVERSATION`, below-theta, or classifier-down paths.
- **D4:** must match exactly one active area in the current venue. All remaining tokens must come from a narrow filler whitelist justified by baseline candidate messages. Do not add `untuk`, `di`, `meja`, or `table` without evidence.
- **D5:** `effectiveIntent` is an internal variable only. The response `intent` remains the raw Model K intent. Accepted limitation for B2 v1: telemetry log (`chat_route_logs`) does not yet distinguish B2 results from regular `VENUE_AREA`.

**Phase 11 DoD 4 scoped exception (ADR-029 extension, 2026-12-24):**
- PR2-B2 implementation: `AUTHORIZED`
- Scoped Phase 11 DoD 4 exception granted **only** for PR2-B2 implementation and merge.
- Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN`.
- PR3 remains `NOT AUTHORIZED`.
- Frontend `lastIntent` consumption/sending remains `UNVERIFIED` (separate integration verification, not a blocker for backend implementation).

### ADR-028 Addendum — Limited D3/D4 Amendment for Area-Only Resolution (2026-12-24)

**Status:** Owner approved (2026-12-24) on branch `fix/chat-area-resolution`. ADR-028 remains `PROPOSED` overall.

- **D3 (limited amendment):** When the classifier is available and the message satisfies `areaOnly` (exact single active area via `ChatAreaMatcher.Matched`, empty `conjoinedUnresolvedTokens`, and all `unresolvedTokens` inside `{area, ya, yang, aja, kalau, saja, dong}`), the backend routes `LOCAL` deterministically regardless of raw classifier label/confidence (including `OUT_OF_SCOPE`, `ADVANCED_CONVERSATION`, or below-theta):
  - With `lastIntent = MINIMUM_SPEND`: effective intent is `MINIMUM_SPEND` (existing minimum-spend handler).
  - With no `lastIntent` (null/blank): effective intent is `VENUE_AREA` (existing venue-area handler).
- **D4 (filler update):** `dong` is added to the approved filler whitelist for `areaOnly` resolution.
- **Classifier evidence:** Raw Model K `intent`, `confidence`, and `modelVersion` remain untouched in both `ChatResponse` and `chat_route_logs`. Route `LOCAL` may therefore be logged alongside a raw `OUT_OF_SCOPE` intent.
- **LLM & BR-24:** Resolved `areaOnly` requests never invoke an LLM, even with BYOK credentials present. `BR-24` is unchanged.
- **Out of scope:** `quickReplies` with more than three options remain out of scope for separate work.
- **Governance:** Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN` (exception scoped to this PR only). PR3 remains `NOT AUTHORIZED`.

### ADR-028 Addendum — Deterministic Bilingual Greeting & Farewell (2026-12-28)

**Status:** `ACCEPTED — SCOPED PM APPROVAL (2026-12-30)` (branch `feature/chat-greeting-farewell`). ADR-028 overall remains `PROPOSED`.

- **Scope:** Full-message deterministic detection of bilingual (Indonesian/English) greetings and farewells in `ml-service` (`app/chat_interaction.py`), reusing `chat_text.normalize_for_dedup`. Matches 1–2 phrases of the same `kind` and `language` plus at most one optional salutation (`kak|bro|sis`) before or after; anything else (including `makasih`/`thanks`, `oke`, `sip`, `ya`, standalone `nanti`/`later`) returns `null`. Business questions combined with greetings or farewells must not be swallowed.
- **PM scoped approval date:** 2026-12-30.
- **Owner decisions date:** 2026-12-30.
- **Owner specification decisions (2026-12-30, authorized):**
  - **F-01 (KEEP):** Owner retains `"sampai nanti"` as `FAREWELL` (`ID`). Standalone `"nanti"` and `"later"` remain non-farewell (`None`).
  - **F-02 (ADD):** Owner approves adding `"selamat tinggal"` as `FAREWELL` (`ID`).
  - **F-03 (KEEP):** Owner explicitly retains standalone Indonesian time-of-day words (`pagi`, `siang`, `sore`, `malam`) as `GREETING` (`ID`). This behavior is intentional.
- **Scoped approval boundary:** This acceptance does not authorize 14-intent retraining, Theta changes, Model K artifact changes, other Phase 12 features, or PR3.
- **Matching limitations:** Full-message deterministic matching only; no fuzzy matching, no partial prefix stripping on business questions, no `THANKS` feature, and no change to the salutation whitelist.
- **Optional classifier field:** `POST /ml/chat/classify` returns an optional `"interaction": {"kind","language","salutation"} | null` field. Raw `intent`, `confidence`, `requiresLlm`, and `modelVersion` remain untouched (`requiresLlm` stays raw classifier metadata, not Java's final decision to call an LLM). This overrides the FastAPI/contract exclusion for **this feature only**.
- **Spring routing & composition:** `ChatClassifierClient` parses `interaction` leniently (missing/invalid → `null`, never an error; 3-argument `ChatClassification` constructor preserved). When `interaction` is present, `ChatService` overrides routing to `LOCAL` even when raw intent is `OUT_OF_SCOPE` or `ADVANCED_CONVERSATION`, and even below theta. Only full-message matches qualify. No LLM call is made, `quickReplies` are empty, and raw intent/confidence/modelVersion are preserved. Replies are composed in `ChatAnswerService`, mirroring language and typed salutation only, using injected `Clock` + venue timezone for greeting time words (`ID`: pagi 04–10, siang 11–14, sore 15–17, malam 18–03; `EN`: morning 04–11, afternoon 12–17, evening 18–03; omitted if timezone unavailable). Farewell needs no time word.
- **Bilingual resolution:** Resolves bilingual replies for greeting/farewell **only** (ADR-025 PENDING 4).
- **Unchanged:** Model K, theta, datasets, artifacts, `ChatFallbackMatcher` (classifier-down keeps existing behaviour), business-date logic, DB migrations, public API schema, session/history, and auto-greet on open/close.
- **Process note:** Implementation, commit `1ee58ba`, and its push occurred before written PM approval; this note records that sequence and is **not** retroactive authorization.

### ADR-029 Amendment — Scoped DoD 4 Exception for Greeting & Farewell (2026-12-28)

**Status:** `ACCEPTED — PR #37 ONLY (2026-12-30)` (branch `feature/chat-greeting-farewell`).

- **Owner approval (2026-12-30):** `SETUJU — ADR-029 PR #37 ONLY. Saya sebagai Owner menyetujui pengecualian terbatas untuk implementasi dan merge PR #37. Deployment publik dan health check Phase 11 tetap wajib.` Sumber: pesan persetujuan Owner dalam percakapan ChatGPT tertanggal 2026-12-30.
- **PM verdict (2026-12-30):** `APPROVE WITH CONDITIONS`. Pengecualian ini disetujui hanya untuk implementasi dan merge PR #37. Persetujuan ini tidak menghapus atau membatalkan kewajiban deployment publik dan health check pasca-deployment. DoD 4 Phase 11 tetap OPEN dan Phase 11 tetap IN PROGRESS. Pengecualian ini tidak berlaku otomatis untuk PR berikutnya. Phase 12 tetap IN PROGRESS dan PR3 tetap NOT AUTHORIZED.
- **Conditions and boundaries:** This exception does not waive public deployment, post-deployment health check, DoD 4, or the Phase 11 gate for later work. It does not apply automatically to future PRs and does not authorize PR3.
- **Chronology:** PR #37 merged on `2026-12-30T05:04:17Z` as merge commit `e7f888e24e68b20bdd10f951e06ee8f95cd9481c`; this governance record was created after merge. Waktu persis approval relatif terhadap merge tidak tercatat di repository.
- Scoped Phase 11 DoD 4 exception applies **only** to this greeting & farewell PR.
- Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN` and must still be completed before Phase 12 closes.

### ADR-028 Addendum — Courtesy Expansion and Mixed Business Messages (2026-12-31)

**Status:** `OWNER GO — SCOPED IMPLEMENTATION AUTHORIZED (2026-12-31)`. ADR-028 remains `PROPOSED` overall. The Owner authorized this courtesy PR only; Model K 14-intent remains on hold.

#### Interaction and greeting scope

- Preserve existing PR #37 full-message `GREETING` and `FAREWELL` behavior in `interaction`.
- Add `THANKS` to `interaction` for pure full-message courtesy using only this initial inventory: `makasih`, `makasih ya`, `terima kasih`, `thanks`, `thank you`, and `thx`.
- Add exact greeting phrases `hai semua`, `hai semuanya`, `halo kakak`, and `halo guys`. These are phrase variants, not additions to the optional salutation whitelist.
- Pure THANKS receives a polite reply in the detected language. Existing salutation behavior remains unchanged.

#### Bounded greeting aliases

- Greeting aliases are context-specific multi-token morning-greeting phrases, not globally normalized tokens: `selamat pag`, `selamat pagii`, `slamat pag`, `slamat pagi`, and `slmt pagi`; `helo` is an Indonesian greeting phrase.
- Standalone `pagi` remains a `GREETING` (PR #37). Standalone `slamat`, `slmt`, `pag`, and `pagii` are not greetings.
- `slamat tinggal` and `slmt tinggal` do not match `FAREWELL` (no cross-category alias leakage).
- No unrestricted edit-distance or general typo correction is used. `lagi`, `salam`, `hari`, `thanks for the help`, and the standalone incomplete aliases remain negative controls.
- The original message is never rewritten before Model K classification.

#### Mixed courtesy metadata and routing

- Add one optional internal enum field, `courtesyPrefix`, with allowed values `GREETING_ID`, `GREETING_EN`, `THANKS_ID`, `THANKS_EN`, or `null`.
- Set `courtesyPrefix` only when an explicitly supported greeting or THANKS prefix is separated from a non-empty remainder by comma, period, exclamation mark, or newline. Whitespace alone is not a delimiter.
- For mixed messages, `interaction` is `null`; `courtesyPrefix` is presentation metadata only. Python sends the original full message to Model K. The classifier's full-message intent, confidence, and modelVersion remain the actual evidence. Java keeps the resulting business route and never uses `courtesyPrefix` to determine routing.
- Java adds the fixed localized prefix only after a successful `LOCAL` business answer: `GREETING_ID` → `Halo!`; `GREETING_EN` → `Hello!`; `THANKS_ID` → `Sama-sama!`; `THANKS_EN` → `You're welcome!`. The factual answer tail and quickReplies remain unchanged.
- No prefix is added on `REFUSED`, `ADVANCED_AI_REQUIRED`, fallback, or LLM routes. Public `ChatResponse` remains unchanged. No Java NLP classifier is added.
- Mixed farewell/business input produces neither a FAREWELL `interaction` nor `courtesyPrefix`. Java follows the actual classifier result for the complete original message and adds no farewell text.

#### Farewell CD-01–CD-04 decisions

- **CD-01 — Audience parity:** add exact full-message variants `dadah kakak`, `bye guys`, `goodbye guys`, `sampai jumpa semuanya`, `good night kakak`, and `bye semua`. No wildcard audience matching.
- **CD-02 — Additional phrase:** add exact full-message `see you soon` as English FAREWELL.
- **CD-03 — Typo policy:** no farewell typo aliases in this PR. `dadahh`, `byee`, `sampai jmpa`, `good bye`, and `selamat tingal` remain unsupported.
- **CD-04 — Mixed farewell/business:** for example, `sampai jumpa, jam buka berapa?` is not a FAREWELL interaction, receives no courtesyPrefix, and is sent in full to Model K. Its final route follows the actual classifier result.
- **CD-05 — Owner-approved 120-case courtesy variant coverage (2026-12-31):** expand exact category/language phrase inventories in `ml-service/app/chat_interaction.py` to cover 118 positive cases (40 GREETING: 32 ID, 8 EN; 38 THANKS: 23 ID, 15 EN; 40 FAREWELL: 22 ID, 18 EN) and keep 2 compliment negative controls (`gud job`, `good jb`) returning `None`. Uses exact phrase matching only — no global `_TOKEN_ALIASES`, no unrestricted fuzzy/edit-distance matching, and strict category/language separation. Standalone `pgii`, `siank`, `soree`, and `mlmm` are explicitly supported; standalone `pag`, `pagii`, `slamat`, and `slmt` remain non-matching; standalone `pagi` remains `GREETING`. The new explicit `FAREWELL` variants supersede **CD-03** only for those listed exact phrases. Model K 11-intent registry, datasets, theta, artifact, and public API contract remain unchanged.
- **CD-06 — Courtesy Typo Batch 2 (2026-12-31):** deduplicated 240 standalone candidates against PR #37 and Batch 1 (`_PHRASES`). Skipped 1 exact duplicate (`makasih bgt` in `THANKS`/`ID`). Held 3 ambiguous candidates (`mlm` in `GREETING`/`ID`, `mari semua` in `FAREWELL`/`ID`, `goodbuy` in `FAREWELL`/`EN`). Added **236** unique exact phrases (`GREETING`/`ID`: 41, `GREETING`/`EN`: 38, `THANKS`/`ID`: 43 incl. `tengkyu` and `tengkiu`, `THANKS`/`EN`: 36, `FAREWELL`/`ID`: 41, `FAREWELL`/`EN`: 37). Added 28 mixed courtesy/business prefix test cases and 6 mixed farewell/business negative test cases. Semantic exclusions (`good job`, `gud job`, `good jb`) and held candidates remain negative controls. Exact category/language phrase tuples only — no global `_TOKEN_ALIASES`, no unrestricted fuzzy/edit-distance matching, no Model K training/dataset/theta/artifact/API changes.
- **CD-07 — Reviewer Findings Remediation (2026-12-31):** restricted `_match_phrases` to (a) 1 exact phrase in `_PHRASES`, or (b) 2 phrases both in `_BASE_PHRASES` (the original PR #37 `6e2fcd6` `GREETING`/`FAREWELL` list, same category and language). Added 12 canonical/salutation phrases (total: **411**, 0 duplicates, 0 conflicts): `THANKS`/`ID` (`makasih banyak`, `oke makasih`, `makasih kak`, `makasih bro`, `terima kasih kak`), `THANKS`/`EN` (`thanks a lot`, `thank you so much`, `thanks for the help`, `thanks kak`, `thanks bro`), `FAREWELL`/`EN` (`take care`, `see ya`). `"thanks for the help"` is now positive `THANKS`/`EN` (supersedes prior negative control). Extended `_PREFIX_DELIMITERS` to include `?`. Standalone alias policy preserved (`pagi`, `pgi`, `pgii`, `paggi`, `pgai`, `siank`, `soree`, `mlmm` positive; `pag`, `pagii`, `slamat`, `slmt`, `mlm`, `lagi`, `salam`, `hari` negative). Preserves CD-01 through CD-06.
- **CD-08 — N5 Explicit Allowlist & N3 Provenance Artifact (2026-12-31):** replaced the generic Cartesian `_BASE_PHRASES` pairing in `_match_phrases` with a finite, explicit `_ALLOWED_COMBINATIONS` allowlist of 8 sequences (`GREETING`/`ID`: `halo pagi`, `hai selamat malam`, `halo selamat pagi`; `GREETING`/`EN`: `hello good morning`, `hi good evening`; `FAREWELL`/`ID`: `dadah sampai nanti`; `FAREWELL`/`EN`: `bye see you`, `bye bye`). Arbitrary pairs such as `halo hai`, `hello hi`, `bye goodbye`, and `dadah dadah` now return `None`. Both `detect_interaction` and `detect_courtesy_prefix` share this policy. Created row-by-row provenance inventory at `docs/evidence/chat-courtesy/phrase-provenance.csv` (411 unique tuples, 0 duplicates, 0 conflicts) and `docs/evidence/chat-courtesy/README.md`. CD-01 through CD-07 and historical ADR-028/ADR-029 decisions remain unchanged.

#### Scope and evidence boundaries

- Keep business routing, `ChatIntent`, Model K artifact and class count, theta, datasets, public response schema, and existing B17–B23 behavior unchanged. **OPEN — B20 response specificity:** preserve the existing response and track any specificity change separately; this PR does not expand that work.
- This addendum does not authorize 14-intent registry changes, dataset promotion, retraining, theta changes, or artifact activation.
- The implementation does not claim that Model K's full-message prediction equals the prediction for the bare business suffix. Java preserves the actual full-message classifier result without courtesy-based override.

### ADR-029 Amendment — Scoped Courtesy PR Exception (2026-12-31)

**Status:** `OWNER APPROVED — COURTESY PR ONLY (2026-12-31)`. This is a scoped exception for implementation, review, and merge of the courtesy scope recorded in the 2026-12-31 ADR-028 addendum.

- Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN`.
- Public deployment and the post-deployment health check are not waived. ADR-019 hosting must be resolved before deployment proceeds.
- This exception does not authorize work outside the courtesy PR, including Model K 14-intent activation, retraining, theta changes, dataset promotion, or artifact changes.
- No other Phase 11 obligation is waived. No public deployment is authorized by this exception.

---

## ADR-030 — Model K 14-Intent Migration (K14-0)

**Status:** `DRAFT / PROPOSED` (2027-01-01). Not approved for final training, artifact activation, or public deployment until PM and Owner record written approval.
**Owner direction:** 2027-01-01 — Owner directed migration of Model K from 11 to 14 intents.
**PM verdict (K14-0):** `GO WITH CONDITIONS` (documentation, dataset qualification, and contract design only).
**Related:** ADR-024, ADR-025, ADR-028, ADR-029, `docs/PHASES.md`, `ml-service/data/chat/candidates/reports/train_v3_candidate_build_report.md`

### 1. Goal & Scope

Migrate Model K intent classification from 11 intents to 14 intents by adding:
- `GREETING`
- `FAREWELL`
- `THANKS`

ADR-028 remains **`PROPOSED` overall**; its dated addenda authorize only their narrow scopes. This migration is a separate scope governed exclusively by ADR-030.

### 2. Relationship to Deterministic Courtesy Handling (CD-01–CD-08)

- **Deterministic detector (`ml-service/app/chat_interaction.py`)** remains the primary fast-path for exact full-message courtesy (`interaction`) and delimited mixed courtesy prefixes (`courtesyPrefix`) per CD-01 through CD-08.
- **Model K (14-intent)** serves as the statistical fallback/classifier when `interaction == null` (e.g., phrasing variations, typos, or greetings/farewells/thanks not matched by the finite deterministic inventory).
- `courtesyPrefix` remains presentation-only metadata and never overrides business routing.
- Existing accepted courtesy decisions (CD-01–CD-08) and phrase provenance (`docs/evidence/chat-courtesy/phrase-provenance.csv`) remain unchanged.

### 3. Dataset Qualification & Frozen Baseline Preservation

- **Preserved unchanged (11-intent baseline):**
  - `ml-service/data/chat/train_v2.jsonl` (887 records; LF blob SHA-256 `41177db35fac9331e9e0ded94cb298c21f7521d47d6db571db6fdc9b4928f3b6`; WT CRLF SHA-256 `1966ed9963134e75ccfe7c023b7dfe45f11a2dcd1b0e55136925ef18ca4c055c`).
  - Frozen validation files: `val.jsonl`, `val_accept.jsonl`, `val_accept_b2.jsonl`.
  - Existing Model K artifact `chat-modelk-lr-d98a37b805f0f770`, fingerprints, and canonical ADR-024 theta `0.2663504950761663`.
- **Provisional candidate (not yet canonical):**
  - `ml-service/data/chat/candidates/train_v3_1220.candidate.jsonl` (1,220 records; LF SHA-256 `dd3ffa6750a5d3b451765523f5b65735ed3b0df64c1d0d04d49ca1cbe743d743`; WT CRLF SHA-256 `eef443ebf1f2de6617cc3f8102761094542bf44c7e82cda9d088ed2e48fd39f8`).
  - Composition: `887 (train_v2) + 201 (grok_positives) + 64 (grok_oos_topup) + 38 (qwen_negatives_contrastive) + 30 (grok_oos_boundary_v1) = 1,220`.
  - `OUT_OF_SCOPE`: `311 / 1,220 = 25.4918%`.
  - 4 candidate-only label corrections: `tr-0454` (`OUT_OF_SCOPE` → `GREETING`), `tr-0456` (`OUT_OF_SCOPE` → `THANKS`), `tr-0488` (`OUT_OF_SCOPE` → `GREETING`), `tr-0489` (`OUT_OF_SCOPE` → `THANKS`). Zero exact/normalized overlap with `val_accept_b2.jsonl`.
  - Qwen accounting: `47 = 38 included + 2 leakage-excluded (qwen-inv-001a, qwen-inv-001b) + 7 HOLD (qwen-neg-001/002/003/004/009/014/018)`.

### 4. Validation, Heldout, and Threshold Policy

- New 14-intent validation and heldout datasets must be separate files; frozen 11-intent validation files must never be edited.
- **Validation (14-intent):** Must cover all 14 intents with zero exact/normalized/near-duplicate or variant-family leakage against training.
- **Heldout (14-intent):** Must cover all 14 intents, be authored independently from training, be frozen with SHA-256 checksum, and never be used for training or threshold selection. Currently **BLOCKED** (not yet present in repository).
- **Threshold (14-intent):** ADR-024 theta (`0.2663504950761663`) remains settled **for the 11-intent model only**. A new threshold for the 14-intent model must be selected on the approved 14-intent validation split and recorded before activation.

#### 4.1 Historical 11-intent validation sets are not 14-intent evaluation data

The frozen 11-intent validation sets (`val.jsonl`, `val_accept.jsonl`, `val_accept_b2.jsonl`) are historical diagnostics and reconciliation data only. They are **not** official 14-intent evaluation or threshold-selection datasets, must not be used for 14-intent model training, threshold tuning, or final acceptance, and must never be edited. Legacy overlap findings between the 14-intent candidate and these retired validation sets must be recorded in the adjudication record, but such overlap alone does not disqualify a training record. The new 14-intent validation split must independently satisfy zero exact, normalized, near-duplicate (`cosine >= 0.85`, TF-IDF char_wb 2-4), and variant-family leakage against the final training candidate.

Until K14-3, the existing CI and gates (`.github/workflows/ci-ml.yml`, `ml-service/scripts/evaluate_chat_classifier.py`, `ml-service/scripts/ci_near_dup_gate.py`) still use the historical 11-intent baseline; this condition is expected during migration and is not a violation of the policy separating historical 11-intent validation sets from future 14-intent validation data.

### 5. Python–Java Compatibility, Courtesy Routing & Registry Safety

- Replace Python positional slice `LOCAL_INTENTS = INTENTS[:9]` (`ml-service/app/chat_text.py:22`) with an explicit immutable set/tuple.
- Replace Java ordinal check `ordinal() < ADVANCED_CONVERSATION.ordinal()` (`api/src/main/java/com/nightvenue/api/chat/ChatIntent.java:18-20`) with an explicit `switch`/set membership check.
- **Courtesy routing & LLM eligibility (when `interaction == null`):**
  - When `interaction == null`, the existing area-only resolver (`resolveAreaOnlyIntent`) executes **before** statistical courtesy handling.
  - A successful area-only match takes precedence over a predicted courtesy intent, preserving the business/area answer (and allowing `courtesyPrefix` to apply once on that area-only answer).
  - Raw classifier `intent`, `confidence`, and `modelVersion` remain unchanged in public response and route-log metadata.
  - If no area-only match exists and the classifier predicts `GREETING`, `FAREWELL`, or `THANKS`, the courtesy path remains `LOCAL` and **never LLM-eligible** regardless of confidence (`ChatRoutingPolicy.llmEligible()` returns `false`; `ChatLlmEligibility.shouldAttempt()` returns `false`).
  - High-confidence courtesy (`confidence >= threshold`) produces a local Indonesian courtesy reply with no additional `courtesyPrefix`.
  - Low-confidence courtesy (`confidence < threshold`) produces a neutral Indonesian clarification with no additional `courtesyPrefix`. Never routes to `ADVANCED_AI_REQUIRED` and never calls BYOK LLM.
  - A genuine business question misclassified as courtesy, without an area-only match, is not escalated to LLM.
  - Existing deterministic `interaction` preserves its accepted ID/EN behavior (CD-01–CD-08).
  - `OUT_OF_SCOPE` remains never LLM-eligible; `ADVANCED_CONVERSATION` retains existing policy; unknown/invalid intents use existing fallback.
- Maintain strict compatibility: Java consumer readiness (K14-1) must ship before any 14-intent Python response or model artifact can be activated.

### 6. Atomicity, `load_model()` Gates, Rollback, Docker, CI, and Phase 11 DoD 4

- **`load_model()` hard gates (`ml-service/app/chat_training.py:446-495`):**
  - `meta["intents"] == list(INTENTS)`
  - `set(pipeline.classes_) == set(INTENTS)`
  - `actual_class_order == meta["class_order"]`
  - Exact `library_versions` match (including `scikit-learn` and Python runtime).
  - Consequence: deploying a 14-intent Python registry with an 11-intent artifact raises `ModelLoadError` → model unavailable → HTTP **503**.
- **Versioned release & rollback:**
  - Java API must support 14 intents first (K14-1).
  - Python 14-intent registry and 14-class artifact must be built and deployed together in **one ML-service image**, paired with `theta_14`.
  - Rollback reverts the **entire ML-service image digest** and matching threshold configuration (ADR-024 `0.2663504950761663` for `chat-modelk-lr-d98a37b805f0f770`), never just the `.joblib` file.
- Docker (`Dockerfile`, `.dockerignore`), `container_smoke.py`, `ci_near_dup_gate.py`, and `.github/workflows/ci-ml.yml` are updated in K14-3/K14-5 only after gates pass.
- **Phase 11 DoD 4:** Remains `OPEN`. This ADR does **not** grant a DoD 4 exception or waive public deployment / post-deployment health checks.

### 7. Implementation Phasing

| Phase | Scope | Gate |
|---|---|---|
| K14-0 | ADR-030 draft, V3 qualification, split plan, routing contract | PM/Owner review |
| K14-1 | Java consumer readiness (`ChatIntent` 14 enum, non-ordinal `isLocal()`, courtesy handlers `interaction == null`, explicit `llmEligible` exclusion, low-conf local clarification, default ID) | Independent review + Owner Maven |
| K14-2 | Dataset train/validation/heldout freeze & leakage check | Owner independent heldout delivery |
| K14-3 | Python registry, validator, evaluator, and CI | Independent review |
| K14-4 | Training, evaluation, and `theta_14` selection | Written PM/Owner GO |
| K14-5 | Docker, release image, smoke test, cutover, and rollback evidence | Full gate PASS |
