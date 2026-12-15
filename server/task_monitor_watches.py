"""One-shot user watches. Only advance from this scan's observed turns."""
import json
import sqlite3
import time
import uuid
from pathlib import Path

from task_monitor_preferences import effective, in_scope
from task_monitor_inspections import request, InspectionSourceChanged

SCHEMA = """CREATE TABLE IF NOT EXISTS watches(
 id TEXT PRIMARY KEY, source TEXT NOT NULL, source_turn TEXT NOT NULL,
 target TEXT NOT NULL, target_turn TEXT NOT NULL, focus TEXT NOT NULL,
 title TEXT NOT NULL, authorization TEXT NOT NULL, state TEXT NOT NULL,
 updated REAL NOT NULL, message TEXT NOT NULL DEFAULT '', inspection TEXT,
 UNIQUE(source,source_turn,target,target_turn,focus,authorization))"""


def init(db):
    db.execute(SCHEMA)
    columns = {r[1] for r in db.execute("PRAGMA table_info(watches)")}
    for name in ('source_cwd', 'target_cwd', 'deadline'):
        if name not in columns:
            db.execute('ALTER TABLE watches ADD COLUMN ' + name + (' REAL' if name == 'deadline' else ' TEXT'))
    db.execute("UPDATE watches SET deadline=updated+604800 WHERE deadline IS NULL")
    db.executescript("""
        CREATE TABLE IF NOT EXISTS watch_events(
            seq INTEGER PRIMARY KEY, watch_id TEXT, state TEXT, at REAL, message TEXT);
        CREATE TRIGGER IF NOT EXISTS watch_created AFTER INSERT ON watches BEGIN
            INSERT INTO watch_events(watch_id,state,at,message) VALUES(new.id,new.state,new.updated,new.message);
        END;
        CREATE TRIGGER IF NOT EXISTS watch_changed AFTER UPDATE OF state ON watches WHEN old.state<>new.state BEGIN
            INSERT INTO watch_events(watch_id,state,at,message) VALUES(new.id,new.state,new.updated,new.message);
        END;
        CREATE TRIGGER IF NOT EXISTS watch_finished AFTER UPDATE OF state ON inspections
        WHEN new.state IN ('completed','failed','unknown','stale') BEGIN
            UPDATE watches SET state=CASE WHEN new.state='unknown' THEN 'needs_verification' ELSE new.state END,
                updated=new.updated,message=COALESCE(new.note,'')
                WHERE inspection=new.id AND state='checking';
        END;
    """)
    # An old association might point at a report predating the prerequisite.
    db.execute("""UPDATE watches SET state='blocked', inspection=NULL, message='旧版委托无法确认检查时间，请重新登记。'
                  WHERE state='checking' AND NOT EXISTS (SELECT 1 FROM inspections i
                  WHERE i.id=watches.inspection AND json_extract(i.payload,'$.watch_id')=watches.id)""")


def allowed(policy, tid, context):
    return (tid not in {policy['monitor_thread'], *policy.get('excluded_threads', [])}
            and in_scope(policy, tid, context.get('cwd')))


