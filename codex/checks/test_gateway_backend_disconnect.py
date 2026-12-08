"""Backend loss must invalidate the phone's loaded-thread and approval state."""
from concurrent.futures import Future
from pathlib import Path
import socket
import sys
import threading
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from thread_gateway import Backend, Session


class DisconnectCheck(unittest.TestCase):
    def setUp(self):
        self.phone, self.peer = socket.socketpair()
        self.peer.settimeout(.05)
        self.client = type("Client", (), {"sock": self.phone})()
        self.session = Session(self.client, {})

    def tearDown(self):
        self.phone.close()
        self.peer.close()

    def test_mobile_loss_invalidates_phone_even_before_ownership_is_cached(self):
        self.session.backend_disconnected("mobile")
        self.assertEqual(b"", self.peer.recv(1))

    def test_loaded_desktop_loss_invalidates_phone(self):
        self.session.owners["thread"] = "desktop"
        self.session.backend_disconnected("desktop")
        self.assertEqual(b"", self.peer.recv(1))

    def test_unused_optional_desktop_loss_keeps_mobile_connection(self):
        self.session.owners["thread"] = "mobile"
        self.session.backend_disconnected("desktop")
        self.phone.sendall(b"x")
        self.assertEqual(b"x", self.peer.recv(1))

    def test_normal_session_teardown_does_not_trigger_recovery(self):
        self.session.close()
        self.session.backend_disconnected("mobile")
        self.phone.sendall(b"x")
        self.assertEqual(b"x", self.peer.recv(1))

    def test_pending_write_fails_once_without_replay_and_closes_phone(self):
        backend_sock, backend_peer = socket.socketpair()
        self.addCleanup(backend_sock.close)
        self.addCleanup(backend_peer.close)
        rpc = type("Rpc", (), {"sock": backend_sock, "close": lambda _: backend_sock.close()})()
        backend = Backend.__new__(Backend)
        backend.session, backend.name, backend.rpc = self.session, "mobile", rpc
        backend.lock, backend.closed = threading.Lock(), False
        pending = Future()
        backend.pending = {"write-id": pending}
        backend.close()
        backend.close()
        self.assertIsInstance(pending.exception(), ConnectionError)
        self.assertIn("not replayed", str(pending.exception()))
        self.assertEqual(b"", self.peer.recv(1))


if __name__ == "__main__":
    unittest.main()
