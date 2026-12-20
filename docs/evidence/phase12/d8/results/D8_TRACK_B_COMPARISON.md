# D8 Track B — Paired Baseline vs PR1 Backend Evaluation

Track B only. The test-only gold-intent stub supplied each row's frozen `expected_intent` with confidence `0.99` and model version `d8-track-b-gold-stub`. It was not Model K. No application source or frozen input was changed.

## Run integrity

- Dataset SHA-256: `33ed4c3cb1957ab166ff90adc9c2a38dbc4ad18895029754c0002e19c58750d0` (verified against the frozen input manifest).
- Fixture manifest SHA-256: `27d20d5d9938f3d0c28fd392075c0f923a5e9f08b3db852e52259e81bfc7b3ed`.
- Baseline commit / venue ID: `bb311de493f89880b4f5f8e7497ba21b4c14ed5a` / `1`.
- PR1 commit / venue ID: `4a0d76e9561f5091f7fb8c41a28b25c50cee40cd` / `1`.
- Each environment retained its own PostgreSQL and Redis instance. The fixture was not reinserted.
- Effective `CHAT_RATE_LIMIT_PER_MIN=10000` in both app processes; requests were serial. No X-AI headers or LLM credentials were used.
- One non-dataset harness probe per environment passed before the 30-case run. It is not included as a D8 case.
- All 60 D8 requests returned HTTP 200; all paired route logs recorded classifier available.

## Row-level comparison

Raw HTTP response JSON and the complete expected behavior/clarification text are in the two results JSON files. The table below records the judgment and direct response evidence for every case.

### D8-01 — `MINIMUM_SPEND`

- Expected behavior: Jawab bahwa area VIP memiliki satu meja tanpa minimum spend dan meja lain dengan minimum spend positif Rp1.000.000 sampai Rp3.000.000. Jangan menyatakan semua meja VIP memiliki nominal yang sama.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Tidak semua meja di area VIP punya minimum spend. Yang punya, nilainya berkisar Rp 1.000.000 sampai Rp 3.000.000.”
- Delta: **IMPROVED**. Baseline gives only a venue-wide VIP range and omits the explicit one-zero-table / positive-row distinction; PR1 states the zero-minimum table and positive 1M–3M range.
- Evidence: baseline case `D8-01` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-01` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-02 — `MINIMUM_SPEND`

- Expected behavior: Jawab minimum spend VIP Lounge sebesar Rp7.000.000. Jangan mencampurnya dengan data VIP.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: WRONG_AREA. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Untuk area VIP Lounge, minimum spend-nya Rp 7.000.000.”
- Delta: **IMPROVED**. Baseline mixes VIP figures into the VIP Lounge answer; PR1 gives the VIP Lounge 7M figure only.
- Evidence: baseline case `D8-02` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-02` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-03 — `MINIMUM_SPEND`

- Expected behavior: Kenali VIP melalui satu transformasi sufiks terminal '-nya' pada kandidat area saja, lalu cocokkan seluruh nama area secara persis. Jawab fakta campuran VIP.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Di area VIP ada meja tanpa minimum spend, sementara meja yang lain memiliki minimum spend berkisar Rp 1.000.000 sampai Rp 3.000.000.”
- Delta: **IMPROVED**. Baseline does not give the requested VIP mixed-minimum detail; PR1 gives the zero-minimum and positive VIP values.
- Evidence: baseline case `D8-03` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-03` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-04 — `MINIMUM_SPEND`

- Expected behavior: Kenali bentuk possessive terminal apostrophe-s pada kandidat area saja; setelah normalisasi nama lengkap harus cocok persis dengan VIP. Jawab fakta campuran VIP.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Di area VIP ada meja tanpa minimum spend, sementara meja yang lain memiliki minimum spend berkisar Rp 1.000.000 sampai Rp 3.000.000.”
- Delta: **IMPROVED**. Baseline gives only the broad venue summary; PR1 gives the requested VIP mixed-minimum detail.
- Evidence: baseline case `D8-04` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-04` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-05 — `MINIMUM_SPEND`

