"""Mobile sidebar boundaries, including paging past internal-only pages."""

from concurrent.futures import Future
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from thread_gateway import Session
from thread_visibility import hidden_from_thread_list


class Client:
    def __init__(self):
        self.messages = []

    def send(self, message):
        self.messages.append(message)


class Backend:
    closed = False

    def __init__(self, responses):
        self.responses = iter(responses)
        self.queries = []

    def request(self, method, params):
        self.queries.append((method, params))
        future = Future()
        future.set_result(next(self.responses))
        return future


class ThreadVisibilityChecks(unittest.TestCase):
    def session(self, responses):
        client = Client()
        session = Session(client, {})
        backend = Backend(responses)
        session.backends["mobile"] = backend
        return session, backend, client

    def test_internal_sources_are_hidden_without_title_matching(self):
        for row in (
            {"ephemeral": True}, {"source": {"subAgent": {}}},
            {"threadSource": "subagent"}, {"attachedThreadParentId": "manager"},
            {"modelProvider": "future_fixture_v2"}, {"modelProvider": "fixture"},
            {"modelProvider": "question_fixture"},
            {"cwd": "/repo/codex/inspection-live-abcdefgh/runtime/chat"},
            {"cwd": "/repo/codex/task-monitor/runtime/review"},
            {"cwd": "/repo/codex/task-monitor/runtime/inspectors/job"},
        ):
            with self.subTest(row=row):
                self.assertTrue(hidden_from_thread_list(row))
        for row in (
            {"title": "READY_INSPECTION_FIXTURE", "modelProvider": "openai"},
            {"title": "English title", "forkedFromId": "parent", "parentThreadId": "parent"},
            {"cwd": "/repo/codex/docs", "modelProvider": "my-fixtures-provider"},
            {"cwd": "/repo/codex/my-monitor-live-notes"},
            {"cwd": "/repo/codex/question-policy-notes"},
            {},
        ):
            with self.subTest(row=row):
                self.assertFalse(hidden_from_thread_list(row))

    def test_first_page_skips_internal_pages_and_preserves_order_and_cursor(self):
        public = [{"id": "one", "name": "English title"}, {"id": "two"}]
        session, backend, client = self.session([
            {"result": {"data": [{"modelProvider": "new_fixture"}], "nextCursor": "p2"}},
            {"result": {"data": [{"ephemeral": True}], "nextCursor": "p3"}},
            {"result": {"data": [public[0], {"source": {"subAgent": {}}}, public[1]], "nextCursor": "p4", "extra": 42}},
        ])
        params = {"limit": 50, "archived": False, "modelProviders": [], "sortKey": "updated_at"}
        session.list_threads(99, params)
        self.assertEqual(client.messages, [{"id": 99, "result": {"data": public, "nextCursor": "p4", "extra": 42}}])
        self.assertNotIn("cursor", params)
        self.assertEqual([q[1].get("cursor") for q in backend.queries], [None, "p2", "p3"])
        self.assertTrue(all(q[1]["limit"] == 50 for q in backend.queries))

    def test_empty_final_page_is_returned(self):
        session, _, client = self.session([{"result": {"data": [{"ephemeral": True}], "nextCursor": None}}])
        session.list_threads(1, {})
        self.assertEqual(client.messages, [{"id": 1, "result": {"data": [], "nextCursor": None}}])

    def test_explicit_attached_worker_query_is_preserved(self):
        page = {"data": [{"modelProvider": "fixture", "ephemeral": True}], "nextCursor": "p2"}
        session, backend, client = self.session([{"result": page}])
        session.list_threads(1, {"attachedToThreadId": "manager"})
        self.assertEqual(client.messages, [{"id": 1, "result": page}])
        self.assertEqual(len(backend.queries), 1)

    def test_upstream_errors_are_preserved(self):
        error = {"code": -32602, "message": "invalid cursor"}
        session, _, client = self.session([{"error": error}])
        session.list_threads(1, {})
        self.assertEqual(client.messages, [{"id": 1, "error": error}])

    def test_cursor_cycles_fail_instead_of_hanging(self):
        session, backend, client = self.session([
            {"result": {"data": [{"ephemeral": True}], "nextCursor": "p2"}},
            {"result": {"data": [{"ephemeral": True}], "nextCursor": "p2"}},
        ])
        session.list_threads(1, {})
        self.assertIn("error", client.messages[0])
        self.assertEqual(len(backend.queries), 2)


if __name__ == "__main__":
    unittest.main()
