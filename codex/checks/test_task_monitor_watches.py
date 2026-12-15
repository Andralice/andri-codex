import json
from pathlib import Path
import sys
import tempfile
import time
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'server'))
from task_monitor import Store
from task_monitor_watches import manage, advance
from task_monitor_inspections import request
from task_monitor_presentation import MonitorPresentation


class Watches(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory(dir=ROOT / 'codex')
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.config = {'runtime': temp.name, 'monitor_thread': 'manager'}
        (self.root / 'config.json').write_text(json.dumps(self.config))
        (self.root / 'status.json').write_text(json.dumps({'updated_at': time.time()}))
        self.db = Store(self.root / 'state.sqlite3').db
        self.addCleanup(self.db.close)
        self.observed = {}
        self.observe('V102', 'inProgress')
        self.observe('A3', 'completed')
        self.args = dict(action='create', source='V102', target='A3', focus='检查报告')

    def observe(self, tid, status, turn='1'):
        self.observed[tid] = dict(turn_id=turn, status=status)
        data = dict(title=tid, cwd=str(self.root), history_excerpt=[self.observed[tid]])
        with self.db:
            self.db.execute('INSERT OR REPLACE INTO contexts VALUES(?,?)', (tid,json.dumps(data)))

    def call(self, args):
        return manage(self.config, args, lambda _: 'user-turn')

    def notices(self):
        advance(self.db, self.config, self.observed)
        return MonitorPresentation(self.root).overview({})['inbox']['notifications']

    def test_wait_then_inspect_once_across_restart(self):
        ident = self.call(self.args)['id']
        self.assertEqual(ident, self.call(self.args)['id'])
        self.assertEqual([], self.notices())
        self.assertEqual(0, self.db.execute('SELECT count(*) FROM inspections').fetchone()[0])
        self.db.close()
        self.db = Store(self.root / 'state.sqlite3').db
        self.addCleanup(self.db.close)
        self.observe('V102','completed')
        self.assertEqual([], self.notices())
        self.notices()
        self.assertEqual(['A3'], [r[0] for r in self.db.execute('SELECT thread_id FROM inspections')])
        with self.db:
            self.db.execute("UPDATE inspections SET state='completed', report=?", (json.dumps(dict(summary='核对结果', evidence=['报告内容'])),))
        notice, = self.notices()
        self.assertEqual('watch:'+ident,notice['id'])
        self.assertIn('报告内容',notice['detail'])
        self.assertEqual('completed',self.call(dict(action='list'))[0]['state'])

    def test_cancel(self):
        ident = self.call(self.args)['id']
        self.assertTrue(self.call(dict(action='cancel', id=ident))['cancelled'])
        self.observe('V102','completed')
        self.assertEqual([],self.notices())
        self.assertEqual(0,self.db.execute('SELECT count(*) FROM inspections').fetchone()[0])

    def test_failed(self):
        self.call(self.args)
        self.observe('V102','failed')
        self.assertEqual('blocked',self.notices()[0]['status'])
        self.assertEqual(0,self.db.execute('SELECT count(*) FROM inspections').fetchone()[0])

    def test_changed_target(self):
        self.call(self.args)
        self.observe('V102','completed')
        self.observe('A3','completed','2')
        self.assertEqual('blocked', self.notices()[0]['status'])
        self.assertEqual(0,self.db.execute('SELECT count(*) FROM inspections').fetchone()[0])

    def test_watch_does_not_reuse_same_focus_normal_inspection(self):
        self.call(self.args)
        self.observe('V102','completed')
        # A normal user-requested inspection already exists for A3 with the
        # same wording. The watch must create its own durable record.
        normal = request(self.config, 'A3', '检查报告')
        self.assertTrue(normal['requested'])
        self.notices()
        rows = self.db.execute('SELECT id,focus,payload FROM inspections ORDER BY created').fetchall()
        self.assertEqual(2, len(rows))
        self.assertNotEqual(rows[0][1], rows[1][1])
        self.assertTrue(rows[1][1].startswith('[watch:'))
        self.assertEqual('检查报告', json.loads(rows[1][2])['user_focus'])