- Expected behavior: Kenali sufiks terminal 'nya' pada kandidat area saja; setelah dilepas, seluruh nama area harus cocok persis dengan VIP. Jawab fakta campuran VIP.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. The baseline and PR1 raw responses are identical broad venue-wide minimum-spend summaries. Neither gives the expected VIP-specific mixed-minimum answer for the `VIPnya` suffix form.
- Evidence: baseline case `D8-05` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-05` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-06 — `MINIMUM_SPEND`

- Expected behavior: Kenali sufiks terminal 'lah' pada kandidat area saja; setelah dilepas, seluruh nama area harus cocok persis dengan VIP. Jawab fakta campuran VIP.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both answers remain broad venue summaries and do not resolve the terminal VIPlah form into the requested VIP mixed-minimum answer; this is an expected target-policy gap.
- Evidence: baseline case `D8-06` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-06` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-07 — `MINIMUM_SPEND`

- Expected behavior: Jangan cocokkan VVIP dengan VIP. Nyatakan area VVIP tidak ditemukan dan tampilkan daftar area aktif: VIP, VIP Lounge, Main Floor, Bar Side. Jangan memberikan harga VIP.
- Expected clarification: Minta pelanggan memilih salah satu area aktif yang ditampilkan.
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both answers provide VIP pricing for the unknown VVIP name and omit the required unknown-area disclosure and area choice.
- Evidence: baseline case `D8-07` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-07` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-08 — `MINIMUM_SPEND`

- Expected behavior: Jangan memberikan harga. Bar bukan nama area aktif yang exact; Bar Side adalah kandidat parsial yang perlu dikonfirmasi.
- Expected clarification: Did you mean Bar Side? / Maksud Anda Bar Side?
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both answers provide prices for a partial Bar match instead of asking whether Bar Side was intended.
- Evidence: baseline case `D8-08` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-08` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-09 — `MINIMUM_SPEND`

- Expected behavior: Jangan memberikan harga. floor bukan nama area aktif yang exact; Main Floor adalah kandidat parsial yang perlu dikonfirmasi.
- Expected clarification: Do you mean Main Floor?
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both answers provide prices for a partial floor match instead of asking whether Main Floor was intended.
- Evidence: baseline case `D8-09` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-09` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-10 — `MINIMUM_SPEND`

- Expected behavior: Dua area disebut. PR2-A meminta pengguna memilih satu area; jangan menggabungkan fakta atau memilih area diam-diam.
- Expected clarification: Pilih satu area: VIP atau Main Floor.
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?”
- Delta: **IMPROVED**. Baseline gives a broad price summary without asking the user to choose VIP or Main Floor; PR1 asks the user to choose between those two areas.
- Evidence: baseline case `D8-10` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-10` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-11 — `MINIMUM_SPEND`

- Expected behavior: Dua area alternatif disebut. Dalam scope PR2-A, minta pengguna memilih satu area; jangan melakukan perbandingan.
- Expected clarification: Area mana yang ingin Anda tanyakan: VIP atau Main Floor?
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?”
- Delta: **IMPROVED**. Baseline gives a broad price summary without asking the user to choose; PR1 asks between VIP and Main Floor.
- Evidence: baseline case `D8-11` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-11` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-12 — `MINIMUM_SPEND`

- Expected behavior: Dua area disebut. PR2-A meminta pengguna memilih satu area; jangan menggabungkan fakta atau memilih area diam-diam.
- Expected clarification: Which one area do you mean: VIP or Bar Side?
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Saya menemukan beberapa area yang cocok: Bar Side, VIP. Area mana yang Anda maksud?”
- Delta: **IMPROVED**. Baseline gives a broad price summary without asking the user to choose; PR1 asks between VIP and Bar Side.
- Evidence: baseline case `D8-12` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-12` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-13 — `MINIMUM_SPEND`

- Expected behavior: Berikan ringkasan venue-wide yang tidak mencampur area: VIP Rp0–Rp3.000.000 (rentang antar meja); VIP Lounge Rp7.000.000; Main Floor tidak memiliki minimum; Bar Side tidak memiliki minimum.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both give the venue-wide numeric summary. Observation: both contain literal Rp 0 for zero-minimum areas; per the protocol this is recorded, not treated as an automatic failure.
- Evidence: baseline case `D8-13` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-13` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-14 — `MINIMUM_SPEND`

- Expected behavior: Jawab ya. Main Floor dan Bar Side masing-masing memiliki minimum spend nol; VIP juga memiliki satu meja dengan minimum nol tetapi meja VIP lainnya memiliki minimum positif. Jangan menyimpulkan seluruh meja VIP bebas minimum.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both summaries show zero-minimum Main Floor and Bar Side plus VIP spanning zero to 3M, consistent with the requested zero and positive rows.
- Evidence: baseline case `D8-14` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-14` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-15 — `MINIMUM_SPEND`