def manage(config, args, authorize):
    action = args['action']
    with sqlite3.connect(Path(config['runtime']) / 'state.sqlite3') as db:
        db.row_factory = sqlite3.Row
        if action == 'list':
            rows = db.execute("""SELECT w.id,w.title,source,w.source_turn,target,target_turn,w.focus,
                CASE WHEN w.state='checking' THEN i.state ELSE w.state END AS state,message,inspection,deadline
                FROM watches w LEFT JOIN inspections i ON i.id=w.inspection WHERE (? IS NULL OR w.id=?)
                ORDER BY w.state IN ('waiting','checking','paused') DESC,w.updated DESC LIMIT 50""",
                (args.get('id'), args.get('id')))
            return [dict(r) for r in rows]
        if action not in ('create', 'cancel', 'pause', 'resume'):
            raise ValueError('Invalid action')
        authorization = authorize(config)
        db.execute('BEGIN IMMEDIATE')
        if action != 'create':
            item = db.execute('SELECT * FROM watches WHERE id=?', (args.get('id'),)).fetchone()
            state = {'cancel':'cancelled', 'pause':'paused', 'resume':'checking' if item and item['inspection'] else 'waiting'}[action]
            valid = ('paused',) if action == 'resume' else (('waiting','checking','paused') if action == 'cancel' else ('waiting','checking'))
            changed = bool(item and item['state'] in valid)
            if changed and item['inspection']:
                next_state = 'pending' if action == 'resume' else state
                inspection_state = db.execute('SELECT state FROM inspections WHERE id=?', (item['inspection'],)).fetchone()
                if inspection_state and inspection_state['state'] in ('pending','paused','creating','starting'):
                    changed = bool(db.execute("""UPDATE inspections SET state=?,updated=?
                        WHERE id=? AND state IN ('pending','paused','creating','starting')""", (next_state,time.time(),item['inspection'])).rowcount)
            if changed:
                db.execute('UPDATE watches SET state=?,updated=? WHERE id=?', (state,time.time(),item['id']))
            return {'saved':changed, 'cancelled':changed and action=='cancel',
                    'state':state if changed else (item['state'] if item else None)}
        policy = effective(config)
        if not policy.get('enabled', True):
            return {'saved': False, 'reason': '监控已暂停'}
        source = args.get('source')
        target = args.get('target') or source
        focus = args.get('focus', '')
        if not isinstance(focus, str) or not 1 <= len(focus.strip()) <= 4000:
            raise ValueError('Missing inspection focus')
        prior = db.execute("SELECT id,state FROM watches WHERE authorization=? AND source=? AND target=? AND focus=?",
                           (authorization,source,target,focus.strip())).fetchone()
        if prior:
            return {'saved': prior['state'] in ('waiting','checking'), **dict(prior)}
        def latest(tid):
            row = db.execute('SELECT payload FROM contexts WHERE thread_id=?', (tid,)).fetchone()
            context = json.loads(row[0]) if row else {}
            if not context.get('history_excerpt') or not allowed(policy, tid, context):
                raise ValueError('No in-scope observation')
            return context['title'], context['history_excerpt'][-1], context['cwd']
        name, first, source_cwd = latest(source)
        other, last, target_cwd = latest(target)
        title = name if source == target else name + ' → ' + other
        key = (source, first['turn_id'], target, last['turn_id'], focus.strip())
        existing = db.execute("""SELECT id,state FROM watches WHERE source=? AND source_turn=? AND target=?
            AND target_turn=? AND focus=? AND (authorization=? OR state IN ('waiting','checking','paused'))""", (*key, authorization)).fetchone()
        if existing:
            return {'saved': existing['state']=='waiting', **dict(existing)}
        if db.execute("SELECT count(*) FROM watches WHERE state IN ('waiting','checking','paused')").fetchone()[0] >= 40:
            return {'saved': False, 'reason': '待跟进委托已达上限'}
        ident = uuid.uuid4().hex
        db.execute("""INSERT INTO watches(id,source,source_turn,target,target_turn,focus,title,authorization,state,updated,source_cwd,target_cwd,deadline)
                      VALUES(?,?,?,?,?,?,?,?,'waiting',?,?,?,?)""", (ident,*key,title,authorization,time.time(),source_cwd,target_cwd,time.time()+604800))
        return {'saved': True, 'id': ident, 'state': 'waiting', 'title': title, 'source_turn': first['turn_id'],
                'target_turn': last['turn_id']}


def advance(db, config, observed):
    with db:
        db.execute("""UPDATE inspections SET state='cancelled' WHERE state IN ('pending','paused')
                   AND id IN (SELECT inspection FROM watches WHERE deadline<=?)""",(time.time(),))
        db.execute("""UPDATE watches SET state='blocked',updated=?,message='七天内未能核实指定回合，已停止等待。'
                   WHERE deadline<=? AND (state IN ('waiting','paused') OR (state='checking' AND
                   inspection IN (SELECT id FROM inspections WHERE state='cancelled')))""",(time.time(),time.time()))
    if not config.get('enabled', True):
        return
    for row in db.execute("SELECT * FROM watches WHERE state='waiting'").fetchall():
        source, target = row['source'], row['target']
        def finish(message):
            with db:
                db.execute("UPDATE watches SET state='blocked',message=?,updated=? WHERE id=? AND state='waiting'",
                           (message,time.time(),row['id']))
        if any(not allowed(config, tid, {'cwd': cwd}) for tid,cwd in
               ((source,row['source_cwd']), (target,row['target_cwd'])) if cwd):
            finish('监控范围已改变，未启动检查。')
            continue
        if source not in observed:
            continue
        first = observed[source]
        if first['turn_id'] != row['source_turn']:
            finish('前置任务已有新回合，未将委托自动转给新回合。')
        elif first['status'] in ('failed','interrupted'):
            finish('前置回合失败或中断，未启动后续检查。')
        elif first['status'] == 'completed' and target in observed:
            last = observed[target]
            if last['turn_id'] != row['target_turn']:
                finish('待检查任务已换回合，请重新指定检查范围。')
            elif last['status'] in ('completed','failed','interrupted'):
                try:
                    request(config, target, row['focus'], expected_source_turn=row['target_turn'], watch_id=row['id'])
                except InspectionSourceChanged:
                    finish('任务回合发生变化，未继续检查。')
                except ValueError:
                    finish('当前检查额度、工作目录或监控范围不允许委派，请核对。')
