import hashlib
import os
from pathlib import Path
import sys
import tempfile
import unittest
import urllib.error

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import dot_bridge_client


class DotBridgeClientCheck(unittest.TestCase):
    def test_pairing_code_is_hash_only_and_key_is_never_overwritten(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "key"
            code = dot_bridge_client.pairing_code(path)
            token = path.read_text().strip()
            self.assertEqual(hashlib.sha256(token.encode()).hexdigest(), code)
            self.assertNotEqual(token, code)
            if os.name != "nt":
                self.assertEqual(path.stat().st_mode & 0o077, 0)
            with self.assertRaises(FileExistsError):
                dot_bridge_client.pairing_code(path)

    def test_endpoint_requires_plain_https_origin(self):
        self.assertEqual(dot_bridge_client.endpoint("https://example.invalid:654", "commands"),
                         "https://example.invalid:654/v1/dot-bridge/commands")
        for origin in ("http://example.invalid", "https://x:y@example.invalid", "https://example.invalid/path",
                       "https://example.invalid/?query=1"):
            with self.assertRaises(ValueError):
                dot_bridge_client.endpoint(origin, "commands")

    def test_client_never_forwards_bearer_on_redirect(self):
        request = type("Request", (), {"full_url": "https://example.invalid"})()
        with self.assertRaises(urllib.error.HTTPError):
            dot_bridge_client.NoRedirect().redirect_request(request, None, 302, "", {}, "https://other.invalid")


if __name__ == "__main__":
    unittest.main()