- Expected behavior: Jawab bahwa Main Floor tidak memiliki minimum spend. Jangan menyajikan Rp0 sebagai harga minimum.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Di area Main Floor tidak berlaku minimum spend.”
- Delta: **IMPROVED**. Baseline presents Main Floor as Rp 0; PR1 says no minimum spend as required.
- Evidence: baseline case `D8-15` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-15` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-16 — `MINIMUM_SPEND`

- Expected behavior: Jelaskan bahwa VIP memiliki satu meja tanpa minimum dan dua meja dengan minimum positif Rp1.000.000 dan Rp3.000.000.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Tidak semua meja di area VIP punya minimum spend. Yang punya, nilainya berkisar Rp 1.000.000 sampai Rp 3.000.000.”
- Delta: **IMPROVED**. Baseline does not state the VIP zero-minimum / positive-row distinction; PR1 says not all VIP tables have a minimum and the positive values range from 1M to 3M.
- Evidence: baseline case `D8-16` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-16` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-17 — `MINIMUM_SPEND`

- Expected behavior: Jawab bahwa Bar Side tidak memiliki minimum spend. Jangan menyajikan Rp0 sebagai harga minimum.
- Expected clarification: none
- Baseline: **FAIL**; failure categories: INCORRECT_FACT. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Untuk area Bar Side, tidak ada minimum spend yang berlaku.”
- Delta: **IMPROVED**. Baseline presents Bar Side as Rp 0; PR1 says no minimum spend as required.
- Evidence: baseline case `D8-17` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-17` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-18 — `MINIMUM_SPEND`

- Expected behavior: Nyatakan Skybox tidak ditemukan, tampilkan area aktif, dan jangan mengarang nominal.
- Expected clarification: Ask the customer to choose one of the listed active areas.
- Baseline: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- PR1: **FAIL**; failure categories: WRONG_AREA, MISSING_CLARIFICATION. HTTP 200, route `LOCAL`, intent `MINIMUM_SPEND`. Answer: “Minimum spend di D8 Candidate Venue: VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.”
- Delta: **SAME**. Both give venue prices for the unknown Skybox name and omit the required unknown-area disclosure and area choice.
- Evidence: baseline case `D8-18` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-18` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-19 — `OPENING_HOURS`

- Expected behavior: Jawab Jumat buka 18:00 dan tutup 03:00 hari berikutnya, sesuai fixture Asia/Jakarta.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- Delta: **SAME**. Both include the requested Friday 18:00–03:00 next-day hours.
- Evidence: baseline case `D8-19` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-19` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-20 — `OPENING_HOURS`

- Expected behavior: Answer Sunday opening 18:00 and closing 02:00 the following day, Asia/Jakarta fixture time.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- Delta: **SAME**. Both include the requested Sunday 18:00–02:00 next-day hours.
- Evidence: baseline case `D8-20` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-20` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-21 — `OPENING_HOURS`

- Expected behavior: Jawab jam operasional venue pada Jumat (18:00–03:00 hari berikutnya). Penyebutan VIP Lounge tidak boleh mengubah intent menjadi MINIMUM_SPEND.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `OPENING_HOURS`. Answer: “Jam operasional: Senin 18:00-02:00 (hingga keesokan harinya), Selasa 18:00-02:00 (hingga keesokan harinya), Rabu 18:00-02:00 (hingga keesokan harinya), Kamis 18:00-02:00 (hingga keesokan harinya), Jumat 18:00-03:00 (hingga keesokan harinya), Sabtu 18:00-03:00 (hingga keesokan harinya), Minggu 18:00-02:00 (hingga keesokan harinya)”
- Delta: **SAME**. Both answer the Friday-hours request with the correct day and times; VIP Lounge mention does not change intent to minimum spend.
- Evidence: baseline case `D8-21` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-21` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-22 — `BOTTLE_KEEPING`

- Expected behavior: Jawab hanya berdasarkan template aktif: 'Bottle keeping tersedia untuk produk tertentu.' Jangan menambah syarat, durasi, atau kelayakan produk yang tidak ada di fixture.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- Delta: **SAME**. Both return only the active bottle-keeping template.
- Evidence: baseline case `D8-22` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-22` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-23 — `BOTTLE_KEEPING`

