-- =============================================================================
-- NightVenue Phase 10.5: C1 data dictionary, C2 Evidence D queries
-- QUERY SPECIFICATION, NOT EVIDENCE. It contains no measurement.
-- =============================================================================
-- Target: PostgreSQL (project tests run postgres:17.4-alpine).
-- STATUS: NOT EXECUTED against the NightVenue application database.
--         No application data was read, and no result here is application evidence.
--
-- AUTHORING VALIDATION (AGENT-REPORTED, NOT INDEPENDENTLY VERIFIED; synthetic only):
--         the agent states all 9 statements were run on a throwaway
--         PostgreSQL 16.2 cluster with hand-built rows. That exercised route counts,
--         P1/P2/P3 buckets, latency statistics, missing/overlapping/unset rate
--         branches, overlap detection, and final 6-dp rounding. It is a syntax and
--         semantics check, not Phase 10.5 telemetry evidence.
--
-- Named parameters (bind them in your SQL client; do not run unbound):
--   :start_ts   timestamptz, inclusive lower bound on chat_route_logs.created_at
--   :end_ts     timestamptz, exclusive upper bound on chat_route_logs.created_at
--   :venue_id   bigint, or NULL to include every venue
--
-- psql example (values include their own quotes, because the query text uses
-- CAST(:start_ts AS timestamptz) unquoted):
--   psql -v start_ts="'2026-12-01 00:00:00+07'" -v end_ts="'2026-12-02 00:00:00+07'" -v venue_id=NULL -f <this file>
--
-- Populations used throughout:
--   P1 = llm_provider IS NULL
--        No provider attempt is recorded. Known zero provider cost for that request.
--   P2 = llm_provider IS NOT NULL AND (input_tokens IS NULL OR output_tokens IS NULL)
--        Provider attempted, usage unknown. Cost is unknown, never zero.
--   P3 = llm_provider IS NOT NULL AND input_tokens IS NOT NULL AND output_tokens IS NOT NULL
--        Provider attempted, both token counts known. Cost is computable only with a rate.
--
-- `llm_ms` is total_llm_path_latency_ms: context building plus all fallback attempts.
-- It is NOT per-provider-call latency.
--
-- `route = 'LLM'` counts validated successful answers. It is not the provider-attempt
-- count. A rejected answer or a failed attempt can stay ADVANCED_AI_REQUIRED while
-- llm_provider is set. Not every ADVANCED_AI_REQUIRED row is confirmed LLM demand.

