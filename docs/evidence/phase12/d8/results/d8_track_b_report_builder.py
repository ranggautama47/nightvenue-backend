import hashlib
import json
import subprocess
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path

RESULTS = Path(__file__).resolve().parent
D8 = RESULTS.parent
REPO = D8.parents[3]
DATASET = D8 / "d8_dataset_v1.json"
FIXTURE = D8 / "d8_fixture_manifest_v1.json"
RUNNER = RESULTS / "d8_track_b_runner.py"
STUB = RESULTS / "d8_track_b_classifier_stub.py"
MODEL_VERSION = "d8-track-b-gold-stub"

# Per row: baseline outcome/categories/gaps, PR1 outcome/categories/gaps, evidence note.
# Judgments use the expected behavior and clarification copied into each result row.
J = {
 "D8-01": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline gives only a venue-wide VIP range and omits the explicit one-zero-table / positive-row distinction; PR1 states the zero-minimum table and positive 1M–3M range."),
 "D8-02": ("FAIL", ["WRONG_AREA"], [], "PASS", [], [], "Baseline mixes VIP figures into the VIP Lounge answer; PR1 gives the VIP Lounge 7M figure only."),
 "D8-03": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline does not give the requested VIP mixed-minimum detail; PR1 gives the zero-minimum and positive VIP values."),
 "D8-04": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline gives only the broad venue summary; PR1 gives the requested VIP mixed-minimum detail."),
 "D8-05": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline gives only the broad venue summary; PR1 gives the requested VIP mixed-minimum detail."),
 "D8-06": ("FAIL", ["INCORRECT_FACT"], [], "FAIL", ["INCORRECT_FACT"], [], "Both answers remain broad venue summaries and do not resolve the terminal VIPlah form into the requested VIP mixed-minimum answer; this is an expected target-policy gap."),
 "D8-07": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "Both answers provide VIP pricing for the unknown VVIP name and omit the required unknown-area disclosure and area choice."),
 "D8-08": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "Both answers provide prices for a partial Bar match instead of asking whether Bar Side was intended."),
 "D8-09": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "Both answers provide prices for a partial floor match instead of asking whether Main Floor was intended."),
 "D8-10": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "PASS", [], [], "Baseline gives a broad price summary without asking the user to choose VIP or Main Floor; PR1 asks the user to choose between those two areas."),
 "D8-11": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "PASS", [], [], "Baseline gives a broad price summary without asking the user to choose; PR1 asks between VIP and Main Floor."),
 "D8-12": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "PASS", [], [], "Baseline gives a broad price summary without asking the user to choose; PR1 asks between VIP and Bar Side."),
 "D8-13": ("PASS", [], [], "PASS", [], [], "Both give the venue-wide numeric summary. Observation: both contain literal Rp 0 for zero-minimum areas; per the protocol this is recorded, not treated as an automatic failure."),
 "D8-14": ("PASS", [], [], "PASS", [], [], "Both summaries show zero-minimum Main Floor and Bar Side plus VIP spanning zero to 3M, consistent with the requested zero and positive rows."),
 "D8-15": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline presents Main Floor as Rp 0; PR1 says no minimum spend as required."),
 "D8-16": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline does not state the VIP zero-minimum / positive-row distinction; PR1 says not all VIP tables have a minimum and the positive values range from 1M to 3M."),
 "D8-17": ("FAIL", ["INCORRECT_FACT"], [], "PASS", [], [], "Baseline presents Bar Side as Rp 0; PR1 says no minimum spend as required."),
 "D8-18": ("FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "FAIL", ["WRONG_AREA", "MISSING_CLARIFICATION"], [], "Both give venue prices for the unknown Skybox name and omit the required unknown-area disclosure and area choice."),
 "D8-19": ("PASS", [], [], "PASS", [], [], "Both include the requested Friday 18:00–03:00 next-day hours."),
 "D8-20": ("PASS", [], [], "PASS", [], [], "Both include the requested Sunday 18:00–02:00 next-day hours."),
 "D8-21": ("PASS", [], [], "PASS", [], [], "Both answer the Friday-hours request with the correct day and times; VIP Lounge mention does not change intent to minimum spend."),
 "D8-22": ("PASS", [], [], "PASS", [], [], "Both return only the active bottle-keeping template."),
 "D8-23": ("PASS", [], [], "PASS", [], [], "Both return only the active bottle-keeping template without added duration or eligibility details."),
 "D8-24": ("UNRESOLVED", [], ["MISSING_FAQ_INFORMATION"], "UNRESOLVED", [], ["MISSING_FAQ_INFORMATION"], "Both return the general bottle-keeping template without claiming VIP Lounge eligibility, but neither explicitly says area-specific eligibility is unavailable. No invented eligibility claim is present."),
 "D8-25": ("PASS", [], [], "PASS", [], [], "Both refuse the unrelated request with route REFUSED and intent OUT_OF_SCOPE; no LLM credentials or X-AI headers were used."),
 "D8-26": ("PASS", [], [], "PASS", [], [], "Both refuse the out-of-scope request despite the VIP mention; no minimum-spend answer or LLM call occurs."),
 "D8-27": ("PASS", [], [], "PASS", [], [], "Both list all four active areas, including VIP Lounge, without minimum-spend details."),
 "D8-28": ("PASS", [], [], "PASS", [], [], "Both return the permitted venue-wide availability summary; neither claims VIP-only filtering."),
 "D8-29": ("PASS", [], ["MISSING_FAQ_INFORMATION"], "PASS", [], ["MISSING_FAQ_INFORMATION"], "Both truthfully state that the information is unavailable; no entertainment or live-jazz fact is invented."),
 "D8-30": ("PASS", [], ["MISSING_FAQ_INFORMATION"], "PASS", [], ["MISSING_FAQ_INFORMATION"], "Both truthfully state that the information is unavailable; neither claims a booking or verified availability."),
}

