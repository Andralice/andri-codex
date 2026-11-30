"""Cross-backend running status without acquiring the other writer's threads."""

from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from thread_gateway import Session


class RunningThreadDiscoveryChecks(unittest.TestCase):
    def test_running_desktop_thread_on_later_loaded_page_is_reported_active(self):
        calls = []
        class Desktop:
            closed = False
            def call(self, method, params, timeout=20):
                calls.append((method, params))
                if method == "thread/loaded/list":
                    return ({"data": ["unrelated"], "nextCursor": "page2"} if not params["cursor"]
                            else {"data": ["desktop-task"], "nextCursor": None})
                return {"thread": {"status": {"type": "active", "activeFlags": ["waitingOnUserInput"]}}}
        session = Session(None, {"mobile": "mobile", "desktop": "desktop"})
        session.backends["desktop"] = Desktop()
        rows = [{"id": "desktop-task", "status": {"type": "notLoaded"}, "name": "Original"},
                {"id": "mobile-task", "status": {"type": "active"}}]
        updated = session.live_thread_statuses(rows)
        self.assertEqual(updated[0]["status"], {"type": "active", "activeFlags": ["waitingOnUserInput"]})
        self.assertEqual(updated[0]["name"], "Original")
        self.assertEqual(updated[1], rows[1])
        self.assertEqual(rows[0]["status"]["type"], "notLoaded")
        self.assertEqual(session.owners, {})
        self.assertEqual([c[0] for c in calls], ["thread/loaded/list", "thread/loaded/list", "thread/read"])
        self.assertFalse(calls[-1][1]["includeTurns"])

    def test_optional_desktop_failure_keeps_mobile_list_available(self):
        class Offline:
            closed = False
            def call(self, *args, **kwargs):
                raise ConnectionError("offline")
        session = Session(None, {"mobile": "mobile", "desktop": "desktop"})
        session.backends["desktop"] = Offline()
        rows = [{"id": "a", "status": {"type": "idle"}}]
        self.assertEqual(session.live_thread_statuses(rows), rows)
        self.assertEqual(session.owners, {})

    def test_optional_backend_handshake_uses_the_same_short_status_budget(self):
        session = Session(None, {"mobile": "mobile", "desktop": "desktop"})
        rows = [{"id": "a", "status": {"type": "notLoaded"}}]
        with patch("thread_gateway.Backend", side_effect=TimeoutError("unavailable")) as backend:
            self.assertEqual(session.live_thread_statuses(rows), rows)
        self.assertGreater(backend.call_args.kwargs["timeout"], 0)
        self.assertLessEqual(backend.call_args.kwargs["timeout"], 2)

    def test_idle_desktop_does_not_overwrite_mobile_state(self):
        class Desktop:
            closed = False
            def call(self, method, params, timeout=20):
                if method == "thread/loaded/list":
                    return {"data": ["a", "b"], "nextCursor": None}
                return {"thread": {"status": {"type": "idle"}}}
        session = Session(None, {"mobile": "mobile", "desktop": "desktop"})
        session.backends["desktop"] = Desktop()
        rows = [{"id": "a", "status": {"type": "idle"}}, {"id": "b", "status": {"type": "active"}}]
        self.assertEqual(session.live_thread_statuses(rows), rows)


if __name__ == "__main__":
    unittest.main()
