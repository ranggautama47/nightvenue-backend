import argparse
import hmac
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PROBE_MESSAGE = "__D8_TRACK_B_STUB_PROBE__"
MODEL_VERSION = "d8-track-b-gold-stub"
EXPECTED_TOKEN = os.environ.get("ML_INTERNAL_TOKEN", "")
if not EXPECTED_TOKEN:
    raise SystemExit("ML_INTERNAL_TOKEN is required")

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, required=True)
parser.add_argument("--dataset", required=True)
args = parser.parse_args()
with Path(args.dataset).open("r", encoding="utf-8") as source:
    dataset = json.load(source)

message_map = {}
for row in dataset["questions"]:
    message = row["input_message"]
    case_id = row["case_id"]
    intent = row["expected_intent"]
    if message in message_map:
        raise SystemExit("duplicate dataset input_message")
    message_map[message] = (case_id, intent)
if PROBE_MESSAGE in message_map:
    raise SystemExit("reserved probe message appears in frozen dataset")
message_map[PROBE_MESSAGE] = ("HARNESS_PROBE", "OUT_OF_SCOPE")

class Handler(BaseHTTPRequestHandler):
    server_version = "D8TrackBStub"
    sys_version = ""

    def _send(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"status": "UP"})
        else:
            self._send(404, {"error": "not_found"})

    def do_POST(self):
        authorized = hmac.compare_digest(
            self.headers.get("X-Internal-Token", ""), EXPECTED_TOKEN
        )
        if self.path != "/ml/chat/classify":
            self._send(404, {"error": "not_found"})
            return
        if not authorized:
            print(json.dumps({"event": "request", "auth_valid": False}), flush=True)
            self._send(401, {"error": "unauthorized"})
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
            message = payload["message"]
            case_id, intent = message_map[message]
        except (ValueError, KeyError, TypeError, json.JSONDecodeError):
            self._send(422, {"error": "unknown_or_invalid_message"})
            return
        response = {
            "intent": intent,
            "confidence": 0.99,
            "requiresLlm": intent == "ADVANCED_CONVERSATION",
            "modelVersion": MODEL_VERSION,
        }
        print(json.dumps({
            "event": "request",
            "case_id": case_id,
            "message": message,
            "auth_valid": True,
            "response": response,
        }, ensure_ascii=False, separators=(",", ":")), flush=True)
        self._send(200, response)

    def log_message(self, fmt, *args):
        return

class Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

if __name__ == "__main__":
    with Server(("127.0.0.1", args.port), Handler) as server:
        print(json.dumps({"event": "ready", "port": args.port}), flush=True)
        server.serve_forever()
