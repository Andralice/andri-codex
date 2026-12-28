#!/usr/bin/env python3
"""Small HTTPS client for an explicitly paired Andri server profile."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import ssl
import urllib.error
import urllib.parse
import urllib.request
import uuid


def pairing_code(token_file):
    """Create a secret locally; share only its SHA-256 as the owner pairing code."""
    token = secrets.token_hex(32)
    fd = os.open(token_file, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w", encoding="ascii") as out:
        out.write(token + "\n")
    return hashlib.sha256(token.encode("ascii")).hexdigest()


def endpoint(base, suffix):
    parsed = urllib.parse.urlsplit(base)
    if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment or parsed.path not in ("", "/"):
        raise ValueError("Use the verified HTTPS origin, not a URL with credentials or a path")
    return base.rstrip("/") + "/v1/dot-bridge/" + suffix


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise urllib.error.HTTPError(req.full_url, code, "Redirect refused", headers, fp)


def request(base, token_file, method, suffix, payload=None, ca=None):
    path = Path(token_file)
    if os.name != "nt" and path.stat().st_mode & 0o077:
        raise ValueError("Token file must be private (chmod 600)")
    token = path.read_text(encoding="ascii").strip()
    if not re.fullmatch(r"[0-9a-f]{64}", token):
        raise ValueError("Invalid local bridge token")
    req = urllib.request.Request(endpoint(base, suffix),
        data=None if payload is None else json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={"Authorization": "Bearer " + token, "Content-Type": "application/json"}, method=method)
    opener = urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=ssl.create_default_context(cafile=ca)))
    with opener.open(req, timeout=15) as response:
        return json.loads(response.read(64 * 1024))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--token-file", required=True, help="Private, profile-specific token file")
    parser.add_argument("--base", help="Verified HTTPS auth service origin")
    parser.add_argument("--ca", help="Optional verified CA PEM for an Andri private certificate")
    sub = parser.add_subparsers(dest="mode", required=True)
    sub.add_parser("pair-code", help="Generate a one-time owner pairing code")
    submit = sub.add_parser("submit")
    submit.add_argument("action", choices=("list_threads", "read_thread", "send_message", "open_page"))
    submit.add_argument("--id", required=True, help="Persist this client request ID before submitting; reuse for the same intent only")
    submit.add_argument("--params", default="{}", help="JSON object, passed as data")
    check = sub.add_parser("status")
    check.add_argument("id")
    if len(os.sys.argv) > 1 and os.sys.argv[1] == "--new-id":
        print(uuid.uuid4().hex)
        return
    args = parser.parse_args()
    if args.mode == "pair-code":
        print(pairing_code(args.token_file))
        return
    if not args.base:
        parser.error("--base is required for submitting or reading a request")
    if not re.fullmatch(r"[0-9a-f]{32}", args.id):
        parser.error("id must be a 32-character lowercase hex string")
    if args.mode == "submit":
        value = request(args.base, args.token_file, "POST", "commands", {
            "id": args.id, "action": args.action, "params": json.loads(args.params)
        }, args.ca)
    else:
        value = request(args.base, args.token_file, "GET", "commands/" + args.id, ca=args.ca)
    print(json.dumps(value, ensure_ascii=False))


if __name__ == "__main__":
    main()
