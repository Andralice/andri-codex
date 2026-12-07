#!/usr/bin/env python3
"""Authenticated local API and HTTP CONNECT bridge for the 82 Xray service."""
import base64
import hmac
import ipaddress
import json
import os
import select
import socket
import subprocess
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = os.environ["RELAY_API_TOKEN"].encode()
API_HOST, API_PORT = "127.0.0.1", 18082
VPN_PROXY = ("127.0.0.1", 10809)
VPN_SERVICE = "v2rayn-on-demand.service"
VPN_CONTROL = "/usr/local/sbin/v2rayn-on-demand"


def public_target(authority):
    host, sep, port_text = authority.rpartition(":")
    if not sep or not host or not port_text.isdigit():
        raise ValueError("CONNECT target must be host:port")
    host = host.strip("[]")
    port = int(port_text)
    if not 1 <= port <= 65535:
        raise ValueError("invalid port")
    try:
        addresses = [ipaddress.ip_address(host)]
    except ValueError:
        addresses = [ipaddress.ip_address(x[4][0]) for x in socket.getaddrinfo(host, port, type=socket.SOCK_STREAM)]
    if not addresses or any(not address.is_global for address in addresses):
        raise ValueError("private or non-public destination denied")
    return host, port


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "82Relay"

    def authorized(self):
        value = self.headers.get("Authorization", "")
        if value.startswith("Bearer "):
            supplied = value[7:].encode()
        else:
            value = self.headers.get("Proxy-Authorization", "")
            try:
                scheme, encoded = value.split(" ", 1)
                supplied = base64.b64decode(encoded, validate=True).split(b":", 1)[1] if scheme.lower() == "basic" else b""
            except (ValueError, IndexError):
                supplied = b""
        return hmac.compare_digest(supplied, TOKEN)

    def send_json(self, code, data):
        body = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/healthz":
            return self.send_json(200, {"ok": True})
        if not self.authorized():
            return self.send_json(401, {"error": "unauthorized"})
        if self.path != "/api/vpn/status":
            return self.send_json(404, {"error": "not found"})
        active = subprocess.run(["systemctl", "is-active", VPN_SERVICE], capture_output=True, text=True).stdout.strip()
        enabled = subprocess.run(["systemctl", "is-enabled", VPN_SERVICE], capture_output=True, text=True).stdout.strip()
        return self.send_json(200, {"service": VPN_SERVICE, "active": active == "active", "enabled": enabled == "enabled", "socks5": "127.0.0.1:10808", "http": "127.0.0.1:10809"})

    def do_POST(self):
        if not self.authorized():
            return self.send_json(401, {"error": "unauthorized"})
        if self.headers.get("Content-Length", "0") != "0":
            self.close_connection = True
            return self.send_json(400, {"error": "request body not supported"})
        actions = {"/api/vpn/start": "start", "/api/vpn/stop": "stop"}
        action = actions.get(self.path)
        if not action:
            return self.send_json(404, {"error": "not found"})
        try:
            result = subprocess.run(["sudo", "-n", VPN_CONTROL, action], capture_output=True, text=True, timeout=120)
        except subprocess.TimeoutExpired:
            return self.send_json(504, {"error": "operation timed out"})
        if result.returncode:
            return self.send_json(502, {"error": "VPN service operation failed"})
        return self.do_GET_status()

    def do_GET_status(self):
        active = subprocess.run(["systemctl", "is-active", VPN_SERVICE], capture_output=True, text=True).stdout.strip()
        enabled = subprocess.run(["systemctl", "is-enabled", VPN_SERVICE], capture_output=True, text=True).stdout.strip()
        return self.send_json(200, {"service": VPN_SERVICE, "active": active == "active", "enabled": enabled == "enabled"})

    def do_CONNECT(self):
        if not self.authorized():
            self.send_response(407, "Proxy Authentication Required")
            self.send_header("Proxy-Authenticate", 'Basic realm="82 relay"')
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        try:
            public_target(self.path)
            upstream = socket.create_connection(VPN_PROXY, timeout=10)
            upstream.sendall(f"CONNECT {self.path} HTTP/1.1\r\nHost: {self.path}\r\n\r\n".encode("ascii"))
            response = b""
            while b"\r\n\r\n" not in response and len(response) < 16384:
                chunk = upstream.recv(4096)
                if not chunk:
                    raise OSError("upstream closed")
                response += chunk
            header, extra = response.split(b"\r\n\r\n", 1)
            if not header.split(b"\r\n", 1)[0].split()[1:2] == [b"200"]:
                upstream.close()
                self.send_error(502, "VPN upstream rejected destination")
                return
            self.send_response(200, "Connection Established")
            self.end_headers()
            if extra:
                self.connection.sendall(extra)
            self.connection.setblocking(False)
            upstream.setblocking(False)
            sockets = (self.connection, upstream)
            while True:
                ready, _, _ = select.select(sockets, [], [], 300)
                if not ready:
                    break
                for source in ready:
                    data = source.recv(65536)
                    if not data:
                        return
                    (upstream if source is self.connection else self.connection).sendall(data)
        except (ValueError, OSError, IndexError, UnicodeError):
            try:
                self.send_error(502, "relay unavailable or destination denied")
            except OSError:
                pass
        finally:
            try:
                upstream.close()
            except (UnboundLocalError, OSError):
                pass

    def log_message(self, fmt, *args):
        # Do not log request headers, tokens, or destination query data.
        super().log_message("%s", args[1] if len(args) > 1 else "request")


class Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True


if __name__ == "__main__":
    Server((API_HOST, API_PORT), Handler).serve_forever()

