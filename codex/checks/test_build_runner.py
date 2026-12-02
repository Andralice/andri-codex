"""Verify that different build processes really share one lock."""
from pathlib import Path
import json
import subprocess
import sys
import tempfile
import unittest

REPO = Path(__file__).resolve().parents[2]


class BuildLockCheck(unittest.TestCase):
    def test_two_build_processes_never_overlap_and_preserve_exit_code(self):
        with tempfile.TemporaryDirectory(dir=REPO / "codex", prefix="build-lock-check-") as directory:
            root = Path(directory)
            runner = root / "run.py"
            runner.write_text('''import sys
sys.path.insert(0, sys.argv[1])
from build_runner import run_locked
raise SystemExit(run_locked(sys.argv[3:], sys.argv[2]))
''')
            job = root / "job.py"
            job.write_text('''from pathlib import Path
import os,sys,time,json
p=Path(sys.argv[1])
with p.open('a') as f:
 f.write(json.dumps({'pid':os.getpid(),'event':'start'})+'\\n');f.flush()
 time.sleep(.15)
 f.write(json.dumps({'pid':os.getpid(),'event':'end'})+'\\n');f.flush()
raise SystemExit(int(sys.argv[2]))
''')
            command = [sys.executable, str(runner), str(REPO / "server"), str(root / "shared.lock"),
                       sys.executable, str(job), str(root / "events.jsonl")]
            first = subprocess.Popen([*command, "0"], stderr=subprocess.DEVNULL)
            second = subprocess.Popen([*command, "7"], stderr=subprocess.DEVNULL)
            self.assertEqual(0, first.wait(timeout=10))
            self.assertEqual(7, second.wait(timeout=10))
            events = [json.loads(line) for line in (root / "events.jsonl").read_text().splitlines()]
            self.assertEqual(["start", "end", "start", "end"], [event["event"] for event in events])
            self.assertEqual(events[0]["pid"], events[1]["pid"])
            self.assertEqual(events[2]["pid"], events[3]["pid"])


if __name__ == "__main__":
    unittest.main()