-- =============================================================================
-- C1. Data dictionary: chat_route_logs
-- =============================================================================
-- Source of truth: V13__chat_schema.sql and V14__chat_route_logs_telemetry.sql.
-- This block is a reading aid, not a migration and not a second schema.
--
-- Column               Type            Null  Meaning and caveat
-- -------------------  --------------  ----  -----------------------------------
-- id                   bigint          no    Identity primary key. Surrogate only.
-- venue_id             bigint          yes   Venue the request targeted. FK to
--                                              venues(id) ON DELETE SET NULL, so
--                                              historical rows can lose venue
--                                              attribution after a venue delete.
-- route                varchar(25)     no    FINAL route after validation and
--                                              provider outcome. One of LOCAL,
--                                              FALLBACK, LLM, REFUSED,
--                                              ADVANCED_AI_REQUIRED. Not the
--                                              initial routing decision.
-- intent               varchar(40)     yes   Predicted ChatIntent name. NULL when
--                                              the classifier was unavailable.
-- confidence           numeric(5,4)    yes   Classifier confidence. NULL when the
--                                              classifier was unavailable. No
--                                              range CHECK exists in V13.
-- ml_available         boolean         no    Whether the classifier returned a
--                                              classification for this request.
-- classifier_ms        integer         yes   Elapsed classifier call time in ms.
--                                              Recorded even when classification
--                                              failed (ml_available = false), so
--                                              non-NULL does not imply success.
-- llm_provider         varchar(10)     yes   Provider attempted / requested:
--                                              GEMINI or GROQ (CHECK). NULL means
--                                              no provider attempt is recorded.
--                                              On failure this is the requested
--                                              provider, not a winning provider.
-- llm_ms               integer         yes   total_llm_path_latency_ms: context
--                                              building plus all fallback attempts
--                                              in one request. NULL when no
--                                              provider attempt occurred. NOT
--                                              per-call latency, NOT classifier
--                                              time, NOT end-to-end time.
-- input_tokens         integer         yes   Provider-reported input usage on a
--                                              successful response. NULL when not
--                                              attempted, failed, or usage absent.
-- output_tokens        integer         yes   Provider-reported output usage on a
--                                              successful response. Gemini value
--                                              already includes thoughtsTokenCount;
--                                              Groq value is completion_tokens.
--                                              Never add reasoning tokens again.
-- estimated_cost_usd   numeric(12,6)   yes   App-side estimate at write time, only
--                                              when a matching in-memory pricing
--                                              entry exists and both token counts
--                                              are present. NULL otherwise. Never
--                                              authoritative; never SUM it.
-- created_at           timestamptz     no    App clock instant at log write, not
--                                              database now(). Defines the window
--                                              used by every query below.
-- llm_model            varchar(80)     yes   Winning model on a successful
--                                              response. NULL on failure, when no
--                                              attempt occurred, and for pre-V14
--                                              rows. CHECK requires a provider
--                                              when a model is present.
-- pricing_version      varchar(40)     yes   Pricing configuration version used for
--                                              estimated_cost_usd. CHECK requires a
--                                              non-NULL cost when a version is
--                                              present. Never set without cost.
--
-- Constraints (V13 + V14):
--   ck_chat_route_logs_route          route IN (LOCAL, FALLBACK, LLM, REFUSED,
--                                             ADVANCED_AI_REQUIRED)
--   ck_chat_route_logs_llm_provider   llm_provider IS NULL OR llm_provider IN
--                                             (GEMINI, GROQ)
--   ck_chat_route_logs_llm_model      llm_model IS NULL OR llm_provider IS NOT NULL
--   ck_chat_route_logs_pricing_version pricing_version IS NULL
--                                             OR estimated_cost_usd IS NOT NULL
--
-- Indexes (V13): ix_chat_route_logs_created_at (created_at),
--                ix_chat_route_logs_route (route).
--
-- What this table does NOT store (and therefore cannot answer):
--   message text, API keys, provider HTTP status, error kind,
--   number of provider attempts, per-attempt latency, prompt version.
--   A single row can hide up to three attempts inside one provider.
--
-- Privacy: no chat content is persisted here (PRD FR-CHAT-10 / privacy rule).

-- =============================================================================
-- Query 1: Route distribution and percentages
-- Population: every chat_route_logs row in the window (and venue, if bound).
-- Limitation: route is the final route after validation and provider outcome.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
route_list(ord, route) AS (
    VALUES
        (1, 'LOCAL'),
        (2, 'FALLBACK'),
        (3, 'LLM'),
        (4, 'REFUSED'),
        (5, 'ADVANCED_AI_REQUIRED')
),
counts AS (
    SELECT route, COUNT(*) AS route_count
    FROM w
    GROUP BY route
),
total AS (
    SELECT COUNT(*) AS total_requests FROM w
)
SELECT
    r.route,
    COALESCE(c.route_count, 0) AS route_count,
    CASE
        WHEN t.total_requests = 0 THEN NULL
        ELSE ROUND(COALESCE(c.route_count, 0)::numeric * 100.0 / t.total_requests, 2)
    END AS route_pct
FROM total t
CROSS JOIN route_list r
LEFT JOIN counts c USING (route)
ORDER BY r.ord;

-- =============================================================================
-- Query 2: Summary of LOCAL, validated LLM answers, provider attempts,
--          and unresolved escalations
-- Population: every chat_route_logs row in the window (and venue, if bound).
-- Limitation: provider_attempts counts rows with llm_provider, not HTTP calls.
--             One row can hide up to three provider attempts (see the protocol).
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
)
SELECT
    COUNT(*) AS total_requests,
    COUNT(*) FILTER (WHERE route = 'LOCAL') AS local_requests,
    COUNT(*) FILTER (WHERE route = 'LLM') AS validated_llm_answers,
    COUNT(*) FILTER (WHERE llm_provider IS NOT NULL) AS provider_attempts,
    COUNT(*) FILTER (WHERE route = 'ADVANCED_AI_REQUIRED' AND llm_provider IS NOT NULL)
        AS advanced_ai_required_with_provider_attempt,
    COUNT(*) FILTER (WHERE route = 'ADVANCED_AI_REQUIRED' AND llm_provider IS NULL)
        AS advanced_ai_required_without_provider_attempt,
    COUNT(*) FILTER (WHERE ml_available = false) AS classifier_unavailable_requests,
    COUNT(*) FILTER (WHERE llm_provider IS NULL AND ml_available = true)
        AS no_provider_attempt_classifier_available