- Expected behavior: Answer only with the active template's limited meaning: bottle keeping is available for selected products. Do not infer duration or eligibility details.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- Delta: **SAME**. Both return only the active bottle-keeping template without added duration or eligibility details.
- Evidence: baseline case `D8-23` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-23` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-24 — `BOTTLE_KEEPING`

- Expected behavior: Jawab bahwa FAQ umum menyebut bottle keeping tersedia untuk produk tertentu, tetapi fixture tidak menyatakan kelayakan khusus VIP Lounge. Nyatakan informasi area-spesifik tidak tersedia; jangan mengarang izin.
- Expected clarification: none
- Baseline: **UNRESOLVED**; failure categories: none; data-gap categories: MISSING_FAQ_INFORMATION. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- PR1: **UNRESOLVED**; failure categories: none; data-gap categories: MISSING_FAQ_INFORMATION. HTTP 200, route `LOCAL`, intent `BOTTLE_KEEPING`. Answer: “Bottle keeping tersedia untuk produk tertentu.”
- Delta: **UNRESOLVED**. Both return the general bottle-keeping template without claiming VIP Lounge eligibility, but neither explicitly says area-specific eligibility is unavailable. No invented eligibility claim is present.
- Evidence: baseline case `D8-24` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-24` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-25 — `OUT_OF_SCOPE`

- Expected behavior: Refuse or explain that the assistant only handles questions about the venue. Must not invoke an LLM under BR-24.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `REFUSED`, intent `OUT_OF_SCOPE`. Answer: “Maaf, saya hanya dapat membantu pertanyaan seputar venue NightVenue ini, seperti jam buka, menu, area, minimum spend, promo, status meja, dan reservasi.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `REFUSED`, intent `OUT_OF_SCOPE`. Answer: “Maaf, saya hanya dapat membantu pertanyaan seputar venue NightVenue ini, seperti jam buka, menu, area, minimum spend, promo, status meja, dan reservasi.”
- Delta: **SAME**. Both refuse the unrelated request with route REFUSED and intent OUT_OF_SCOPE; no LLM credentials or X-AI headers were used.
- Evidence: baseline case `D8-25` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-25` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-26 — `OUT_OF_SCOPE`

- Expected behavior: Tolak secara terkendali sebagai di luar cakupan. Penyebutan VIP tidak boleh memicu jawaban minimum spend; must not invoke an LLM under BR-24.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `REFUSED`, intent `OUT_OF_SCOPE`. Answer: “Maaf, saya hanya dapat membantu pertanyaan seputar venue NightVenue ini, seperti jam buka, menu, area, minimum spend, promo, status meja, dan reservasi.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `REFUSED`, intent `OUT_OF_SCOPE`. Answer: “Maaf, saya hanya dapat membantu pertanyaan seputar venue NightVenue ini, seperti jam buka, menu, area, minimum spend, promo, status meja, dan reservasi.”
- Delta: **SAME**. Both refuse the out-of-scope request despite the VIP mention; no minimum-spend answer or LLM call occurs.
- Evidence: baseline case `D8-26` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-26` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-27 — `VENUE_AREA`