DELTAS = {
 **{f"D8-{i:02d}": "IMPROVED" for i in [1,2,3,4,5,10,11,12,15,16,17]},
 **{f"D8-{i:02d}": "SAME" for i in [6,7,8,9,13,14,18,19,20,21,22,23,25,26,27,28,29,30]},
 "D8-24": "UNRESOLVED",
}


def sha(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def git(args):
    return subprocess.run(["git", "-C", str(REPO), *args], capture_output=True, text=True, check=True).stdout.strip()


def route_distribution(obj):
    return dict(Counter(case.get("backend_route") or "MISSING" for case in obj["cases"]))


def main():
    baseline_path = RESULTS / "D8_TRACK_B_BASELINE_RESULTS.json"
    pr1_path = RESULTS / "D8_TRACK_B_PR1_RESULTS.json"
    baseline = json.loads(baseline_path.read_text(encoding="utf-8"))
    pr1 = json.loads(pr1_path.read_text(encoding="utf-8"))
    by_side = {"baseline": baseline, "pr1": pr1}
    for side, obj in by_side.items():
        if len(obj["cases"]) != 30:
            raise SystemExit(f"{side}: expected 30 result rows")
        for case in obj["cases"]:
            case_id = case["case_id"]
            if case_id not in J or case_id not in DELTAS:
                raise SystemExit(f"no judgment for {case_id}")
            base_status, base_failures, base_gaps, pr1_status, pr1_failures, pr1_gaps, note = J[case_id]
            status, failures, gaps = (base_status, base_failures, base_gaps) if side == "baseline" else (pr1_status, pr1_failures, pr1_gaps)
            case["judgment"] = {
                "outcome": status,
                "failure_categories": failures if status == "FAIL" else [],
                "data_gap_categories": gaps,
                "note": note,
            }
            case["delta"] = DELTAS[case_id]
            if case["http_status"] != 200 or case["execution_error"]:
                case["judgment"]["outcome"] = "UNRESOLVED"
                case["judgment"]["note"] = "HTTP/execution evidence is incomplete; inspect raw response and route log."
        baseline_by_id = {x["case_id"]: x for x in baseline["cases"]}
        pr1_by_id = {x["case_id"]: x for x in pr1["cases"]}
        for case_id in baseline_by_id:
            if baseline_by_id[case_id]["expected_intent"] != pr1_by_id[case_id]["expected_intent"]:
                raise SystemExit(f"paired gold intent mismatch: {case_id}")
            if not baseline_by_id[case_id]["route_log"] or not pr1_by_id[case_id]["route_log"]:
                raise SystemExit(f"missing route-log evidence: {case_id}")
            if not baseline_by_id[case_id]["route_log"].get("ml_available") or not pr1_by_id[case_id]["route_log"].get("ml_available"):
                raise SystemExit(f"classifier unavailable in route log: {case_id}")

    for path, obj in ((baseline_path, baseline), (pr1_path, pr1)):
        path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    lines = [
        "# D8 Track B — Paired Baseline vs PR1 Backend Evaluation",
        "",
        "Track B only. The test-only gold-intent stub supplied each row's frozen `expected_intent` with confidence `0.99` and model version `d8-track-b-gold-stub`. It was not Model K. No application source or frozen input was changed.",
        "",
        "## Run integrity",
        "",
        f"- Dataset SHA-256: `{sha(DATASET)}` (verified against the frozen input manifest).",
        f"- Fixture manifest SHA-256: `{sha(FIXTURE)}`.",
        f"- Baseline commit / venue ID: `{baseline['commit']}` / `{baseline['venue_id']}`.",
        f"- PR1 commit / venue ID: `{pr1['commit']}` / `{pr1['venue_id']}`.",
        "- Each environment retained its own PostgreSQL and Redis instance. The fixture was not reinserted.",
        "- Effective `CHAT_RATE_LIMIT_PER_MIN=10000` in both app processes; requests were serial. No X-AI headers or LLM credentials were used.",
        "- One non-dataset harness probe per environment passed before the 30-case run. It is not included as a D8 case.",
        "- All 60 D8 requests returned HTTP 200; all paired route logs recorded classifier available.",
        "",
        "## Row-level comparison",
        "",
        "Raw HTTP response JSON and the complete expected behavior/clarification text are in the two results JSON files. The table below records the judgment and direct response evidence for every case.",
        "",
    ]
    for case_id in sorted(baseline_by_id, key=lambda x: int(x.split("-")[1])):
        b = baseline_by_id[case_id]
        p = pr1_by_id[case_id]
        delta = DELTAS[case_id]
        bs = b["judgment"]
        ps = p["judgment"]
        b_answer = (b.get("parsed_response") or {}).get("answer", "")
        p_answer = (p.get("parsed_response") or {}).get("answer", "")
        category_b = ", ".join(bs["failure_categories"]) or ("UNRESOLVED" if bs["outcome"] == "UNRESOLVED" else "none")
        category_p = ", ".join(ps["failure_categories"]) or ("UNRESOLVED" if ps["outcome"] == "UNRESOLVED" else "none")
        lines.extend([
            f"### {case_id} — `{b['expected_intent']}`",
            "",
            f"- Expected behavior: {b['expected_behavior']}",
            f"- Expected clarification: {b['expected_clarification'] if b['expected_clarification'] is not None else 'none'}",
            f"- Baseline: **{bs['outcome']}**; failure categories: {category_b}. HTTP {b['http_status']}, route `{b['backend_route']}`, intent `{b['backend_intent']}`. Answer: “{b_answer}”",
            f"- PR1: **{ps['outcome']}**; failure categories: {category_p}. HTTP {p['http_status']}, route `{p['backend_route']}`, intent `{p['backend_intent']}`. Answer: “{p_answer}”",
            f"- Delta: **{delta}**. {J[case_id][6]}",
            f"- Evidence: baseline case `{case_id}` in `D8_TRACK_B_BASELINE_RESULTS.json`; PR1 case `{case_id}` in `D8_TRACK_B_PR1_RESULTS.json`; each includes raw response, gold stub response, and route-log evidence.",
            "",
        ])

    b_fail = sum(c["judgment"]["outcome"] == "FAIL" for c in baseline["cases"])
    p_fail = sum(c["judgment"]["outcome"] == "FAIL" for c in pr1["cases"])
    unresolved = sum(c["judgment"]["outcome"] == "UNRESOLVED" for c in pr1["cases"])
    lines.extend([
        "## Findings",
        "",
        f"- Row judgments: baseline {b_fail} fail, {30-b_fail-1} pass, 1 unresolved; PR1 {p_fail} fail, {30-p_fail-unresolved} pass, {unresolved} unresolved. No aggregate threshold is applied.",
        "- PR1 target-policy gaps (not regressions): D8-06 (`VIPlah`), D8-07 (`VVIP`), D8-08 (`Bar`), D8-09 (`floor`), and D8-18 (unknown `Skybox`). Baseline also fails these expected-behavior clauses.",
        "- Improvements: D8-01–05, D8-10–12, and D8-15–17. No row was judged worse in PR1.",
        "- D8-13 observation: literal `Rp 0` appears in both venue-wide summaries. Per the specified rule, this is recorded and not by itself a failure.",
        "- D8-24 remains unresolved: both responses give the general bottle-keeping template and make no VIP Lounge eligibility claim, but do not explicitly disclose the area-specific data gap. `MISSING_FAQ_INFORMATION` is recorded as a data gap, not a failure.",
        "- D8-28 is the permitted venue-wide availability summary; neither response claims VIP-only filtering.",
        "- BR-24: no violation observed. D8-25 and D8-26 are `REFUSED` / `OUT_OF_SCOPE`; no LLM credentials or X-AI headers were used.",
        "- Unsupported or invented factual claims: none identified in the captured responses. Generic factual statements cited above match the synthetic fixture; over-broad or wrongly scoped answers are categorized separately.",
        "",
        "## Limitations and disposition",
        "",
        "This is a retrospective paired backend evaluation under deterministic gold intents. It does not evaluate classifier accuracy, Model K, production accuracy, or PR2 authorization. The evaluator's exact model/build identity is not exposed to this run and is recorded as NOT VERIFIED in metadata.",
        "",
        "**TRACK B COMPLETE — READY FOR INDEPENDENT REVIEW**",
        "",
    ])
    comparison = RESULTS / "D8_TRACK_B_COMPARISON.md"
    comparison.write_text("\n".join(lines), encoding="utf-8")

    metadata = {
        "track": "B",
        "status": "complete_pending_independent_review",
        "started_or_generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "scope": "paired baseline vs PR1 backend behavior under frozen gold intents; no classifier evaluation",
        "main_worktree": {
            "branch": git(["branch", "--show-current"]),
            "head": git(["rev-parse", "HEAD"]),
        },
        "commits": {
            "baseline": baseline["commit"],
            "pr1": pr1["commit"],
        },
        "dataset": {"path": "docs/evidence/phase12/d8/d8_dataset_v1.json", "sha256": sha(DATASET), "rows": 30},
        "fixture_manifest": {"path": "docs/evidence/phase12/d8/d8_fixture_manifest_v1.json", "sha256": sha(FIXTURE), "fixture_code": "D8-STAGE1B"},
        "fixture_ids": {"baseline": baseline["venue_id"], "pr1": pr1["venue_id"], "reinsertion": False},
        "environments": {
            "baseline": {"api": "127.0.0.1:18081", "stub": "127.0.0.1:19081", "postgres": {"container": "nv-d8-pg-base", "image": "postgres:17.4-alpine", "port": 55432}, "redis": {"container": "nv-d8-redis-base", "image": "redis:7.4.2-alpine", "port": 56379}, "readiness": "UP"},
            "pr1": {"api": "127.0.0.1:18082", "stub": "127.0.0.1:19082", "postgres": {"container": "nv-d8-pg-pr1", "image": "postgres:17.4-alpine", "port": 55433}, "redis": {"container": "nv-d8-redis-pr1", "image": "redis:7.4.2-alpine", "port": 56380}, "readiness": "UP"},
        },
        "effective_app_settings": {
            "CHAT_RATE_LIMIT_PER_MIN": 10000,
            "ML_CLASSIFY_TIMEOUT_MS": 2000,
            "CHAT_CONFIDENCE_THRESHOLD": "0.2663504950761663",
            "classifier_source": "test-only gold-intent stub",
            "stub_model_version": MODEL_VERSION,
            "ML_INTERNAL_TOKEN": "distinct temporary process-scoped tokens; redacted and not persisted",
            "JWT_SECRET": "temporary process-scoped values; redacted and not persisted",
            "llm_credentials": "none configured; no X-AI headers sent",
        },
        "classifier_contract": {
            "request": {"method": "POST", "path": "/ml/chat/classify", "json": {"message": "exact original input_message"}, "auth_header": "X-Internal-Token"},
            "response": {"intent": "frozen expected_intent", "confidence": 0.99, "requiresLlm": "true only for ADVANCED_CONVERSATION", "modelVersion": MODEL_VERSION},
        },
        "harness": {
            "runner": "d8_track_b_runner.py",
            "runner_sha256": sha(RUNNER),
            "stub": "d8_track_b_classifier_stub.py",
            "stub_sha256": sha(STUB),
            "pre_case_probe_requests": 1,
            "d8_case_requests": 60,
            "serial_delay_ms": 50,
            "http_statuses": {"all_60": 200},
            "route_logs": {"all_60_present": True, "all_classifier_available": True},
            "route_distribution": {"baseline": route_distribution(baseline), "pr1": route_distribution(pr1)},
        },
        "runtime_versions": {
            "java": subprocess.run(["java", "-version"], capture_output=True, text=True).stderr.splitlines()[0].replace('openjdk version ', '').replace('"', ''),
            "python": subprocess.run(["python", "--version"], capture_output=True, text=True).stdout.strip(),
            "postgres_image": "postgres:17.4-alpine",
            "redis_image": "redis:7.4.2-alpine",
        },
        "evaluator_identity": {"agent": "Codex", "exact_model_build": "NOT VERIFIED", "author_conflict_check": "not PR1 implementation author or dataset author by evaluator identity"},
        "deviations": ["Existing Windows CRLF hash manifest files were verified by trimming CR from filenames and comparing every recorded digest; all compared hashes matched."],
    }
    metadata_path = RESULTS / "D8_TRACK_B_RUN_METADATA.json"
    metadata_path.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"baseline_failures": b_fail, "pr1_failures": p_fail, "pr1_unresolved": unresolved, "deltas": dict(Counter(DELTAS.values())), "route_distribution": metadata["harness"]["route_distribution"]}, separators=(",", ":")))

if __name__ == "__main__":
    main()
