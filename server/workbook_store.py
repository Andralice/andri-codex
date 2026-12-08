"""Per-account workbook records stored in the authenticated Andri SQLite DB."""

from __future__ import annotations

import json
import re
import time
import uuid

KINDS = {"task", "daily", "note", "review", "template"}
MAX_RECORD_BYTES = 48 * 1024


def _error(status, code, message):
    # Imported lazily because multiuser_auth imports this module while loading.
    from multiuser_auth import AuthError
    return AuthError(status, code, message)


def initialize(connection):
    connection.executescript("""
        CREATE TABLE IF NOT EXISTS workbook_items (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            kind TEXT NOT NULL,
            data TEXT NOT NULL,
            revision INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            deleted_at INTEGER
        );
        CREATE INDEX IF NOT EXISTS workbook_items_user_kind_updated_idx
            ON workbook_items(user_id, kind, updated_at);
    """)


def _item(row):
    return {"id": row["id"], "kind": row["kind"], "data": json.loads(row["data"]),
            "revision": row["revision"], "createdAt": row["created_at"],
            "updatedAt": row["updated_at"], "deleted": row["deleted_at"] is not None}


def list_items(store, user, kind="", since=0, include_deleted=False, offset=0, limit=100):
    if kind and kind not in KINDS:
        raise _error(400, "invalid_kind", "工作簿类型无效")
    if not re.fullmatch(r"\d{1,16}", str(since)):
        raise _error(400, "invalid_since", "同步时间无效")
    if not re.fullmatch(r"\d{1,9}", str(offset)) or not re.fullmatch(r"\d{1,3}", str(limit)):
        raise _error(400, "invalid_page", "分页参数无效")
    offset, limit = int(offset), int(limit)
    if limit < 1 or limit > 100 or offset > 1_000_000:
        raise _error(400, "invalid_page", "分页参数超出范围")
    clauses = ["user_id=?", "updated_at>?" if int(since) else "1=1"]
    values = [user["id"]]
    if int(since):
        values.append(int(since))
    if kind:
        clauses.append("kind=?")
        values.append(kind)
    if not include_deleted:
        clauses.append("deleted_at IS NULL")
    with store._connect() as db:
        rows = db.execute("SELECT * FROM workbook_items WHERE " + " AND ".join(clauses) +
                          " ORDER BY updated_at,id LIMIT ? OFFSET ?", (*values, limit, offset)).fetchall()
    return [_item(row) for row in rows]


def get_item(store, user, item_id):
    with store._connect() as db:
        row = db.execute("SELECT * FROM workbook_items WHERE id=? AND user_id=?",
                          (item_id, user["id"])).fetchone()
    if row is None:
        raise _error(404, "not_found", "工作簿记录不存在")
    return _item(row)


def save_item(store, user, item_id, body, creating=False):
    if not isinstance(body, dict) or body.get("kind") not in KINDS or not isinstance(body.get("data"), dict):
        raise _error(400, "invalid_item", "工作簿记录格式无效")
    # Keep TiddlyWiki field names in the shared data contract so the existing
    # Work-book site can be adapted without lossy field remapping.
    encoded = json.dumps(body["data"], ensure_ascii=False, separators=(",", ":"))
    if len(encoded.encode("utf-8")) > MAX_RECORD_BYTES:
        raise _error(413, "item_too_large", "工作簿记录不能超过 48 KB")
    now = int(time.time() * 1000)
    if creating:
        item_id = uuid.uuid4().hex
        with store._connect() as db:
            db.execute("INSERT INTO workbook_items(id,user_id,kind,data,revision,created_at,updated_at) "
                       "VALUES(?,?,?,?,1,?,?)", (item_id, user["id"], body["kind"], encoded, now, now))
    else:
        expected = body.get("revision")
        if not isinstance(expected, int) or isinstance(expected, bool) or expected < 1:
            raise _error(400, "invalid_revision", "记录版本无效，请先刷新")
        with store.lock, store._connect() as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute("SELECT revision,created_at FROM workbook_items WHERE id=? AND user_id=?",
                             (item_id, user["id"])).fetchone()
            if row is None:
                db.rollback()
                raise _error(404, "not_found", "工作簿记录不存在")
            if row["revision"] != expected:
                db.rollback()
                raise _error(409, "revision_conflict", "这条记录已在其他设备修改，请刷新后再保存")
            db.execute("UPDATE workbook_items SET kind=?,data=?,revision=revision+1,updated_at=?,deleted_at=NULL "
                       "WHERE id=? AND user_id=?", (body["kind"], encoded, now, item_id, user["id"]))
    return get_item(store, user, item_id)


def delete_item(store, user, item_id, body):
    expected = body.get("revision") if isinstance(body, dict) else None
    if not isinstance(expected, int) or isinstance(expected, bool) or expected < 1:
        raise _error(400, "invalid_revision", "记录版本无效，请先刷新")
    now = int(time.time() * 1000)
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        row = db.execute("SELECT revision FROM workbook_items WHERE id=? AND user_id=?",
                         (item_id, user["id"])).fetchone()
        if row is None:
            db.rollback()
            raise _error(404, "not_found", "工作簿记录不存在")
        if row["revision"] != expected:
            db.rollback()
            raise _error(409, "revision_conflict", "这条记录已在其他设备修改，请刷新后再删除")
        db.execute("UPDATE workbook_items SET revision=revision+1,updated_at=?,deleted_at=? WHERE id=? AND user_id=?",
                   (now, now, item_id, user["id"]))
    return get_item(store, user, item_id)
