import tempfile
import sys
import time
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from scheduled_tasks import (ScheduleError, ScheduleStore, ScheduledTaskRunner,
                            _next_daily, api, validate_thread)


class FakeBackends:
    def __init__(self):
        self.turns = []
        self.thread = {"id": "thread-1", "name": "持久会话", "ephemeral": False,
                       "status": {"type": "idle"}}

    def __call__(self, endpoint):
        return FakeRpc(self)


class FakeRpc:
    def __init__(self, backends):
        self.backends = backends

    def __enter__(self):
        return self

    def __exit__(self, *_):
        return False

    def call(self, method, params):
        if method == "thread/read":
            return {"thread": dict(self.backends.thread)}
        if method == "thread/loaded/list":
            return {"data": [], "nextCursor": None}
        if method == "thread/resume":
            return {"thread": dict(self.backends.thread)}
        if method == "thread/queue/list":
            return {"data": []}
        if method == "thread/turns/list":
            return {"data": list(reversed(self.backends.turns[:params["limit"]])), "nextCursor": None}
        if method == "turn/start":
            text = params["input"][0]["text"]
            turn = {"id": "turn-1", "status": "inProgress", "items": [
                {"type": "userMessage", "content": [{"type": "text", "text": text}]}]}
            self.backends.turns.insert(0, turn)
            self.backends.thread["status"] = {"type": "active"}
            return {"turn": {"id": turn["id"]}}
        raise AssertionError(f"Unexpected RPC method: {method}")


class ScheduledTasksCheck(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(dir=Path(__file__).resolve().parents[1])
        self.runtime = Path(self.tmp.name)
        self.config = {"runtime": str(self.runtime), "sockets": ["desktop", "mobile"],
                       "monitor_socket": "desktop"}
        self.backends = FakeBackends()

    def tearDown(self):
        self.tmp.cleanup()

    def test_create_rejects_ephemeral_threads_and_keeps_timezone(self):
        run_at = time.time() + 600
        result = api(self.runtime, self.config, "andri/schedules/create", {
            "threadId": "thread-1", "prompt": "检查日报", "runAt": run_at,
            "timezone": "America/Los_Angeles", "repeatDaily": True, "title": "检查日报",
        }, self.backends)
        self.assertTrue(result["saved"])
        self.assertTrue(result["item"]["repeat_daily"])
        self.assertEqual("America/Los_Angeles", result["item"]["timezone"])
        self.backends.thread["ephemeral"] = True
        with self.assertRaises(ScheduleError) as error:
            validate_thread(self.config, "thread-1", self.backends)
        self.assertEqual("ephemeral_unsupported", error.exception.code)

    def test_due_idle_task_starts_once_and_completion_marks_it_done(self):
        store = ScheduleStore(self.runtime)
        due = time.time() + 600
        task = store.create("thread-1", "按时检查日报", due, "UTC", False, "检查日报")
        store.close()
        runner = ScheduledTaskRunner(self.config, self.backends)
        runner.tick(now=due + 1)
        store = ScheduleStore(self.runtime)
        row = store.db.execute("SELECT * FROM scheduled_tasks WHERE id=?", (task["id"],)).fetchone()
        self.assertEqual("running", row["state"])
        self.assertEqual("turn-1", row["active_turn_id"])
        self.assertIn(row["marker"], self.backends.turns[0]["items"][0]["content"][0]["text"])
        self.assertEqual(1, len(self.backends.turns))
        self.backends.turns[0]["status"] = "completed"
        runner.tick(now=due + 2)
        row = store.db.execute("SELECT * FROM scheduled_tasks WHERE id=?", (task["id"],)).fetchone()
        self.assertEqual("completed", row["state"])
        store.close()

    def test_daily_schedule_advances_by_local_wall_clock_across_dst(self):
        from datetime import datetime
        from zoneinfo import ZoneInfo
        zone = ZoneInfo("America/Los_Angeles")
        due = datetime(2027, 3, 13, 9, 0, tzinfo=zone).timestamp()
        now = datetime(2027, 3, 14, 8, 0, tzinfo=zone).timestamp()
        next_run = datetime.fromtimestamp(_next_daily(due, "America/Los_Angeles", "09:00", now), zone)
        self.assertEqual((2027, 3, 14, 9, 0), (next_run.year, next_run.month, next_run.day, next_run.hour, next_run.minute))


if __name__ == "__main__":
    unittest.main()