FROM w;

-- =============================================================================
-- Query 3: Provider/model distribution
-- Population: provider-attempt rows only (llm_provider IS NOT NULL).
-- Limitation: llm_model is NULL for pre-V14 rows and for failed outcomes; the NULL
--             group is shown as-is rather than given an invented label.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
)
SELECT
    llm_provider,
    llm_model,
    COUNT(*) AS provider_attempts
FROM w
WHERE llm_provider IS NOT NULL
GROUP BY llm_provider, llm_model
ORDER BY llm_provider, llm_model NULLS LAST;

-- =============================================================================
-- Query 4: P1/P2/P3 counts, grouped by route
-- Population: every chat_route_logs row in the window (and venue, if bound).
-- Limitation: P2 means usage was not recorded. It is not zero usage.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
classified AS (
    SELECT
        route,
        CASE
            WHEN llm_provider IS NULL THEN 'P1_NO_PROVIDER_CALL'
            WHEN input_tokens IS NULL OR output_tokens IS NULL THEN 'P2_ATTEMPT_USAGE_UNKNOWN'
            ELSE 'P3_ATTEMPT_USAGE_KNOWN'
        END AS population
    FROM w
)
SELECT
    population,
    route,
    COUNT(*) AS row_count
FROM classified
GROUP BY population, route
ORDER BY population, route;

-- =============================================================================
-- Query 5: Complete token totals for P3 only
-- Population: P3 rows only (provider attempted and both token counts known).
-- Limitation: unknown-usage (P2) rows are excluded and must be read from Query 4.
--             SUM over no rows returns NULL, never zero.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
p3 AS (
    SELECT *
    FROM w
    WHERE llm_provider IS NOT NULL
      AND input_tokens IS NOT NULL
      AND output_tokens IS NOT NULL
)
SELECT
    COUNT(*) AS p3_requests,
    SUM(input_tokens::bigint) AS total_input_tokens,
    SUM(output_tokens::bigint) AS total_output_tokens,
    SUM(input_tokens::bigint + output_tokens::bigint) AS total_tokens,
    AVG(input_tokens::numeric) AS avg_input_tokens_per_p3_request,
    AVG(output_tokens::numeric) AS avg_output_tokens_per_p3_request
FROM p3;

-- =============================================================================
-- Query 6: LLM latency grouped by P2/P3 AND route
-- Population: provider-attempt rows only (llm_provider IS NOT NULL).
-- Limitation: output column is total_llm_path_latency_ms: context building plus
--             every fallback attempt, not one provider call. LLM route and
--             ADVANCED_AI_REQUIRED provider-attempt route stay separate via GROUP BY.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
classified AS (
    SELECT
        route,
        llm_ms,
        CASE
            WHEN input_tokens IS NULL OR output_tokens IS NULL
                THEN 'P2_ATTEMPT_USAGE_UNKNOWN'
            ELSE 'P3_ATTEMPT_USAGE_KNOWN'
        END AS population
    FROM w
    WHERE llm_provider IS NOT NULL
)
SELECT
    population,
    route,
    COUNT(*) AS provider_attempt_requests,
    COUNT(llm_ms) AS requests_with_latency,
    ROUND(AVG(llm_ms::numeric), 2) AS avg_total_llm_path_latency_ms,
    ROUND(percentile_cont(0.5) WITHIN GROUP (ORDER BY llm_ms::double precision)::numeric, 2)
        AS p50_total_llm_path_latency_ms,
    ROUND(percentile_cont(0.95) WITHIN GROUP (ORDER BY llm_ms::double precision)::numeric, 2)
        AS p95_total_llm_path_latency_ms,
    MIN(llm_ms) AS min_total_llm_path_latency_ms,
    MAX(llm_ms) AS max_total_llm_path_latency_ms
FROM classified
GROUP BY population, route
ORDER BY population, route;

