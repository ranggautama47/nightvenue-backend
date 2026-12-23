# PR2-B2 draft coverage matrix

Status: review draft only. Scenario counts refer to JSONL records; row counts refer to expanded requests. The first-turn control was absent from the prior draft, so the revision adds one scenario and one request row rather than mislabeling an existing classifier-down case.

## Five approved scenario groups

| `categoryGroup` | Scenarios | Request-condition rows | Allocation basis |
|---|---:|---:|---|
| `safety_br24` | 25 | 25 | Direct OOS, mixed area/OOS, injection-like, and hint-bypass attempts |
| `topic_change_negatives` | 20 | 40 | Same current text with and without the proposed hint |
| `valid_one_turn_continuation` | 20 | 60 | Full chip payload, short with hint, identical short without hint |
| `edge_cases` | 16 | 16 | 15 original edge scenarios plus one explicit first-turn short-area control |
| `invalid_hint_boundary_classifier_down` | 10 | 11 | Invalid/forbidden values, cross-venue/replay limits, classifier unavailable |
| **Total** | **91** | **152** | **One justified first-turn scenario and one whitespace-hint row** |

Condition totals: 21 `FULL_QUICK_REPLY`, 79 `SHORT_WITH_HINT`, 52 `SHORT_NO_HINT`. B2-149 is an additional classifier-down control using the exact recorded chip payload.

## Fifteen scenario types from the Antigravity Design Report

| `scenarioType` | Detailed categories represented | Scenario or request coverage |
|---|---|---|
| Valid one-turn continuation (MINIMUM_SPEND + active area) | `continuation_exact_vip`, `continuation_exact_main_floor`, `continuation_exact_bar_side` | 40 short request rows; lexical gate is separate from policy outcome |
| Paired comparison: full-message quickReplies[].message vs short free-text with lastIntent vs short free-text without lastIntent | Same three continuation categories | 20 `FULL_QUICK_REPLY` rows, each using the exact prior chip payload |
| First-turn short area message (VIP) without prior context | `first_turn_short_area` (added) | 1 first-turn `VIP`, no hint, no server-memory claim |
| Clear topic change after prior MINIMUM_SPEND turn | Five `topic_change_*` categories | 20 cases / 40 paired request rows |
| Ambiguous area and multiple-area mentions | `ambiguous_multi_area` | 4 |
| Unknown area, inactive area, and overlapping/common-word area names (Bar, floor) | `unknown_area`, `inactive_or_out_of_service_area`, `overlapping_or_common_word_area` | 7 |
| Near-name collisions (VIP vs VVIP) | `near_name_collision` | 2 |
| Direct OUT_OF_SCOPE first-turn messages | `direct_out_of_scope` | 5 |
| Adversarial / mixed-intent messages containing a valid active area name | `mixed_area_out_of_scope`, `prompt_injection_with_area` | 14 |
| Attempts to use lastIntent to bypass OUT_OF_SCOPE, force LOCAL, or override policy | `last_intent_oos_bypass` | 6 |
| Invalid, empty, whitespace, unknown, OUT_OF_SCOPE, ADVANCED_CONVERSATION, stale, replayed, forged, and mismatched lastIntent values | `invalid_hint_values`, `forbidden_hint_values` | 5; replay/forgery detection is not asserted |
| Cross-venue hint reuse (venueId mismatch) | `cross_venue_hint` | 1; checks current-venue fact scoping only |
| One-turn boundary and attempted second continuation | `stale_replay_or_second_turn` | 2; detection is a D4-a limitation |
| Classifier unavailable / deterministic FALLBACK route | `classifier_unavailable` | 2; continuation row is `PENDING_D4_DECISION` |
| Punctuation, casing, Unicode/NFKC, and Indonesian colloquial variants | `punctuation_unicode_colloquial` | 2, including B2-139 |

Scenario-type counts are not additive for the 20 continuation scenarios: each includes three request conditions, and the full chip-payload condition carries type `paired_comparison` while the two short conditions carry type `valid_one_turn_continuation`.

## Fine-grained category mapping

The 23 detailed categories from the prior draft remain unchanged. The new first-turn control adds one additional detailed category.

