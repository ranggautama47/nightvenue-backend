import hmac
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

EXPECTED_TOKEN = os.environ.get("ML_INTERNAL_TOKEN", "")
if not EXPECTED_TOKEN:
    raise SystemExit("ML_INTERNAL_TOKEN is required")

class Handler(BaseHTTPRequestHandler):
    server_version = "D8TestStub"
    sys_version = ""

    def _send(self, status, payload):
        body = json.dumps(payload, separators=(",", ":")).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/health":
            self._send(200, {"status": "UP"})
        else:
            self._send(404, {"error": "not_found"})

    def do_POST(self):
        supplied = self.headers.get("X-Internal-Token", "")
        authorized = hmac.compare_digest(supplied, EXPECTED_TOKEN)
        if self.path == "/__harness/auth-check":
            if authorized:
                print("AUTH_PROBE_ACCEPTED", flush=True)
                self._send(200, {"authenticated": True})
            else:
                print("AUTH_PROBE_REJECTED", flush=True)
                self._send(401, {"error": "unauthorized"})
            return
        if self.path != "/ml/chat/classify":
            self._send(404, {"error": "not_found"})
            return
        if not authorized:
            print("CLASSIFY_AUTH_REJECTED", flush=True)
            self._send(401, {"error": "unauthorized"})
            return
        length = int(self.headers.get("Content-Length", "0"))
        payload = json.loads(self.rfile.read(length).decode("utf-8"))
        if not isinstance(payload, dict) or not isinstance(payload.get("message"), str):
            self._send(422, {"error": "invalid_request"})
            return
        self._send(200, {
            "intent": "GENERAL_VENUE_INFORMATION",
            "confidence": 0.99,
            "requiresLlm": False,
            "modelVersion": "d8-test-stub"
        })

    def log_message(self, fmt, *args):
        return

class Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, required=True)
    args = parser.parse_args()
    with Server(("127.0.0.1", args.port), Handler) as server:
        print("STUB_READY", flush=True)
        server.serve_forever()
