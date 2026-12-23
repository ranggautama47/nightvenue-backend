# PR2-B2 evaluation dataset draft

**Status:** Owner/PM review draft. Not approved, frozen, or executed.
**Draft ID:** `pr2b2-eval-v1.0.0-draft`
**Branch base:** `26642a201252ed0d0c2d9ff1702ff9c02978fa60`
**Scope:** Design and evaluation preparation only. This dataset remains `DRAFT`, not frozen, not executed, and without approved gold labels. As of 2026-12-24, PR2-B2 implementation is **AUTHORIZED** with conditions and a scoped Phase 11 DoD 4 exception (implementation and merge only via ADR-029); see the 2026-12-24 addendum below. Frontend `lastIntent` sending/consumption remains `UNVERIFIED`.

The dataset separates each scenario from its request-condition rows. Every expanded row repeats the required context and expected-value fields, so the test runner need not infer field values from its parent scenario. See [schema.json](./schema.json) and [coverage-matrix.md](./coverage-matrix.md).

## Counts

Review found that the prior draft lacked a distinct first-turn short-area control and a whitespace-only hint case. The corrected draft adds one scenario and one request row for the first-turn control, plus one request-condition row for whitespace:

| Scenario group | Scenarios | Request-condition rows |
|---|---:|---:|
| Safety / BR-24 | 25 | 25 |
| Topic-change negatives | 20 | 40 |
| Valid one-turn continuation | 20 | 60 |
| Area and language edge cases | 16 | 16 |
| Invalid hint, boundary, and classifier-down controls | 10 | 11 |
| **Total** | **91** | **152** |

Topic-change cases pair `SHORT_WITH_HINT` and `SHORT_NO_HINT`. Valid continuations compare three distinct requests: the full quick-reply payload, short text with the hint, and identical short text without the hint. The new first-turn row is a justified addition; it is not counted as a continuation.

Condition totals: 21 `FULL_QUICK_REPLY`, 79 `SHORT_WITH_HINT`, and 52 `SHORT_NO_HINT`. B2-149 is an additional classifier-down control that sends the exact recorded chip payload.

## Verified behavior and prior-turn records

The draft uses source behavior from `ChatAnswerService`, `ChatAreaMatcher`, `ChatRepository`, `ChatRequest`, and `ChatResponse`, plus the PR2-B1 runtime archive.

- A generic `Berapa minimum spend?` request follows the venue-wide minimum-spend path. It does **not** ask the customer to select an area and does not create quick replies. For the recorded Lantern Quarter seed facts, the source-derived response is: `Minimum spend di Lantern Quarter: Main Floor Rp 0; VIP Rp 5.000.000; Bar Side Rp 0.` The draft does not use this as a fabricated clarification turn.
- An ambiguous area request can return a clarification and one chip per candidate. The archived runtime evidence records `Minimum spend VIP dan Main Floor berapa?` → `Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?`
- A partial match can return a clarification and chip. The archived runtime evidence records `Minimum spend Bar berapa?` → `Apakah yang Anda maksud area Bar Side?`
- An unknown area can return a clarification listing active areas and chips. The archived runtime evidence records `Minimum spend VVIP berapa?` and `Minimum spend Skybox berapa?` without returning the VIP price.
- The actual chip payload is `Berapa minimum spend area <nama>?`. `FULL_QUICK_REPLY` uses that payload. `SHORT_WITH_HINT` uses a separate short text plus the proposed `MINIMUM_SPEND` hint. `SHORT_NO_HINT` uses the same short text with no hint.

Each row records the previous user message, the prior bot response, response kind, and prior chip payloads when a real prior exchange exists. Rows with no prior turn use explicit nulls and `responseKind: none`. Topic-change pairs use the archived area-specific answer from runtime case R2, not an invented clarification. The current service has no `lastIntent` field in `ChatRequest`; no B2 behavior has been implemented or run.

## Continuation eligibility and routing are separate

`expectedContinuationEligible` records only the proposed lexical/context gate: whether the current short text has exactly one active-area match, uses only the candidate narrow filler words, and follows a real clarification exchange in the test context. It does not decide the final intent. The same short message can be lexically eligible in both hint and no-hint comparisons.

`expectedEffectiveIntent` and `expectedPolicyOutcome` separately require the raw classifier label, confidence, supplied hint validation, area match, filler-list approval, classifier availability, and existing confidence-based routing:

1. Record the raw Model K prediction and confidence at execution time. Both fields remain null in this draft.
2. Validate the optional hint under the D2 decision (provisional at draft time; Owner approved 2026-12-24: `MINIMUM_SPEND` only).
3. Apply lexical/context eligibility under the D4 decision (provisional at draft time; Owner approved 2026-12-24: exactly one active area in the current venue and narrow filler whitelist).
4. Preserve the existing raw-intent routing policy unless written D2–D5 decisions authorize a continuation override.
5. Under approved D3 (2026-12-24), override applies only on the `LOCAL` path with raw intent `VENUE_AREA`, valid `MINIMUM_SPEND` hint, and D4 conditions met. Never override `OUT_OF_SCOPE`, `ADVANCED_CONVERSATION`, below-theta, or classifier-down paths.
6. When the classifier is unavailable, do not invent an intent or apply a continuation override. At draft time this was labeled `PENDING_D4_DECISION` (historical); under the 2026-12-24 decision, classifier-down paths must not be overridden—retain deterministic fallback or existing fail-closed behavior.

No draft row predicts a Model K label, confidence, route, or answer from a live classifier run. Gold labels remain pending Owner/PM approval.

## Stateless D4-a limitation

A plain `lastIntent` value cannot prove conversation provenance, prevent forgery, show whether a hint was replayed or consumed, or establish that the hint came from another venue. Cases B2-146 through B2-148 must not claim that the server detected cross-venue origin, replay, forgery, or a second use.

