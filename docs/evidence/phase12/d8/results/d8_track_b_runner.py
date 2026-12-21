import hashlib
import json
import subprocess
import time
import urllib.error
import urllib.request
from pathlib import Path

RESULTS = Path(__file__).resolve().parent
D8 = RESULTS.parent
DATASET_PATH = D8 / "d8_dataset_v1.json"
MODEL_VERSION = "d8-track-b-gold-stub"
PROBE_MESSAGE = "__D8_TRACK_B_STUB_PROBE__"
APPS = {
    "baseline": {
        "url": "http://127.0.0.1:18081/api/v1/chat",
        "health": "http://127.0.0.1:18081/actuator/health/readiness",
        "container": "nv-d8-pg-base",
        "commit": "bb311de493f89880b4f5f8e7497ba21b4c14ed5a",
    },
    "pr1": {
        "url": "http://127.0.0.1:18082/api/v1/chat",
        "health": "http://127.0.0.1:18082/actuator/health/readiness",
        "container": "nv-d8-pg-pr1",
        "commit": "4a0d76e9561f5091f7fb8c41a28b25c50cee40cd",
    },
}


def http_json(url, payload=None, timeout=20):
    if payload is None:
        req = urllib.request.Request(url, method="GET")
    else:
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        req = urllib.request.Request(
            url, data=body,
            headers={"Content-Type": "application/json", "Accept": "application/json"},
            method="POST",
        )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response:
            raw = response.read().decode("utf-8")
            return response.status, raw, json.loads(raw) if raw else None, None
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError:
            parsed = None
        return exc.code, raw, parsed, None
    except Exception as exc:
        return None, "", None, f"{type(exc).__name__}: {exc}"


def latest_route_log(container):
    query = (
        "SELECT json_build_object(" 
        "'id',id,'route',route,'intent',intent,'confidence',confidence," 
        "'ml_available',ml_available,'classifier_ms',classifier_ms," 
        "'created_at',created_at)::text " 
        "FROM chat_route_logs ORDER BY id DESC LIMIT 1"
    )
    result = subprocess.run(
        ["docker", "exec", container, "psql", "-X", "-A", "-t", "-U", "nv", "-d", "nv", "-c", query],
        capture_output=True, text=True, encoding="utf-8", timeout=20,
    )
    if result.returncode != 0:
        return None, result.stderr.strip() or f"psql exit {result.returncode}"
    line = result.stdout.strip()
    if not line:
        return None, "no route-log row"
    try:
        return json.loads(line), None
    except json.JSONDecodeError as exc:
        return None, f"invalid route-log JSON: {exc}"


def venue_id(container):
    query = "SELECT id FROM venues WHERE code='D8-STAGE1B' AND is_active=true"
    result = subprocess.run(
        ["docker", "exec", container, "psql", "-X", "-A", "-t", "-U", "nv", "-d", "nv", "-c", query],
        capture_output=True, text=True, encoding="utf-8", timeout=20,
    )
    if result.returncode != 0:
        raise RuntimeError(f"fixture lookup failed for {container}: {result.stderr.strip()}")
    ids = [line.strip() for line in result.stdout.splitlines() if line.strip()]
    if len(ids) != 1:
        raise RuntimeError(f"expected one active D8-STAGE1B venue in {container}, found {len(ids)}")
    return int(ids[0])


def query_chat(api, container, vid, message):
    before, before_error = latest_route_log(container)
    status, raw, parsed, error = http_json(api, {"venueId": vid, "message": message})
    after, after_error = latest_route_log(container)
    route_log = None
    if after is not None and (before is None or after.get("id", 0) > before.get("id", 0)):
        route_log = after
    elif after_error:
        error = (error + "; " if error else "") + after_error
    elif before_error:
        error = (error + "; " if error else "") + before_error
    return {
        "http_status": status,
        "raw_response_json": raw,
        "parsed_response": parsed,
        "backend_route": parsed.get("route") if isinstance(parsed, dict) else None,
        "backend_intent": parsed.get("intent") if isinstance(parsed, dict) else None,
        "route_log": route_log,
        "execution_error": error,
    }


def main():
    for name, app in APPS.items():
        status, _, body, error = http_json(app["health"], timeout=5)
        if status != 200 or not isinstance(body, dict) or body.get("status") != "UP":
            raise RuntimeError(f"{name} readiness failed: status={status}, error={error}")
    dataset = json.loads(DATASET_PATH.read_text(encoding="utf-8"))
    questions = dataset["questions"]
    if len(questions) != 30:
        raise RuntimeError(f"expected 30 rows, found {len(questions)}")
    if len({row["input_message"] for row in questions}) != len(questions):
        raise RuntimeError("dataset messages are not unique")

    venue_ids = {name: venue_id(app["container"]) for name, app in APPS.items()}
    probe = {}
    for name, app in APPS.items():
        result = query_chat(app["url"], app["container"], venue_ids[name], PROBE_MESSAGE)
        if result["http_status"] != 200 or not result["route_log"] or not result["route_log"].get("ml_available"):
            raise RuntimeError(f"{name} classifier probe failed: {result}")
        probe[name] = result

    outcomes = {name: [] for name in APPS}
    for row in questions:
        expected_stub_response = {
            "intent": row["expected_intent"],
            "confidence": 0.99,
            "requiresLlm": row["expected_intent"] == "ADVANCED_CONVERSATION",
            "modelVersion": MODEL_VERSION,
        }
        for name, app in APPS.items():
            result = query_chat(app["url"], app["container"], venue_ids[name], row["input_message"])
            outcomes[name].append({
                "case_id": row["case_id"],
                "expected_intent": row["expected_intent"],
                "input_message": row["input_message"],
                "expected_behavior": row["expected_behavior"],
                "expected_clarification": row["expected_clarification"],
                "stub_source": "D8 dataset expected_intent; test-only gold stub",
                "stub_response": expected_stub_response,
                **result,
            })
            time.sleep(0.05)

    for name in APPS:
        output = {
            "track": "B",
            "environment": name,
            "commit": APPS[name]["commit"],
            "fixture_code": "D8-STAGE1B",
            "venue_id": venue_ids[name],
            "classifier_source": "test-only D8 gold-intent stub; not Model K",
            "preflight_probe": probe[name],
            "case_count": len(outcomes[name]),
            "cases": outcomes[name],
        }
        destination = RESULTS / f"D8_TRACK_B_{name.upper()}_RESULTS.json"
        if destination.exists():
            raise RuntimeError(f"refusing to overwrite existing evidence: {destination.name}")
        destination.write_text(json.dumps(output, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(json.dumps({
        "case_count": len(questions),
        "baseline_venue_id": venue_ids["baseline"],
        "pr1_venue_id": venue_ids["pr1"],
        "probe_status": {name: probe[name]["http_status"] for name in APPS},
        "result_files": ["D8_TRACK_B_BASELINE_RESULTS.json", "D8_TRACK_B_PR1_RESULTS.json"],
        "d8_case_requests": len(questions) * 2,
    }, separators=(",", ":")))


if __name__ == "__main__":
    main()
