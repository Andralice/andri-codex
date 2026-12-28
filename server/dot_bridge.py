"""Owner-authorized, device-mediated Andri bridge. No shell or arbitrary RPC proxy."""
import hashlib
import json
import re
import secrets
import time
import uuid

GRANT_SECONDS = 7 * 24 * 3600
COMMAND_SECONDS = 120
MAX_PENDING = 12
MAX_RESULT_BYTES = 48 * 1024
HEX_ID = re.compile(r"[0-9a-f]{32}")
HASH = re.compile(r"[0-9a-f]{64}")
ACTIONS = {"list_threads": "read", "read_thread": "read",
           "send_message": "send", "open_page": "navigate"}
PAGES = {"chat", "threads", "workspace"}


class BridgeError(Exception):
    def __init__(self, status, code, message):
        self.status, self.code, self.message = status, code, message


def _require(condition, code, message, status=400):
    if not condition:
        raise BridgeError(status, code, message)


def _now():
    return int(time.time())


def _json(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"), sort_keys=True)


def initialize(db):
    db.executescript("""
        CREATE TABLE IF NOT EXISTS dot_bridge_grants (
            id TEXT PRIMARY KEY,
            owner_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            session_id TEXT NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
            profile_id TEXT NOT NULL,
            token_hash TEXT NOT NULL UNIQUE,
            scopes TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            expires_at INTEGER NOT NULL,
            revoked_at INTEGER
        );
        CREATE TABLE IF NOT EXISTS dot_bridge_commands (
            grant_id TEXT NOT NULL REFERENCES dot_bridge_grants(id) ON DELETE CASCADE,
            id TEXT NOT NULL,
            action TEXT NOT NULL,
            params TEXT NOT NULL,
            state TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            expires_at INTEGER NOT NULL,
            claim_nonce TEXT,
            result TEXT,
            PRIMARY KEY (grant_id,id)
        );
        CREATE INDEX IF NOT EXISTS dot_bridge_pending
            ON dot_bridge_commands(grant_id,state,created_at);
    """)


def _owner(user):
    _require(user.get("role") == "owner", "forbidden", "仅所有者可以授权联动", 403)


def _profile(store, user, profile_id):
    _owner(user)
    _require(isinstance(profile_id, str) and 0 < len(profile_id) <= 128 and
             any(p["id"] == profile_id for p in store.list_profiles(user)),
             "profile_unknown", "服务器资料不存在", 404)


def _grant_public(row):
    return {"id": row["id"], "profileId": row["profile_id"],
            "scopes": json.loads(row["scopes"]), "expiresAt": row["expires_at"]}


def _expire(db, grant_id, now):
    db.execute("""UPDATE dot_bridge_commands
        SET state=CASE WHEN state='claimed' THEN 'unknown' ELSE 'expired' END,
            claim_nonce=NULL
        WHERE grant_id=? AND state IN ('pending','claimed') AND expires_at<=?""", (grant_id, now))


def create_grant(store, user, session_id, body):
    profile_id = body.get("profileId")
    _owner(user)
    key_hash = body.get("tokenHash")
    _require(isinstance(key_hash, str) and HASH.fullmatch(key_hash),
             "bad_pairing_code", "配对码必须为 64 位十六进制")
    scopes = body.get("scopes")
    _require(isinstance(scopes, list) and bool(scopes) and
             all(isinstance(s, str) and s in ACTIONS.values() for s in scopes),
             "bad_scopes", "请选择有效权限")
    now, grant_id = _now(), uuid.uuid4().hex
    with store.lock, store._connect() as db:
        _profile(store, user, profile_id)
        db.execute("BEGIN IMMEDIATE")
        _require(db.execute("""SELECT 1 FROM sessions s JOIN users u ON u.id=s.user_id
            WHERE s.id=? AND s.user_id=? AND s.revoked_at IS NULL AND s.refresh_expires>?
            AND u.status='active' AND u.role='owner'""", (session_id, user["id"], now)).fetchone(),
            "session_revoked", "登录会话已失效", 401)
        if db.execute("SELECT 1 FROM dot_bridge_grants WHERE token_hash=?", (key_hash,)).fetchone():
            raise BridgeError(409, "pairing_used", "该配对码已使用，须生成新配对码")
        # A session/profile may have only one currently usable grant. Authorizing
        # a replacement immediately revokes the previous pairing and queued work.
        db.execute("UPDATE dot_bridge_grants SET revoked_at=? WHERE session_id=? AND profile_id=? AND revoked_at IS NULL",
                   (now, session_id, profile_id))
        db.execute("""UPDATE dot_bridge_commands SET params='{}',result=NULL,claim_nonce=NULL,state='revoked'
            WHERE grant_id IN (SELECT id FROM dot_bridge_grants WHERE revoked_at IS NOT NULL OR expires_at<=?)""", (now,))
        db.execute("INSERT INTO dot_bridge_grants VALUES (?,?,?,?,?,?,?,?,NULL)",
                   (grant_id, user["id"], session_id, profile_id, key_hash, _json(sorted(set(scopes))),
                    now, now + GRANT_SECONDS))
        row = db.execute("SELECT * FROM dot_bridge_grants WHERE id=?", (grant_id,)).fetchone()
    return _grant_public(row)


def list_grants(store, user, session_id):
    _owner(user)
    now = _now()
    with store._connect() as db:
        rows = db.execute("""SELECT * FROM dot_bridge_grants
            WHERE owner_id=? AND session_id=? AND revoked_at IS NULL AND expires_at>?""",
            (user["id"], session_id, now)).fetchall()
    return [_grant_public(row) for row in rows]


def revoke_grant(store, user, session_id, grant_id):
    _owner(user)
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        cursor = db.execute("""UPDATE dot_bridge_grants SET revoked_at=?
            WHERE id=? AND owner_id=? AND session_id=? AND revoked_at IS NULL""",
            (_now(), grant_id, user["id"], session_id))
        _require(cursor.rowcount == 1, "grant_unknown", "授权不存在", 404)
        db.execute("UPDATE dot_bridge_commands SET params='{}',result=NULL,claim_nonce=NULL,state='revoked' WHERE grant_id=?",
                   (grant_id,))


def revoke_session_records(db, session_id, now):
    db.execute("UPDATE dot_bridge_grants SET revoked_at=? WHERE session_id=? AND revoked_at IS NULL",
               (now, session_id))
    db.execute("""UPDATE dot_bridge_commands SET params='{}',result=NULL,claim_nonce=NULL,state='revoked'
        WHERE grant_id IN (SELECT id FROM dot_bridge_grants WHERE session_id=?)""", (session_id,))


def revoke_profile_records(db, owner_id, profile_id, now):
    db.execute("UPDATE dot_bridge_grants SET revoked_at=? WHERE owner_id=? AND profile_id=? AND revoked_at IS NULL",
               (now, owner_id, profile_id))
    db.execute("""UPDATE dot_bridge_commands SET params='{}',result=NULL,claim_nonce=NULL,state='revoked'
        WHERE grant_id IN (SELECT id FROM dot_bridge_grants WHERE owner_id=? AND profile_id=?)""",
        (owner_id, profile_id))


def _active_grant(db, token_hash, now):
    row = db.execute("""SELECT g.* FROM dot_bridge_grants g
        JOIN sessions s ON s.id=g.session_id AND s.user_id=g.owner_id
        JOIN users u ON u.id=g.owner_id
        WHERE g.token_hash=? AND g.revoked_at IS NULL AND g.expires_at>?
        AND s.revoked_at IS NULL AND s.refresh_expires>? AND u.role='owner' AND u.status='active'""",
        (token_hash, now, now)).fetchone()
    _require(row is not None, "bridge_unauthorized", "联动授权无效或已过期", 401)
    return row


def _bearer_hash(token):
    _require(isinstance(token, str) and HASH.fullmatch(token),
             "bridge_unauthorized", "联动授权无效", 401)
    return hashlib.sha256(token.encode("ascii")).hexdigest()


def _thread_id(value):
    # Stable Codex IDs, never interpret as a path or shell fragment.
    _require(isinstance(value, str) and re.fullmatch(r"[a-zA-Z0-9_-]{1,128}", value),
             "bad_thread", "无效会话标识")
    return value


def _validate(body):
    request_id = body.get("id")
    _require(isinstance(request_id, str) and HEX_ID.fullmatch(request_id),
             "bad_id", "id 必须为 32 位十六进制")
    action = body.get("action")
    _require(isinstance(action, str) and action in ACTIONS, "bad_action", "不支持的联动操作")
    params = body.get("params", {})
    _require(isinstance(params, dict), "bad_params", "参数必须是对象")
    expected = {"list_threads": set(), "read_thread": {"threadId"},
                "send_message": {"threadId", "text"}, "open_page": {"page", "threadId"}}[action]
    _require(set(params) <= expected, "bad_params", "操作包含不支持的参数")
    if action in {"read_thread", "send_message"}:
        _thread_id(params.get("threadId"))
    if action == "send_message":
        prompt = params.get("text")
        _require(isinstance(prompt, str) and bool(prompt.strip()) and len(prompt.encode("utf-8")) <= 8192,
                 "bad_text", "消息不能为空且不得超过 8 KiB")
    if action == "open_page":
        page = params.get("page")
        _require(isinstance(page, str) and page in PAGES, "bad_page", "页面不在允许列表")
        if page in {"chat", "workspace"}:
            _thread_id(params.get("threadId"))
        else:
            _require("threadId" not in params, "bad_params", "该页面不接受会话参数")
    return request_id, action, params


def _command_public(row):
    value = {"id": row["id"], "action": row["action"], "state": row["state"],
             "expiresAt": row["expires_at"]}
    if row["result"] is not None:
        value["result"] = json.loads(row["result"])
    return value


def submit(store, token, body):
    key_hash, now = _bearer_hash(token), _now()
    request_id, action, params = _validate(body)
    encoded = _json(params)
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        grant = _active_grant(db, key_hash, now)
        _require(ACTIONS[action] in json.loads(grant["scopes"]), "scope_forbidden", "未授权此操作", 403)
        gid = grant["id"]
        _expire(db, gid, now)
        old = db.execute("SELECT * FROM dot_bridge_commands WHERE grant_id=? AND id=?", (gid, request_id)).fetchone()
        if old:
            _require(old["action"] == action and old["params"] == encoded,
                     "id_conflict", "同一请求标识不可用于不同操作", 409)
            return _command_public(old)
        count = db.execute("SELECT count(*) FROM dot_bridge_commands WHERE grant_id=? AND state IN ('pending','claimed')",
                           (gid,)).fetchone()[0]
        _require(count < MAX_PENDING, "queue_full", "手机尚未处理之前的请求", 429)
        # Bound retained records and results without making old request IDs reusable
        # during the lifetime of a grant.
        total = db.execute("SELECT count(*) FROM dot_bridge_commands WHERE grant_id=?", (gid,)).fetchone()[0]
        _require(total < 1000, "grant_limit", "联动授权达到请求上限，请重新授权", 429)
        db.execute("INSERT INTO dot_bridge_commands VALUES (?,?,?,?,?,?,?,?,NULL)",
                   (gid, request_id, action, encoded, "pending", now, now + COMMAND_SECONDS, None))
        return _command_public(db.execute("SELECT * FROM dot_bridge_commands WHERE grant_id=? AND id=?",
                                          (gid, request_id)).fetchone())


def status(store, token, request_id):
    now = _now()
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        grant = _active_grant(db, _bearer_hash(token), now)
        _expire(db, grant["id"], now)
        row = db.execute("SELECT * FROM dot_bridge_commands WHERE grant_id=? AND id=?",
                         (grant["id"], request_id)).fetchone()
        _require(row is not None, "command_unknown", "请求不存在", 404)
        return _command_public(row)


def _device_grant(db, user, session_id, body, now):
    _owner(user)
    grant_id, profile_id = body.get("grantId"), body.get("profileId")
    _require(isinstance(grant_id, str) and HEX_ID.fullmatch(grant_id) and isinstance(profile_id, str),
             "bad_device", "无效设备授权")
    row = db.execute("""SELECT g.* FROM dot_bridge_grants g
        JOIN sessions s ON s.id=g.session_id AND s.user_id=g.owner_id
        JOIN users u ON u.id=g.owner_id
        WHERE g.id=? AND g.owner_id=? AND g.session_id=? AND g.profile_id=?
        AND g.revoked_at IS NULL AND g.expires_at>? AND s.revoked_at IS NULL
        AND s.refresh_expires>? AND u.role='owner' AND u.status='active'""",
        (grant_id, user["id"], session_id, profile_id, now, now)).fetchone()
    _require(row is not None, "grant_unknown", "当前账号、会话或服务器未授权联动", 403)
    return row


def claim(store, user, session_id, body):
    now = _now()
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        grant = _device_grant(db, user, session_id, body, now)
        gid = grant["id"]
        _expire(db, gid, now)
        # Never redispatch a claimed action, even on process or connection loss.
        if db.execute("SELECT 1 FROM dot_bridge_commands WHERE grant_id=? AND state='claimed'", (gid,)).fetchone():
            return None
        row = db.execute("""SELECT * FROM dot_bridge_commands WHERE grant_id=? AND state='pending'
            ORDER BY created_at,rowid LIMIT 1""", (gid,)).fetchone()
        if row is None:
            return None
        nonce = secrets.token_hex(16)
        db.execute("UPDATE dot_bridge_commands SET state='claimed',claim_nonce=? WHERE grant_id=? AND id=?",
                   (nonce, gid, row["id"]))
        return {**_command_public(row), "state": "claimed", "claimNonce": nonce, "params": json.loads(row["params"])}


def complete(store, user, session_id, body):
    now = _now()
    request_id, nonce = body.get("id"), body.get("claimNonce")
    state, result = body.get("state"), body.get("result")
    _require(isinstance(request_id, str) and HEX_ID.fullmatch(request_id) and
             isinstance(nonce, str) and HEX_ID.fullmatch(nonce), "bad_result", "无效请求领取标识")
    _require(state in ("succeeded", "rejected", "unknown") and isinstance(result, dict),
             "bad_result", "无效执行结果")
    encoded = _json(result)
    _require(len(encoded.encode("utf-8")) <= MAX_RESULT_BYTES, "large_result", "结果过大", 413)
    with store.lock, store._connect() as db:
        db.execute("BEGIN IMMEDIATE")
        grant = _device_grant(db, user, session_id, body, now)
        gid = grant["id"]
        _expire(db, gid, now)
        cursor = db.execute("""UPDATE dot_bridge_commands SET state=?,result=?,claim_nonce=NULL
            WHERE grant_id=? AND id=? AND state='claimed' AND claim_nonce=?""",
            (state, encoded, gid, request_id, nonce))
        _require(cursor.rowcount == 1, "stale_claim", "请求已结束或领取标识无效", 409)