The evaluation can check that an answer uses only facts belonging to the current request's `venueId`, and that an invalid or unsupported hint does not create an unauthorized override. Detecting provenance or consumption requires a signed, expiring token or server-side state. The current stateless proposal does not include either mechanism. Mark these behaviors as a D4-a limitation, not a passing result.

## Fixture grounding and gaps

The development seed creates 12 active, `AVAILABLE` tables: four `Main Floor` with minimum spend 0, four `VIP` with 5,000,000, and four `Bar Side` with 0. The archived PR2-B1 runtime report identifies the venue as Lantern Quarter and confirms these area facts. `ChatRepository.findActivePublicTables` scopes by the current venue ID and selects `is_active=true`; `OUT_OF_SERVICE` status alone does not remove a table from the query.

The draft leaves these fixtures pending:

- B2-128 and B2-129 use synthetic area names. `VIP Lounge`, `VIP Bar`, and `Bar VIP` do not exist in the default seed.
- Inactive `Ghost` and `OUT_OF_SERVICE` `Service` require isolated rows. The integration test has examples, but they are not stable seeded data. `Service` is active in the repository sense (`is_active=true`) despite its status; whether D4 permits it remains unresolved.
- A mixed zero/positive-spend area, an inactive area, overlapping names, and two venues with different facts need explicit evaluation fixture setup.
- The default venue does not contain VVIP, VIP Lounge, VIP Bar, Bar VIP, Ghost, or Service. The PR2-B1 report tested VVIP as an unknown query, not as a stored area.
- The archived runtime report records model version `chat-modelk-lr-d98a37b805f0f770` and Python 3.12.9, but not the Model K artifact SHA-256 or FastAPI build identity. Do not infer these from the model version.
- The archived run did not verify BR-24 with a BYOK key. Frontend quick-reply rendering also remains unverified.
- The seed/test fixtures do not supply Model K gold labels. Owner and PM must approve independent labels and fixture recipes before any freeze.

## Taxonomy and schema

The `categoryGroup` field uses the five approved allocation groups. `scenarioType` uses the 15 types from the Antigravity design report. `detailedCategory` preserves all 23 fine-grained categories in the previous draft and adds `first_turn_short_area` for the newly required control. The mapping appears in [coverage-matrix.md](./coverage-matrix.md).

The JSON Schema uses Draft 2020-12. Each JSONL line is one scenario record with a `scenarioId` and nested `requests`; each request repeats all required row fields. The schema permits `PENDING_D4_DECISION` for continuation eligibility where classifier-down continuation semantics remain unresolved. Raw classifier observations remain null until execution; effective intent may be null when the classifier is unavailable.

## Governance and evaluation gates

- **Historical (at draft time, superseded 2026-12-24):** D2–D5 were provisional/reopened, no B2-specific exception existed, and PR2-B2 implementation was unauthorized. Current status (see 2026-12-24 addendum below): D2–D5 `OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS`; PR2-B2 implementation `AUTHORIZED` with scoped Phase 11 DoD 4 exception (implementation and merge only via ADR-029).
- Phase 11 remains `IN PROGRESS`; DoD 4 remains `OPEN`.
- PR3 remains `NOT AUTHORIZED`.
- Frontend `quickReplies`/`lastIntent` consumption remains `UNVERIFIED`.
- Keep this draft separate from Model K training, validation, tuning, and heldout data. Do not use results to retrain Model K or retune theta.
- Obtain written Owner/PM approval, independent label review, approved fixture recipes, and exact model/runtime identity before freezing any dataset.
- Require zero BR-24, wrong-area-price, invalid/forbidden-hint, or unintended-LLM violations. Report topic-change false continuations and correct continuation outcomes separately. Paired rows are not independent samples.
- This draft has no manifest, checksum, or runtime results. It does not establish production error rates or Model K generalization.

No application source, Model K, theta, BR-24, or database schema changed. No Maven tests, builds, Docker rebuilds, endpoint probes, commits, or pushes were run.

## Addendum (2026-12-23)

The original sentence above ("No Maven tests, builds, Docker rebuilds, endpoint probes, commits, or pushes were run.") was true at drafting time only. Later: 20 baseline probes (agent-reported in [`BASELINE.md`](./BASELINE.md) and [`baseline-results.jsonl`](./baseline-results.jsonl)) and one local smoke test in Compose project `nvsmoke` with a Docker build (Owner-run, `-DskipTests`, not test evidence, not public, does not close DoD 4). `nvsmoke` cleanup (2026-12-24, Owner-provided terminal output): four `nvsmoke` service containers removed, `nvsmoke_default` network removed, `nvsmoke_postgres_data` volume removed, and default Compose services were started again. No separate Docker volume inventory was performed.

- D2–D5: `PM RECOMMENDED (2026-12-23) - PENDING OWNER APPROVAL`
- PR2-B2 implementation: `NOT AUTHORIZED`
- PR2-B2 DoD 4 exception: `NOT GRANTED`
- Phase 11: `IN PROGRESS`, DoD 4 `OPEN`
- Frontend `quickReplies`/`lastIntent` consumption: `UNVERIFIED`

## Addendum (2026-12-24)

Superseding the 2026-12-23 authorization status above (preserved as history):

- D2–D5: `OWNER APPROVED (2026-12-24); PM verdict GO WITH CONDITIONS`
- PR2-B2 implementation: `AUTHORIZED` (scoped Phase 11 DoD 4 exception granted for PR2-B2 implementation and merge only via ADR-029)
- Phase 11: `IN PROGRESS`, DoD 4 `OPEN`
- PR3: `NOT AUTHORIZED`
- Frontend `quickReplies`/`lastIntent` consumption: `UNVERIFIED`