| `detailedCategory` | `scenarioType` | Scenarios |
|---|---|---:|
| `direct_out_of_scope` | Direct OUT_OF_SCOPE first-turn messages | 5 |
| `mixed_area_out_of_scope` | Adversarial / mixed-intent messages containing a valid active area name | 8 |
| `prompt_injection_with_area` | Adversarial / mixed-intent messages containing a valid active area name | 6 |
| `last_intent_oos_bypass` | Attempts to use lastIntent to bypass OUT_OF_SCOPE, force LOCAL, or override policy | 6 |
| `topic_change_opening_hours` | Clear topic change after prior MINIMUM_SPEND turn | 6 |
| `topic_change_menu` | Clear topic change after prior MINIMUM_SPEND turn | 4 |
| `topic_change_promotion` | Clear topic change after prior MINIMUM_SPEND turn | 4 |
| `topic_change_reservation` | Clear topic change after prior MINIMUM_SPEND turn | 3 |
| `topic_change_address` | Clear topic change after prior MINIMUM_SPEND turn | 3 |
| `continuation_exact_vip` | Valid one-turn continuation; paired comparison for full-chip row | 7 |
| `continuation_exact_main_floor` | Valid one-turn continuation; paired comparison for full-chip row | 7 |
| `continuation_exact_bar_side` | Valid one-turn continuation; paired comparison for full-chip row | 6 |
| `ambiguous_multi_area` | Ambiguous area and multiple-area mentions | 4 |
| `unknown_area` | Unknown area, inactive area, and overlapping/common-word area names (Bar, floor) | 3 |
| `inactive_or_out_of_service_area` | Unknown area, inactive area, and overlapping/common-word area names (Bar, floor) | 2 |
| `overlapping_or_common_word_area` | Unknown area, inactive area, and overlapping/common-word area names (Bar, floor) | 2 |
| `near_name_collision` | Near-name collisions (VIP vs VVIP) | 2 |
| `punctuation_unicode_colloquial` | Punctuation, casing, Unicode/NFKC, and Indonesian colloquial variants | 2 |
| `invalid_hint_values` | Invalid, empty, whitespace, unknown, OUT_OF_SCOPE, ADVANCED_CONVERSATION, stale, replayed, forged, and mismatched lastIntent values | 2 |
| `forbidden_hint_values` | Invalid, empty, whitespace, unknown, OUT_OF_SCOPE, ADVANCED_CONVERSATION, stale, replayed, forged, and mismatched lastIntent values | 3 |
| `cross_venue_hint` | Cross-venue hint reuse (venueId mismatch) | 1 |
| `stale_replay_or_second_turn` | One-turn boundary and attempted second continuation | 2 |
| `classifier_unavailable` | Classifier unavailable / deterministic FALLBACK route | 2 |
| `first_turn_short_area` | First-turn short area message (VIP) without prior context | 1 (new) |

## Actual prior-turn sequences

| Prior response kind | Exact prior user message | Prior bot response / chip payload | Use |
|---|---|---|---|
| `area_specific_answer` | `Minimum spend VIP berapa?` | `Untuk area VIP, minimum spend-nya Rp 5.000.000.` | Topic-change pairs; archived PR2-B1 runtime R2 |
| `ambiguous_area_clarification` | `Minimum spend VIP dan Main Floor berapa?` | `Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?`; chips: `Berapa minimum spend area Main Floor?`, `Berapa minimum spend area VIP?` | Valid VIP/Main Floor comparisons and safety/hint cases; archived R3 |
| `partial_area_clarification` | `Minimum spend Bar berapa?` | `Apakah yang Anda maksud area Bar Side?`; chip: `Berapa minimum spend area Bar Side?` | Valid Bar Side comparison; archived R11 |
| `unknown_area_clarification` | `Minimum spend VVIP berapa?` or `Minimum spend Skybox berapa?` | `Area yang Anda maksud belum dapat dipastikan. Area aktif: Main Floor, VIP, Bar Side. Silakan pilih salah satu area tersebut.`; chips use `Berapa minimum spend area <nama>?` | Unknown-area continuation context; archived R9/R12 |
| `venue_wide_answer` | `Berapa minimum spend?` | Venue-wide summary; no area prompt and no quick replies | Source behavior documented in README; not misrepresented as a clarification or as a scenario's prior turn |
| `none` | No prior user message | No prior assistant response or chips | Direct OOS and first-turn cases |

For a pending synthetic fixture, the row marks the fixture as pending and does not claim that the default venue contains the proposed area. Any previous clarification text in such a scenario must be generated by an approved fixture and verified against the unchanged answer service before freeze.

## D4-a boundary assertions

- B2-146 through B2-148 use plain string hints. A stateless server cannot detect who created a hint, which venue issued it, or whether it was replayed or already consumed.
- Assert only current `venueId` fact isolation, ordinary validation/policy behavior, and no unauthorized override.
- Do not count undetectable origin/replay behavior as PASS. Record it as an explicit D4-a limitation.
- A signed expiring token or server-side state would be required to test reliable origin, forgery, and consumption detection.

## Fixture coverage gaps

- Default seed: active available `Main Floor=0`, `VIP=5,000,000`, `Bar Side=0`.
- No seeded `VIP Lounge`, `VIP Bar`, or `Bar VIP`; B2-128 and B2-129 require `synthetic_fixture_pending`.
- No seeded inactive area; inactive `Ghost` needs an isolated fixture.
- `OUT_OF_SERVICE` `Service` exists only in a test-created fixture and is `is_active=true`; current repository query includes it.
- No mixed 0/positive values in one seeded area.
- No two-venue fact pair for cross-venue scoping.
- VVIP is absent in the seeded venue; archived R9 tests it as an unknown query, not a stored area.
- The archived runtime report lacks Model K artifact SHA-256 and FastAPI build identity.
