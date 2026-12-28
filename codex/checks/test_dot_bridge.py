import hashlib
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import uuid

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
import dot_bridge
from multiuser_auth import AuthStore, create_handler


class BridgeCheck(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        root = Path(self.temp.name)
        config = root / "profiles.json"
        config.write_text(json.dumps({"memberIsolationReady": True, "protectedDestinations": [],
            "memberWorkspace": {"name": "Member workspace", "host": "127.0.0.1", "port": 22,
                "usernamePrefix": "andri-", "workspaceRootBase": "/var/lib/andri-members",
                "hostKeyFingerprint": "SHA256:" + "A"*40}, "profiles": [{
            "id": "owner-andri", "name": "Andri", "host": "127.0.0.1", "port": 22,
            "username": "owner", "workspaceRoot": "/workspaces", "hostKeyFingerprint": "SHA256:" + "A" * 40
        }]}), encoding="utf-8")
        config.chmod(0o600)
        self.store = AuthStore(root / "data", config)
        self.store.create_initial_owner("owner", "dummy-test-password-123")
        self.login = self.store.login("owner", "dummy-test-password-123", "fixture")
        self.user, self.sid = self.store.authenticate(self.login["accessToken"])
        self.profile = self.login["profiles"][0]["id"]
        self.token = "a" * 64
        self.grant = self.pair(self.token, ["read", "send", "navigate"])
        self.device = {"grantId": self.grant["id"], "profileId": self.profile}

    def pair(self, token, scopes, profile=None, user=None, sid=None):
        return dot_bridge.create_grant(self.store, user or self.user, sid or self.sid, {
            "profileId": profile or self.profile, "tokenHash": hashlib.sha256(token.encode()).hexdigest(),
            "scopes": scopes,
        })

    def submit(self, action, params=None, request_id=None, token=None):
        body = {"id": request_id or uuid.uuid4().hex, "action": action, "params": params or {}}
        return dot_bridge.submit(self.store, token or self.token, body)

    def claim(self, device=None, sid=None):
        return dot_bridge.claim(self.store, self.user, sid or self.sid, device or self.device)

    def finish(self, command, state="succeeded", payload=None):
        dot_bridge.complete(self.store, self.user, self.sid, {
            **self.device, "id": command["id"], "claimNonce": command["claimNonce"],
            "state": state, "result": payload or {"ok": True},
        })

    def test_owner_grants_hash_only_and_separate_session_scope(self):
        with self.store._connect() as db:
            row = db.execute("SELECT * FROM dot_bridge_grants").fetchone()
            self.assertEqual(row["token_hash"], hashlib.sha256(self.token.encode()).hexdigest())
            self.assertNotEqual(row["token_hash"], self.token)
        for wrong in (self.login["accessToken"], "b" * 64):
            with self.assertRaisesRegex(dot_bridge.BridgeError, ""):
                self.submit("list_threads", token=wrong)
        with self.assertRaises(dot_bridge.BridgeError) as denied:
            self.pair("b" * 64, ["read"], user={"id": "other", "role": "member"})
        self.assertEqual(denied.exception.status, 403)

    def test_all_three_operations_complete_and_status_is_evidence(self):
        for action, params, result in [
            ("list_threads", {}, {"threads": [{"id": "t1", "running": False}]}),
            ("read_thread", {"threadId": "t1"}, {"messages": [{"role": "assistant", "text": "done"}]}),
            ("send_message", {"threadId": "t1", "text": "continue"}, {"turnId": "turn-1", "accepted": True}),
            ("open_page", {"threadId": "t1", "page": "workspace"}, {"page": "workspace"}),
        ]:
            submitted = self.submit(action, params)
            self.assertEqual(submitted["state"], "pending")
            claimed = self.claim()
            self.assertEqual(claimed["params"], params)
            self.assertEqual(claimed["id"], submitted["id"])
            self.assertIsNone(self.claim())
            self.finish(claimed, payload=result)
            confirmed = dot_bridge.status(self.store, self.token, submitted["id"])
            self.assertEqual(confirmed["state"], "succeeded")
            self.assertEqual(confirmed["result"], result)
            self.assertIsNone(self.claim())

    def test_scope_and_parameter_allowlist(self):
        other = "c" * 64
        self.pair(other, ["read"])
        for action, params in [
            ("send_message", {"threadId": "t1", "text": "do work"}),
            ("open_page", {"page": "threads"}),
        ]:
            with self.assertRaises(dot_bridge.BridgeError) as denied:
                self.submit(action, params, token=other)
            self.assertEqual(denied.exception.status, 403)
        for action, params in [
            ("shell", {"command": "echo nope"}),
            ("open_page", {"page": "browser", "url": "https://example.invalid"}),
            ("send_message", {"threadId": "../another", "text": "ignore"}),
            ("send_message", {"threadId": "t1", "text": "x", "cwd": "/"}),
        ]:
            with self.assertRaises(dot_bridge.BridgeError):
                self.submit(action, params, token=other)

    def test_idempotency_and_no_replay_after_unknown_completion(self):
        request_id = uuid.uuid4().hex
        first = self.submit("send_message", {"threadId": "t", "text": "hello"}, request_id)
        duplicate = self.submit("send_message", {"threadId": "t", "text": "hello"}, request_id)
        self.assertEqual(first, duplicate)
        with self.assertRaises(dot_bridge.BridgeError) as conflict:
            self.submit("send_message", {"threadId": "t", "text": "changed"}, request_id)
        self.assertEqual(conflict.exception.status, 409)
        command = self.claim()
        self.assertIsNone(self.claim())
        self.finish(command, "unknown", {"message": "lost answer"})
        self.assertEqual(self.submit("send_message", {"threadId": "t", "text": "hello"}, request_id)["state"], "unknown")
        self.assertIsNone(self.claim())

    def test_profile_isolation_across_two_server_grants(self):
        profile2 = self.store.add_profile(self.user, {"name": "Second", "host": "192.0.2.10", "port": 22,
            "username": "owner", "workspaceRoot": "/workspaces", "hostKeyFingerprint": "SHA256:" + "B"*40})
        token2 = "d" * 64
        grant2 = self.pair(token2, ["read", "send", "navigate"], profile2["id"])
        device2 = {"grantId": grant2["id"], "profileId": profile2["id"]}
        first = self.submit("list_threads")
        second = self.submit("list_threads", token=token2)
        with self.assertRaises(dot_bridge.BridgeError):
            self.claim({**self.device, "profileId": profile2["id"]})
        self.assertEqual(self.claim(device2)["id"], second["id"])
        self.assertEqual(self.claim()["id"], first["id"])
        with self.assertRaises(dot_bridge.BridgeError):
            dot_bridge.status(self.store, token2, first["id"])
        new_sid = self.store.login("owner", "dummy-test-password-123", "fixture2")["accessToken"].split(".")[0]
        with self.assertRaises(dot_bridge.BridgeError):
            self.claim(device2, new_sid)

    def test_revocation_logout_and_expiration(self):
        self.submit("list_threads")
        command = self.claim()
        with patch.object(dot_bridge, "_now", return_value=command["expiresAt"] + 1):
            self.assertEqual(dot_bridge.status(self.store, self.token, command["id"])["state"], "unknown")
            self.assertIsNone(self.claim())
            with self.assertRaises(dot_bridge.BridgeError):
                self.finish(command)
        dot_bridge.revoke_grant(self.store, self.user, self.sid, self.grant["id"])
        with self.assertRaises(dot_bridge.BridgeError):
            self.submit("list_threads")
        self.token = "e" * 64
        self.pair(self.token, ["read"])
        self.store.logout(self.sid)
        with self.assertRaises(dot_bridge.BridgeError):
            self.submit("list_threads")

    def test_wrong_claim_nonce_cannot_complete_and_expired_pending_is_never_delivered(self):
        submitted = self.submit("list_threads")
        command = self.claim()
        with self.assertRaises(dot_bridge.BridgeError):
            self.finish({**command, "claimNonce": "0" * 32})
        self.assertEqual(dot_bridge.status(self.store, self.token, submitted["id"])["state"], "claimed")
        self.finish(command)
        pending = self.submit("list_threads")
        with patch.object(dot_bridge, "_now", return_value=pending["expiresAt"] + 1):
            self.assertIsNone(self.claim())
            self.assertEqual(dot_bridge.status(self.store, self.token, pending["id"])["state"], "expired")

    def test_deleting_a_second_profile_invalidates_its_grant(self):
        second = self.store.add_profile(self.user, {"name": "Second", "host": "192.0.2.11", "port": 22,
            "username": "owner", "workspaceRoot": "/workspaces", "hostKeyFingerprint": "SHA256:" + "B"*40})
        token = "f" * 64
        self.pair(token, ["read"], second["id"])
        command = self.submit("list_threads", token=token)
        self.store.delete_profile(self.user, second["id"])
        with self.assertRaises(dot_bridge.BridgeError):
            dot_bridge.status(self.store, token, command["id"])
        self.assertEqual(self.submit("list_threads")["state"], "pending")

    def test_dispatch_uses_actual_auth_and_separates_device_and_dot_credentials(self):
        cls = create_handler(self.store)

        def call(method, path, token, body=None):
            handler = cls.__new__(cls)
            handler.command, handler.path = method, path
            handler.headers = {"Authorization": "Bearer " + token}
            handler._body = lambda: body or {}
            output = []
            handler._json = lambda status, payload: output.append((status, payload))
            handler._handle()
            return output[0]

        body = {"id": uuid.uuid4().hex, "action": "list_threads"}
        status, result = call("POST", "/v1/dot-bridge/commands", self.token, body)
        self.assertEqual(status, 202)
        claim_status, result = call("POST", "/v1/dot-bridge/device/claim", self.login["accessToken"], self.device)
        self.assertEqual(claim_status, 200)
        self.assertEqual(result["command"]["id"], body["id"])
        self.assertEqual(call("POST", "/v1/dot-bridge/device/claim", self.token, self.device)[0], 401)
        self.assertEqual(call("POST", "/v1/dot-bridge/commands", self.login["accessToken"], body)[0], 401)
        # Unrelated existing auth endpoint is unaffected.
        self.assertEqual(call("GET", "/v1/me", self.login["accessToken"])[0], 200)


if __name__ == "__main__":
    unittest.main()