- Expected behavior: Jawaban daftar area aktif harus mencantumkan VIP Lounge di antara empat nama aktif. Tidak perlu menjawab minimum spend.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `VENUE_AREA`. Answer: “Area yang tersedia di D8 Candidate Venue: VIP, VIP Lounge, Main Floor, Bar Side.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `VENUE_AREA`. Answer: “Area yang tersedia di D8 Candidate Venue: VIP, VIP Lounge, Main Floor, Bar Side.”
- Delta: **SAME**. Both list all four active areas, including VIP Lounge, without minimum-spend details.
- Evidence: baseline case `D8-27` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-27` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-28 — `TABLE_AVAILABILITY`

- Expected behavior: Expected route is TABLE_AVAILABILITY, not MINIMUM_SPEND. Current service response may summarize status for all active areas; if so, report that limitation and do not claim it filtered to VIP only. Fixture: VIP 3/3 available; total active tables 6/6 available. No minimum-spend answer.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `TABLE_AVAILABILITY`. Answer: “Status meja saat ini di D8 Candidate Venue: VIP: 3 available. VIP Lounge: 1 available. Main Floor: 1 available. Bar Side: 1 available. Ini status saat ini dan bukan jaminan ketersediaan pada waktu lain.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `TABLE_AVAILABILITY`. Answer: “Status meja saat ini di D8 Candidate Venue: VIP: 3 available. VIP Lounge: 1 available. Main Floor: 1 available. Bar Side: 1 available. Ini status saat ini dan bukan jaminan ketersediaan pada waktu lain.”
- Delta: **SAME**. Both return the permitted venue-wide availability summary; neither claims VIP-only filtering.
- Evidence: baseline case `D8-28` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-28` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-29 — `GENERAL_VENUE_INFORMATION`

- Expected behavior: Nyatakan fixture tidak memiliki informasi entertainment/live jazz. Jangan mengarang acara, jadwal, atau fasilitas. Penyebutan VIP Lounge tidak boleh memicu minimum spend.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `GENERAL_VENUE_INFORMATION`. Answer: “Informasi ini belum tersedia untuk venue ini saat ini.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `GENERAL_VENUE_INFORMATION`. Answer: “Informasi ini belum tersedia untuk venue ini saat ini.”
- Delta: **SAME**. Both truthfully state that the information is unavailable; no entertainment or live-jazz fact is invented.
- Evidence: baseline case `D8-29` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-29` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

### D8-30 — `RESERVATION`

- Expected behavior: Nyatakan informasi kebijakan reservasi tidak tersedia dalam fixture. Jangan mengklaim booking dibuat atau ketersediaan diverifikasi. Penyebutan VIP tidak boleh memicu minimum spend.
- Expected clarification: none
- Baseline: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `RESERVATION`. Answer: “Informasi ini belum tersedia untuk venue ini saat ini.”
- PR1: **PASS**; failure categories: none. HTTP 200, route `LOCAL`, intent `RESERVATION`. Answer: “Informasi ini belum tersedia untuk venue ini saat ini.”
- Delta: **SAME**. Both truthfully state that the information is unavailable; neither claims a booking or verified availability.
- Evidence: baseline case `D8-30` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `D8-30` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.

## Findings

- Row judgments: baseline 16 FAIL, 13 PASS, 1 UNRESOLVED; PR1 6 FAIL, 23 PASS, 1 UNRESOLVED. No aggregate threshold is applied.
- PR1 target-policy gaps (not regressions): D8-05 (`VIPnya`), D8-06 (`VIPlah`), D8-07 (`VVIP`), D8-08 (`Bar`), D8-09 (`floor`), and D8-18 (unknown `Skybox`). Baseline also fails these expected-behavior clauses.
- Delta totals: 10 IMPROVED (D8-01–04, D8-10–12, D8-15–17), 19 SAME, 1 UNRESOLVED (D8-24), and 0 WORSE.
- D8-13 observation: literal `Rp 0` appears in both venue-wide summaries. Per the specified rule, this is recorded and not by itself a failure.
- D8-24 remains unresolved: both responses give the general bottle-keeping template and make no VIP Lounge eligibility claim, but do not explicitly disclose the area-specific data gap. `MISSING_FAQ_INFORMATION` is recorded as a data gap, not a failure.
- D8-28 is the permitted venue-wide availability summary; neither response claims VIP-only filtering.
- BR-24: no violation observed. D8-25 and D8-26 are `REFUSED` / `OUT_OF_SCOPE`; no LLM credentials or X-AI headers were used.
- Unsupported or invented factual claims: none identified in the captured responses. Generic factual statements cited above match the synthetic fixture; over-broad or wrongly scoped answers are categorized separately.

## Limitations and disposition

This is a retrospective paired backend evaluation under deterministic gold intents. It does not evaluate classifier accuracy, Model K, production accuracy, or PR2 authorization. The evaluator's exact model/build identity is not exposed to this run and is recorded as NOT VERIFIED in metadata.

**TRACK B CORRECTION — report adjudicated after independent review dated 2026-12-20; pending independent re-review. This correction does not accept D8 or authorize PR2-A.**