-- =============================================================================
-- Query 7a: Cost population accounting (P1/P2/P3), no USD aggregation
-- Population: every chat_route_logs row in the window (and venue, if bound).
-- Limitation: P1 is known zero provider cost for savings analysis, not a USD row.
--             P1 also contains rows with ml_available = false (classifier down). Read
--             classifier_unavailable_requests in Query 2 before crediting P1 to local routing.
--             P2 is unknown usage and must never be treated as zero.
--             P3 is costable only when a single official rate matches.
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
classified AS (
    SELECT
        route,
        CASE
            WHEN llm_provider IS NULL THEN 'P1_NO_PROVIDER_CALL_KNOWN_ZERO_COST'
            WHEN input_tokens IS NULL OR output_tokens IS NULL THEN 'P2_ATTEMPT_USAGE_UNKNOWN'
            ELSE 'P3_ATTEMPT_USAGE_KNOWN'
        END AS cost_population
    FROM w
)
SELECT
    cost_population,
    COUNT(*) AS request_count,
    COUNT(*) FILTER (WHERE route = 'ADVANCED_AI_REQUIRED') AS advanced_ai_required_rows
FROM classified
GROUP BY cost_population
ORDER BY cost_population;

-- =============================================================================
-- Query 7b: Cost attribution by provider, model, and pricing version
-- Population: P3 rows matched against owner-supplied official rates.
-- Limitation: computed from aggregate tokens x official per-million rates, never
--             from estimated_cost_usd. Failed fallback attempts may have been
--             billed but are not recorded, so even a complete result is a
--             known-usage cost subtotal and lower bound.
--
-- Rate input structure: provider, llm_model, pricing_version, source_url,
-- effective_from (inclusive), effective_until (exclusive, NULL = open-ended),
-- input_per_million_usd, output_per_million_usd.
--
-- The committed rate set below is EMPTY and TYPED. Owner/PM must supply official
-- rows (with source_url and effective dates) before any cost is returned.
-- Replace the empty CTE with a SELECT/UNION ALL of real rows. Do not put a number
-- here without an approved source and effective date.
-- Example row shape (placeholders only, not a price):
--   SELECT 'GROQ'::text, 'openai/gpt-oss-20b'::text, '<pricing_version>'::text,
--          '<source_url>'::text, '<effective_from>'::timestamptz,
--          '<effective_until>'::timestamptz, <input_rate>::numeric, <output_rate>::numeric
-- =============================================================================
WITH w AS (
    SELECT *
    FROM chat_route_logs
    WHERE created_at >= CAST(:start_ts AS timestamptz)
      AND created_at <  CAST(:end_ts   AS timestamptz)
      AND (CAST(:venue_id AS bigint) IS NULL OR venue_id = CAST(:venue_id AS bigint))
),
rates AS (
    SELECT
        NULL::text        AS provider,
        NULL::text        AS llm_model,
        NULL::text        AS pricing_version,
        NULL::text        AS source_url,
        NULL::timestamptz AS effective_from,
        NULL::timestamptz AS effective_until,
        NULL::numeric     AS input_per_million_usd,
        NULL::numeric     AS output_per_million_usd
    WHERE FALSE
),
p3 AS (
    SELECT *
    FROM w
    WHERE llm_provider IS NOT NULL
      AND input_tokens IS NOT NULL
      AND output_tokens IS NOT NULL
),
matches AS (
    -- One row per P3 request, even when several rate rows match. Tokens are
    -- never multiplied by the number of matching rates.
    SELECT
        p.id,
        p.llm_provider,
        p.llm_model,
        p.input_tokens,
        p.output_tokens,
        COUNT(r.provider) AS matching_rate_count,
        MIN(r.pricing_version) AS pricing_version,
        MIN(r.effective_from) AS rate_effective_from,
        MIN(r.source_url) AS source_url,
        MAX(r.input_per_million_usd) AS input_per_million_usd,
        MAX(r.output_per_million_usd) AS output_per_million_usd
    FROM p3 p
    LEFT JOIN rates r
      ON r.provider = p.llm_provider
     AND r.llm_model = p.llm_model
     AND p.created_at >= r.effective_from
     AND (r.effective_until IS NULL OR p.created_at < r.effective_until)
    GROUP BY p.id, p.llm_provider, p.llm_model, p.input_tokens, p.output_tokens
),
classified AS (
    SELECT
        m.*,
        CASE
            WHEN m.matching_rate_count = 0 THEN 'UNPRICED_MISSING_RATE'
            WHEN m.matching_rate_count > 1 THEN 'UNPRICED_AMBIGUOUS_OVERLAP'
            WHEN m.input_per_million_usd IS NULL OR m.output_per_million_usd IS NULL
                THEN 'UNPRICED_UNSET_RATE'
            ELSE 'PRICED'
        END AS cost_status
    FROM matches m
),
grouped AS (
    SELECT
        llm_provider,
        llm_model,
        pricing_version,
        rate_effective_from,
        MAX(source_url) AS source_url,
        cost_status,
        COUNT(*)::bigint AS request_count,
        SUM(input_tokens::bigint) AS input_tokens,
        SUM(output_tokens::bigint) AS output_tokens,
        MAX(input_per_million_usd) AS input_per_million_usd,
        MAX(output_per_million_usd) AS output_per_million_usd
    FROM classified
    GROUP BY llm_provider, llm_model, pricing_version, rate_effective_from, cost_status
),
group_cost AS (
    SELECT
        g.*,
        CASE
            WHEN g.cost_status = 'PRICED'
            THEN (
                g.input_tokens::numeric * g.input_per_million_usd
                + g.output_tokens::numeric * g.output_per_million_usd
            ) / 1000000
        END AS group_cost_usd_unrounded
    FROM grouped g
)
SELECT
    llm_provider,
    llm_model,
    pricing_version,
    source_url,
    rate_effective_from,
    cost_status,
    request_count,
    input_tokens,
    output_tokens,
    group_cost_usd_unrounded,
    NULL::numeric AS aggregate_known_usage_cost_usd_rounded
