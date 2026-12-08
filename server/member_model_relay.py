"""Narrow Responses API relay for isolated Andri member app-servers.

The relay has a fixed upstream and keeps the owner's provider credential in a
separate service process. It accepts only local connections and forwards model
API traffic without logging headers or bodies.
"""

from __future__ import annotations

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import http.client
import os
import ssl
from urllib.parse import urlsplit


UPSTREAM_HOST = "www.wyy22.com"
UPSTREAM_PREFIX = "/v1"
PORT = 18081
MAX_REQUEST_BYTES = 128 * 1024 * 1024


class RelayHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"
    server_version = "AndriModelRelay/1"
    sys_version = ""

    def log_message(self, _format, *args):
        # Request paths and provider responses can contain user data. Keep the
        # service journal free of request metadata and credentials.
        return

    def do_GET(self):
        self._forward()

    def do_POST(self):
        self._forward()

    def _reply(self, status: int, message: bytes):
        self.send_response(status)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(message)))
        self.send_header("Connection", "close")
        self.end_headers()
        try:
            self.wfile.write(message)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _forward(self):
        api_key = os.environ.get("WYY22_API_KEY", "").strip()
        if not api_key:
            self._reply(503, b"Model relay is not configured\n")
            return

        parsed = urlsplit(self.path)
        if (parsed.scheme or parsed.netloc or
                parsed.path not in {"/v1/responses", "/v1/models"} or
                "\x00" in self.path):
            self._reply(404, b"Unsupported model API path\n")
            return
        if self.command not in {"GET", "POST"} or (parsed.path == "/v1/models" and self.command != "GET") or (
                parsed.path == "/v1/responses" and self.command != "POST"):
            self._reply(405, b"Unsupported method\n")
            return

        length_value = self.headers.get("Content-Length", "0")
        try:
            length = int(length_value)
        except ValueError:
            self._reply(400, b"Invalid content length\n")
            return
        if length < 0 or length > MAX_REQUEST_BYTES:
            self._reply(413, b"Request too large\n")
            return

        body = self.rfile.read(length) if length else None
        if length and len(body) != length:
            self._reply(400, b"Incomplete request body\n")
            return

        connection = None
        response_started = False
        try:
            connection = http.client.HTTPSConnection(
                UPSTREAM_HOST, timeout=180, context=ssl.create_default_context())
            path = parsed.path + (("?" + parsed.query) if parsed.query else "")
            headers = {
                "Authorization": "Bearer " + api_key,
                "Accept": self.headers.get("Accept", "application/json"),
                "Accept-Encoding": "identity",
                "User-Agent": "AndriMemberModelRelay/1",
            }
            for name in ("Content-Type", "OpenAI-Beta"):
                value = self.headers.get(name)
                if value:
                    headers[name] = value
            connection.request(self.command, path, body=body, headers=headers)
            response = connection.getresponse()
            self.send_response(response.status, response.reason)
            for name, value in response.getheaders():
                lowered = name.lower()
                if lowered in {"content-type", "content-length", "cache-control",
                               "retry-after", "openai-version", "openai-processing-ms",
                               "x-request-id", "www-authenticate"}:
                    self.send_header(name, value)
            self.send_header("Connection", "close")
            self.end_headers()
            response_started = True
            while True:
                chunk = response.read(64 * 1024)
                if not chunk:
                    break
                self.wfile.write(chunk)
            self.wfile.flush()
        except (OSError, http.client.HTTPException, ssl.SSLError):
            # Do not reflect upstream exception strings; they can include
            # credential-bearing URLs or request details.
            if not response_started:
                try:
                    if not self.wfile.closed:
                        self._reply(502, b"Model provider is temporarily unavailable\n")
                except (BrokenPipeError, ConnectionResetError):
                    pass
        finally:
            if connection is not None:
                connection.close()


def main():
    if not os.environ.get("WYY22_API_KEY", "").strip():
        raise SystemExit("WYY22_API_KEY is required")
    server = ThreadingHTTPServer(("127.0.0.1", PORT), RelayHandler)
    server.daemon_threads = True
    server.serve_forever(poll_interval=0.5)


if __name__ == "__main__":
    main()
