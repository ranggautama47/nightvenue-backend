import json
import os
from http.server import BaseHTTPRequestHandler, HTTPServer

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        request_id = self.path.rsplit('/', 1)[-1].split('?', 1)[0]
        result = {
            'id': request_id,
            'reference_id': os.environ['MOCK_REFERENCE_ID'],
            'status': 'SUCCEEDED',
            'request_amount': 10000,
            'currency': 'IDR',
            'country': 'ID',
            'channel_code': 'QRIS',
            'type': 'PAY',
            'payment_id': os.environ['MOCK_PROVIDER_PAYMENT_ID'],
        }
        body = json.dumps(result).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)
        with open('/tmp/phase11-mock.log', 'a') as log:
            log.write('GET ' + self.path + ' status=200\n')
        print('GET', self.path, 'status=200', flush=True)
    def log_message(self, *_):
        pass

HTTPServer(('0.0.0.0', 8001), Handler).serve_forever()