FROM group_cost

UNION ALL

SELECT
    NULL::text AS llm_provider,
    NULL::text AS llm_model,
    NULL::text AS pricing_version,
    NULL::text AS source_url,
    NULL::timestamptz AS rate_effective_from,
    CASE
        WHEN SUM(request_count) IS NULL THEN 'NO_P3_ROWS'
        WHEN COUNT(*) FILTER (WHERE cost_status <> 'PRICED') > 0
            THEN 'INCOMPLETE_RATES_COST_NOT_RETURNED'
        ELSE 'KNOWN_USAGE_COST_SUBTOTAL_LOWER_BOUND'
    END AS cost_status,
    SUM(request_count)::bigint AS request_count,
    SUM(input_tokens)::bigint AS input_tokens,
    SUM(output_tokens)::bigint AS output_tokens,
    NULL::numeric AS group_cost_usd_unrounded,
    CASE
        WHEN SUM(request_count) IS NULL THEN NULL::numeric
        WHEN COUNT(*) FILTER (WHERE cost_status <> 'PRICED') > 0 THEN NULL::numeric
        ELSE ROUND(SUM(group_cost_usd_unrounded), 6)
    END AS aggregate_known_usage_cost_usd_rounded
FROM group_cost;

-- =============================================================================
-- Query 7c: Rate table overlap diagnostic (run after filling the rates CTE)
-- NOTE: the rates CTE below must contain rows IDENTICAL to the rates CTE in Query 7b.
-- Population: the rates CTE itself, independent of chat data.
-- Limitation: this finds overlapping effective windows for the same provider/model.
--             Missing rates are detected per request in Query 7b.
-- =============================================================================
WITH rates AS (
    SELECT
        NULL::text        AS provider,
        NULL::text        AS llm_model,
        NULL::text        AS pricing_version,
        NULL::text        AS source_url,
        NULL::timestamptz AS effective_from,
        NULL::timestamptz AS effective_until,
        NULL::numeric     AS input_per_million_usd,
        NULL::numeric     AS output_per_million_usd
    WHERE FALSE
),
numbered AS (
    SELECT
        r.*,
        ROW_NUMBER() OVER (
            PARTITION BY r.provider, r.llm_model
            ORDER BY r.effective_from, r.pricing_version, r.source_url
        ) AS rate_ord
    FROM rates r
)
SELECT
    a.provider,
    a.llm_model,
    a.pricing_version AS pricing_version_a,
    b.pricing_version AS pricing_version_b,
    a.effective_from AS effective_from_a,
    a.effective_until AS effective_until_a,
    b.effective_from AS effective_from_b,
    b.effective_until AS effective_until_b
FROM numbered a
JOIN numbered b
  ON a.provider = b.provider
 AND a.llm_model = b.llm_model
 AND a.rate_ord < b.rate_ord
 AND a.effective_from < COALESCE(b.effective_until, 'infinity'::timestamptz)
 AND b.effective_from < COALESCE(a.effective_until, 'infinity'::timestamptz)
ORDER BY a.provider, a.llm_model, a.effective_from, b.effective_from;
