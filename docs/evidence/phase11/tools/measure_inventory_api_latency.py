import concurrent.futures
import json
import math
import os
import sys
import time
import urllib.error
import urllib.request

base, item_id, version, count = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
token = os.environ['PHASE11_BEARER_TOKEN']
url = f"{base.rstrip('/')}/api/v1/inventory/{item_id}/adjust"
body = json.dumps({"type": "ADJUSTMENT", "delta": "1.000", "reason": "phase11 parallel latency evidence", "expectedVersion": version}).encode()

def one(index):
    request = urllib.request.Request(url, data=body, method='POST', headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
    start = time.perf_counter_ns()
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            response.read()
            return {"sample": index, "status": response.status, "elapsed_ms": (time.perf_counter_ns() - start) / 1_000_000, "error": None}
    except urllib.error.HTTPError as exc:
        exc.read()
        return {"sample": index, "status": exc.code, "elapsed_ms": (time.perf_counter_ns() - start) / 1_000_000, "error": None}
    except Exception as exc:
        return {"sample": index, "status": 0, "elapsed_ms": (time.perf_counter_ns() - start) / 1_000_000, "error": type(exc).__name__}

with concurrent.futures.ThreadPoolExecutor(max_workers=count) as pool:
    samples = list(pool.map(one, range(1, count + 1)))
ordered = sorted(sample['elapsed_ms'] for sample in samples)
def percentile(p):
    return ordered[max(0, math.ceil(p * len(ordered)) - 1)] if ordered else None
success = sum(sample['status'] == 200 for sample in samples)
rejected = sum(sample['status'] == 409 for sample in samples)
errors = sum(sample['error'] is not None or sample['status'] not in (200, 409) for sample in samples)
print(json.dumps({"total": len(samples), "success": success, "rejected_409": rejected, "unexpected_error": errors, "error_rate": errors / len(samples) if samples else None, "latency_ms": {"samples": len(ordered), "p50": percentile(.50), "p95": percentile(.95), "p99": percentile(.99)}, "samples_raw": samples}, separators=(',', ':')))
