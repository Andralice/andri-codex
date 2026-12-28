"""Account, session, workspace and server-profile API for the Andri mobile app.

Run behind an HTTPS reverse proxy and bind this process to loopback. This module
does not start Codex or open SSH connections; those operations must consume the
authenticated user/profile context and run under that user's OS identity.
"""

from __future__ import annotations

import argparse
import base64
import getpass
import hashlib
import hmac
import http.server
import ipaddress
import json
import os
import posixpath
from pathlib import Path
import re
import secrets
import sqlite3
import socket
import stat
import threading
import time
import unicodedata
import urllib.parse
import uuid

import workbook_store
import dot_bridge


MAX_BODY = 64 * 1024
ACCESS_SECONDS = 15 * 60
# Persistent mobile sign-in: refresh tokens rotate and stay valid for ten years,
# unless the user logs out or the owner disables/resets the account.
REFRESH_SECONDS = 10 * 365 * 24 * 60 * 60
PASSWORD_MIN_LENGTH = 10
PASSWORD_MAX_LENGTH = 256
USERNAME_RE = re.compile(r"^[A-Za-z0-9_.-]{3,40}$")
PROFILE_NAME_RE = re.compile(r"^[^\x00-\x1f\x7f]{1,60}$")
HOST_RE = re.compile(r"^[A-Za-z0-9._:-]{1,253}$")
SCRYPT_N = 1 << 15
SCRYPT_R = 8
SCRYPT_P = 1
MEMBER_USERNAME_PREFIX = "andri-"
MAX_FAILED_LOGINS = 8
LOGIN_WINDOW_SECONDS = 300
LOGIN_LOCK_SECONDS = 300


class AuthError(Exception):
    def __init__(self, status: int, code: str, message: str):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message


def _now() -> int:
    return int(time.time())


def _normalized_username(value: object) -> tuple[str, str]:
    if not isinstance(value, str):
        raise AuthError(400, "invalid_username", "用户名格式无效")
    display = unicodedata.normalize("NFKC", value).strip()
    if not USERNAME_RE.fullmatch(display):
        raise AuthError(400, "invalid_username", "用户名需为 3 至 40 位字母、数字或 ._-")
    return display.casefold(), display


def _password(value: object) -> str:
    if not isinstance(value, str) or not PASSWORD_MIN_LENGTH <= len(value) <= PASSWORD_MAX_LENGTH:
        raise AuthError(400, "invalid_password", "密码长度需为 10 至 256 个字符")
    if "\x00" in value:
        raise AuthError(400, "invalid_password", "密码格式无效")
    return value


def _hash_password(password: str, salt: bytes | None = None) -> tuple[bytes, bytes]:
    salt = salt or secrets.token_bytes(16)
    digest = hashlib.scrypt(password.encode("utf-8"), salt=salt, n=SCRYPT_N,
                            r=SCRYPT_R, p=SCRYPT_P, dklen=32, maxmem=64 * 1024 * 1024)
    return salt, digest


def _token_part() -> str:
    return secrets.token_urlsafe(32)


def _token_hash(secret: str) -> bytes:
    return hashlib.sha256(secret.encode("ascii")).digest()


def _split_token(value: object) -> tuple[str, str] | None:
    if not isinstance(value, str) or len(value) > 160:
        return None
    session_id, separator, secret = value.partition(".")
    if not separator or not re.fullmatch(r"[a-f0-9]{32}", session_id):
        return None
    if not re.fullmatch(r"[A-Za-z0-9_-]{40,50}", secret):
        return None
    return session_id, secret


def _safe_host(value: object) -> str:
    if not isinstance(value, str):
        raise AuthError(400, "invalid_host", "服务器地址无效")
    host = value.strip().rstrip(".")
    if not HOST_RE.fullmatch(host) or host.startswith("-") or ".." in host:
        raise AuthError(400, "invalid_host", "服务器地址格式无效")
    if host.startswith("[") or host.endswith("]"):
        host = host.strip("[]")
    try:
        parsed = ipaddress.ip_address(host)
        if parsed.is_unspecified or parsed.is_multicast:
            raise AuthError(400, "invalid_host", "服务器地址不可用")
        return parsed.compressed
    except ValueError:
        if ":" in host:
            raise AuthError(400, "invalid_host", "服务器地址格式无效")
    if len(host) > 253 or any(not part or len(part) > 63 for part in host.split(".")):
        raise AuthError(400, "invalid_host", "服务器地址格式无效")
    return host.lower()


def _safe_workspace_root(value: object) -> str:
    if not isinstance(value, str):
        raise AuthError(400, "invalid_workspace", "工作目录无效")
    root = value.strip()
    if not root.startswith("/") or "\x00" in root or ".." in root.split("/"):
        raise AuthError(400, "invalid_workspace", "工作目录必须是规范的绝对路径")
    normalized = posixpath.normpath(root)
    if normalized != root.rstrip("/") and not (root == "/" and normalized == "/"):
        raise AuthError(400, "invalid_workspace", "工作目录必须是规范的绝对路径")
    return root.rstrip("/") or "/"


def _load_profiles_file(path: str | Path) -> dict:
    file = Path(path)
    try:
        mode = stat.S_IMODE(file.stat().st_mode)
        if mode & 0o022:
            raise ValueError("profile config must not be group/world writable")
        value = json.loads(file.read_text(encoding="utf-8"))
    except (OSError, ValueError, json.JSONDecodeError) as failure:
        raise RuntimeError("Unable to load owner server profiles") from failure
    if not isinstance(value, dict):
        raise RuntimeError("Invalid server profile configuration")
    return value


def load_owner_profiles(path: str | Path) -> list[dict]:
    """Load the single fixed Andri profile from a root-controlled JSON file."""
    value = _load_profiles_file(path)
    profiles = value.get("profiles")
    if not isinstance(profiles, list) or len(profiles) != 1:
        raise RuntimeError("Owner profile configuration must contain exactly one fixed profile")
    result = []
    ids = set()
    for item in profiles:
        if not isinstance(item, dict):
            raise RuntimeError("Invalid owner profile configuration")
        profile_id = item.get("id")
        name = item.get("name")
        if not isinstance(profile_id, str) or not re.fullmatch(r"owner-[a-z0-9-]{1,40}", profile_id):
            raise RuntimeError("Invalid owner profile ID")
        if profile_id in ids or not isinstance(name, str) or not PROFILE_NAME_RE.fullmatch(name):
            raise RuntimeError("Invalid owner profile name or duplicate ID")
        ids.add(profile_id)
        host = _safe_host(item.get("host"))
        port = item.get("port")
        username = item.get("username")
        workspace_root = item.get("workspaceRoot")
        fingerprint = item.get("hostKeyFingerprint")
        if not isinstance(port, int) or isinstance(port, bool) or not 1 <= port <= 65535:
            raise RuntimeError("Invalid owner profile port")
        if not isinstance(username, str) or not re.fullmatch(r"[A-Za-z0-9_.-]{1,64}", username):
            raise RuntimeError("Invalid owner profile username")
        try:
            workspace_root = _safe_workspace_root(workspace_root)
        except AuthError as failure:
            raise RuntimeError("Invalid owner workspace root") from failure
        if not isinstance(fingerprint, str) or not re.fullmatch(r"SHA256:[A-Za-z0-9+/=_-]{20,100}", fingerprint):
            raise RuntimeError("Invalid owner host key fingerprint")
        result.append({"id": profile_id, "name": name, "host": host, "port": port,
                       "username": username, "workspaceRoot": workspace_root,
                       "hostKeyFingerprint": fingerprint,
                       "ownerManaged": True})
    return result


def load_member_workspace(path: str | Path, user_id: str) -> dict:
    value = _load_profiles_file(path)
    item = value.get("memberWorkspace")
    if not isinstance(item, dict):
        raise RuntimeError("Member workspace profile is not configured")
    host = _safe_host(item.get("host"))
    port = item.get("port")
    name = item.get("name")
    prefix = item.get("usernamePrefix")
    workspace_base = item.get("workspaceRootBase")
    fingerprint = item.get("hostKeyFingerprint")
    if not isinstance(port, int) or isinstance(port, bool) or not 1 <= port <= 65535:
        raise RuntimeError("Invalid member workspace port")
    if not isinstance(name, str) or not PROFILE_NAME_RE.fullmatch(name):
        raise RuntimeError("Invalid member workspace name")
    if prefix != MEMBER_USERNAME_PREFIX:
        raise RuntimeError("Member SSH username prefix must use the managed Andri prefix")
    try:
        workspace_base = _safe_workspace_root(workspace_base)
    except AuthError as failure:
        raise RuntimeError("Invalid member workspace base") from failure
    if not isinstance(fingerprint, str) or not re.fullmatch(r"SHA256:[A-Za-z0-9+/=_-]{20,100}", fingerprint):
        raise RuntimeError("Invalid member workspace host key fingerprint")
    ssh_username = prefix + user_id[:12]
    return {"id": "andri-workspace", "name": name, "host": host, "port": port,
            "username": ssh_username, "workspaceRoot": posixpath.join(workspace_base, ssh_username, "workspace"),
            "hostKeyFingerprint": fingerprint,
            "ownerManaged": True, "default": True}


def load_protected_destinations(path: str | Path, extra_hosts: set[str] | None = None) -> set[str]:
    """Return protected hosts plus the fixed Andri profile and optional owner profiles."""
    value = _load_profiles_file(path)
    configured = value.get("protectedDestinations", [])
    if value.get("memberIsolationReady") is not True or not isinstance(configured, list) or len(configured) > 128:
        raise RuntimeError("Invalid protected destination list")
    hosts = {_safe_host(item) for item in configured}
    hosts.update(profile["host"] for profile in load_owner_profiles(path))
    if extra_hosts:
        hosts.update(_safe_host(item) for item in extra_hosts)
    member = value.get("memberWorkspace")
    if isinstance(member, dict):
        hosts.add(_safe_host(member.get("host")))
    return hosts


def address_variants(address: ipaddress.IPv4Address | ipaddress.IPv6Address) -> set[str]:
    """Include IPv4-mapped IPv6 spellings so filters cannot be bypassed by representation."""
    result = {address.compressed}
    if isinstance(address, ipaddress.IPv6Address) and address.ipv4_mapped is not None:
        result.add(address.ipv4_mapped.compressed)
    return result


def _resolved_addresses(host: str) -> set[str]:
    try:
        return address_variants(ipaddress.ip_address(host))
    except ValueError:
        try:
            result = set()
            for answer in socket.getaddrinfo(host, None, type=socket.SOCK_STREAM):
                address = ipaddress.ip_address(answer[4][0].split("%", 1)[0])
                result.update(address_variants(address))
            return result
        except OSError:
            return set()


class AuthStore:
    def __init__(self, data_dir: str | Path, owner_profiles_file: str | Path):
        self.data_dir = Path(data_dir).resolve()
        self.owner_profiles_file = Path(owner_profiles_file).resolve()
        self.data_dir.mkdir(parents=True, exist_ok=True, mode=0o700)
        os.chmod(self.data_dir, 0o700)
        self.users_dir = self.data_dir / "users"
        self.users_dir.mkdir(mode=0o700, exist_ok=True)
        os.chmod(self.users_dir, 0o700)
        self.database = self.data_dir / "accounts.sqlite3"
        self.lock = threading.RLock()
        self._initialize()

    def _connect(self):
        connection = sqlite3.connect(self.database, timeout=10, isolation_level=None)
        connection.row_factory = sqlite3.Row
        connection.execute("PRAGMA foreign_keys=ON")
        connection.execute("PRAGMA busy_timeout=10000")
        return connection

    def _initialize(self):
        with self.lock, self._connect() as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.executescript("""
                CREATE TABLE IF NOT EXISTS users (
                    id TEXT PRIMARY KEY,
                    username_key TEXT NOT NULL UNIQUE,
                    username TEXT NOT NULL,
                    password_salt BLOB NOT NULL,
                    password_hash BLOB NOT NULL,
                    role TEXT NOT NULL CHECK(role IN ('owner','member')),
                    status TEXT NOT NULL CHECK(status IN ('active','disabled')),
                    created_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS sessions (
                    id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    access_hash BLOB NOT NULL,
                    access_expires INTEGER NOT NULL,
                    refresh_hash BLOB NOT NULL,
                    refresh_expires INTEGER NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    revoked_at INTEGER
                );
                CREATE INDEX IF NOT EXISTS sessions_user_idx ON sessions(user_id);
                CREATE TABLE IF NOT EXISTS profiles (
                    id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    name TEXT NOT NULL,
                    host TEXT NOT NULL,
                    port INTEGER NOT NULL,
                    username TEXT NOT NULL,
                    workspace_root TEXT NOT NULL,
                    host_fingerprint TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    UNIQUE(user_id, name)
                );
                CREATE INDEX IF NOT EXISTS profiles_user_idx ON profiles(user_id);
                CREATE TABLE IF NOT EXISTS member_ssh_keys (
                    id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    key_type TEXT NOT NULL,
                    public_key TEXT NOT NULL,
                    fingerprint TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    revoked_at INTEGER,
                    provisioned_at INTEGER,
                    UNIQUE(user_id, fingerprint)
                );
                CREATE INDEX IF NOT EXISTS member_ssh_keys_user_idx ON member_ssh_keys(user_id);
                CREATE TABLE IF NOT EXISTS login_failures (
                    key TEXT PRIMARY KEY,
                    first_at INTEGER NOT NULL,
                    count INTEGER NOT NULL,
                    blocked_until INTEGER NOT NULL
                );
            """)
            workbook_store.initialize(db)
            dot_bridge.initialize(db)
        os.chmod(self.database, 0o600)
        for suffix in ("-wal", "-shm"):
            candidate = Path(str(self.database) + suffix)
            if candidate.exists():
                os.chmod(candidate, 0o600)

    def has_users(self) -> bool:
        with self._connect() as db:
            return db.execute("SELECT 1 FROM users LIMIT 1").fetchone() is not None

    def require_member_isolation(self, role: str):
        if role != "member":
            return
        try:
            load_protected_destinations(self.owner_profiles_file)
        except (OSError, RuntimeError, AuthError) as failure:
            raise AuthError(503, "member_access_unavailable",
                            "朋友账号尚未完成服务器隔离配置") from failure

    def create_initial_owner(self, username: str, password: str) -> dict:
        key, display = _normalized_username(username)
        password = _password(password)
        salt, digest = _hash_password(password)
        user_id = uuid.uuid4().hex
        with self.lock, self._connect() as db:
            db.execute("BEGIN IMMEDIATE")
            if db.execute("SELECT 1 FROM users LIMIT 1").fetchone():
                db.rollback()
                raise AuthError(409, "already_initialized", "所有者账号已初始化")
            db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?,?)",
                       (user_id, key, display, salt, digest, "owner", "active", _now()))
            db.commit()
        self._create_user_directories(user_id)
        return {"id": user_id, "username": display, "role": "owner", "status": "active"}

    def _create_user_directories(self, user_id: str):
        root = self.users_dir / user_id
        root.mkdir(mode=0o700, exist_ok=False)
        os.chmod(root, 0o700)
        for name in ("home", "workspace", "cache", "sessions", "media"):
            path = root / name
            path.mkdir(mode=0o700)
            os.chmod(path, 0o700)
        codex_home = root / "home" / ".codex"
        codex_home.mkdir(mode=0o700)
        os.chmod(codex_home, 0o700)

    def create_member(self, username: str, password: str) -> dict:
        # Fail closed: the owner must explicitly confirm protected hosts before
        # the API can create a friend account.
        self.require_member_isolation("member")
        key, display = _normalized_username(username)
        password = _password(password)
        salt, digest = _hash_password(password)
        user_id = uuid.uuid4().hex
        with self.lock, self._connect() as db:
            try:
                db.execute("INSERT INTO users VALUES(?,?,?,?,?,?,?,?)",
                           (user_id, key, display, salt, digest, "member", "active", _now()))
            except sqlite3.IntegrityError as failure:
                raise AuthError(409, "username_taken", "该用户名已存在") from failure
        try:
            self._create_user_directories(user_id)
        except Exception:
            with self._connect() as db:
                db.execute("DELETE FROM users WHERE id=?", (user_id,))
            raise
        return {"id": user_id, "username": display, "role": "member", "status": "active"}

    def _login_block(self, db, key: str, now: int):
        row = db.execute("SELECT first_at,count,blocked_until FROM login_failures WHERE key=?", (key,)).fetchone()
        if row and row["blocked_until"] > now:
            raise AuthError(429, "login_throttled", "登录尝试过多，请稍后再试")

    def login(self, username: str, password: str, peer_key: str) -> dict:
        key, _ = _normalized_username(username)
        if not isinstance(password, str) or len(password) > PASSWORD_MAX_LENGTH:
            raise AuthError(401, "invalid_credentials", "用户名或密码错误")
        now = _now()
        with self.lock, self._connect() as db:
            db.execute("DELETE FROM login_failures WHERE first_at<? AND blocked_until<?",
                       (now - LOGIN_WINDOW_SECONDS * 2, now))
            self._login_block(db, peer_key, now)
            attempt_key = "a:" + peer_key + ":" + key
            self._login_block(db, attempt_key, now)
            row = db.execute("SELECT * FROM users WHERE username_key=?", (key,)).fetchone()
            if row is None:
                # Keep the cost close to a real password verification.
                _hash_password(password, b"andri-auth-dummy-salt")
                self._failed_login(db, peer_key, attempt_key, now)
                raise AuthError(401, "invalid_credentials", "用户名或密码错误")
            digest = hashlib.scrypt(password.encode("utf-8"), salt=bytes(row["password_salt"]),
                                    n=SCRYPT_N, r=SCRYPT_R, p=SCRYPT_P, dklen=32,
                                    maxmem=64 * 1024 * 1024)
            if row["status"] != "active" or not hmac.compare_digest(digest, bytes(row["password_hash"])):
                self._failed_login(db, peer_key, attempt_key, now)
                raise AuthError(401, "invalid_credentials", "用户名或密码错误")
            self.require_member_isolation(row["role"])
            db.execute("DELETE FROM login_failures WHERE key IN (?,?)", (peer_key, attempt_key))
            session_id = uuid.uuid4().hex
            access_secret, refresh_secret = _token_part(), _token_part()
            db.execute("INSERT INTO sessions VALUES(?,?,?,?,?,?,?,?,NULL)",
                       (session_id, row["id"], _token_hash(access_secret), now + ACCESS_SECONDS,
                        _token_hash(refresh_secret), now + REFRESH_SECONDS, now, now))
            user = self._user_info(row)
        return self._token_response(session_id, access_secret, refresh_secret, user)

    def _failed_login(self, db, *keys_and_now):
        *keys, now = keys_and_now
        for key in keys:
            row = db.execute("SELECT first_at,count FROM login_failures WHERE key=?", (key,)).fetchone()
            if row is None or now - row["first_at"] > LOGIN_WINDOW_SECONDS:
                first, count = now, 1
            else:
                first, count = row["first_at"], row["count"] + 1
            blocked = now + LOGIN_LOCK_SECONDS if count >= MAX_FAILED_LOGINS else 0
            db.execute("INSERT INTO login_failures(key,first_at,count,blocked_until) VALUES(?,?,?,?) "
                       "ON CONFLICT(key) DO UPDATE SET first_at=excluded.first_at,count=excluded.count,"
                       "blocked_until=excluded.blocked_until", (key, first, count, blocked))

    def refresh(self, refresh_token: str) -> dict:
        parsed = _split_token(refresh_token)
        if parsed is None:
            raise AuthError(401, "invalid_session", "登录状态已失效，请重新登录")
        session_id, secret = parsed
        now = _now()
        with self.lock, self._connect() as db:
            db.execute("BEGIN IMMEDIATE")
            row = db.execute("SELECT s.*,u.username,u.role,u.status FROM sessions s JOIN users u ON u.id=s.user_id "
                             "WHERE s.id=?", (session_id,)).fetchone()
            if (row is None or row["revoked_at"] is not None or row["refresh_expires"] < now or
                    row["status"] != "active" or
                    not hmac.compare_digest(_token_hash(secret), bytes(row["refresh_hash"]))):
                db.rollback()
                raise AuthError(401, "invalid_session", "登录状态已失效，请重新登录")
            try:
                self.require_member_isolation(row["role"])
            except AuthError:
                db.rollback()
                raise
            access_secret, refresh_secret = _token_part(), _token_part()
            db.execute("UPDATE sessions SET access_hash=?,access_expires=?,refresh_hash=?,refresh_expires=?,updated_at=? "
                       "WHERE id=? AND revoked_at IS NULL",
                       (_token_hash(access_secret), now + ACCESS_SECONDS, _token_hash(refresh_secret),
                        now + REFRESH_SECONDS, now, session_id))
            db.commit()
            user = {"id": row["user_id"], "username": row["username"], "role": row["role"]}
        return self._token_response(session_id, access_secret, refresh_secret, user)

    def authenticate(self, access_token: str) -> tuple[dict, str]:
        parsed = _split_token(access_token)
        if parsed is None:
            raise AuthError(401, "unauthorized", "请先登录")
        session_id, secret = parsed
        now = _now()
        with self._connect() as db:
            row = db.execute("SELECT s.*,u.username,u.role,u.status FROM sessions s JOIN users u ON u.id=s.user_id "
                             "WHERE s.id=?", (session_id,)).fetchone()
        if (row is None or row["revoked_at"] is not None or row["access_expires"] < now or
                row["status"] != "active" or
                not hmac.compare_digest(_token_hash(secret), bytes(row["access_hash"]))):
            raise AuthError(401, "unauthorized", "登录状态已过期")
        self.require_member_isolation(row["role"])
        return {"id": row["user_id"], "username": row["username"], "role": row["role"]}, session_id

    def logout(self, session_id: str):
        with self.lock, self._connect() as db:
            db.execute("BEGIN IMMEDIATE")
            now = _now()
            db.execute("UPDATE sessions SET revoked_at=? WHERE id=? AND revoked_at IS NULL", (now, session_id))
            dot_bridge.revoke_session_records(db, session_id, now)

    def _token_response(self, session_id: str, access: str, refresh: str, user: dict) -> dict:
        return {"accessToken": session_id + "." + access,
                "accessExpiresIn": ACCESS_SECONDS,
                "refreshToken": session_id + "." + refresh,
                "refreshExpiresIn": REFRESH_SECONDS,
                "user": user,
                "profiles": self.list_profiles(user)}

    @staticmethod
    def _user_info(row) -> dict:
        return {"id": row["id"], "username": row["username"], "role": row["role"]}

    def list_profiles(self, user: dict) -> list[dict]:
        if user["role"] == "owner":
            base = load_owner_profiles(self.owner_profiles_file)
            default_id = base[0]["id"]
            with self._connect() as db:
                rows = db.execute("SELECT id,name,host,port,username,workspace_root,host_fingerprint FROM profiles "
                                  "WHERE user_id=? ORDER BY created_at,id", (user["id"],)).fetchall()
            return base + [{"id": row["id"], "name": row["name"], "host": row["host"],
                            "port": row["port"], "username": row["username"],
                            "workspaceRoot": row["workspace_root"],
                            "hostKeyFingerprint": row["host_fingerprint"], "ownerManaged": False}
                           for row in rows if row["id"] != default_id]
        self.require_member_isolation(user["role"])
        with self._connect() as db:
            rows = db.execute("SELECT id,name,host,port,username,workspace_root,host_fingerprint FROM profiles "
                              "WHERE user_id=? ORDER BY created_at,id", (user["id"],)).fetchall()
        workspace = load_member_workspace(self.owner_profiles_file, user["id"])
        protected_hosts = load_protected_destinations(self.owner_profiles_file, self._owner_profile_hosts())
        protected_addresses = set().union(*(_resolved_addresses(host) for host in protected_hosts))
        return [workspace] + [{"id": row["id"], "name": row["name"], "host": row["host"],
                               "port": row["port"], "username": row["username"],
                               "workspaceRoot": row["workspace_root"],
                               "hostKeyFingerprint": row["host_fingerprint"], "ownerManaged": False}
                              for row in rows
                              if row["host"] not in protected_hosts and
                              not (_resolved_addresses(row["host"]) & protected_addresses)]

    def _owner_profile_hosts(self) -> set[str]:
        with self._connect() as db:
            row = db.execute("SELECT id FROM users WHERE role='owner' LIMIT 1").fetchone()
            if row is None:
                return set()
            profiles = db.execute("SELECT host FROM profiles WHERE user_id=?", (row["id"],)).fetchall()
        return {item["host"] for item in profiles}

    def add_profile(self, user: dict, value: dict) -> dict:
        if user["role"] not in {"owner", "member"}:
            raise AuthError(403, "forbidden", "账号无权添加服务器")
        if user["role"] == "member":
            self.require_member_isolation(user["role"])
        name = value.get("name")
        host = _safe_host(value.get("host"))
        port = value.get("port")
        username = value.get("username")
        workspace_root = _safe_workspace_root(value.get("workspaceRoot"))
        fingerprint = value.get("hostKeyFingerprint")
        if not isinstance(name, str) or not PROFILE_NAME_RE.fullmatch(name.strip()):
            raise AuthError(400, "invalid_profile", "服务器名称无效")
        name = name.strip()
        if not isinstance(port, int) or isinstance(port, bool) or not 1 <= port <= 65535:
            raise AuthError(400, "invalid_profile", "端口无效")
        if not isinstance(username, str) or not re.fullmatch(r"[A-Za-z0-9_.-]{1,64}", username):
            raise AuthError(400, "invalid_profile", "服务器用户名无效")
        if not isinstance(fingerprint, str) or not re.fullmatch(r"SHA256:[A-Za-z0-9+/=_-]{20,100}", fingerprint):
            raise AuthError(400, "invalid_profile", "请提供服务器主机密钥指纹")
        protected_hosts = load_protected_destinations(self.owner_profiles_file, self._owner_profile_hosts())
        workspace_name = load_member_workspace(self.owner_profiles_file, user["id"])["name"].casefold()
        protected_addresses = set().union(*(_resolved_addresses(item) for item in protected_hosts))
        if (name.casefold() == workspace_name or (user["role"] == "member" and host in protected_hosts) or
                bool(_resolved_addresses(host) & protected_addresses)):
            raise AuthError(403, "protected_profile", "该服务器由项目所有者管理，不能添加到个人列表")
        profile_id = uuid.uuid4().hex
        try:
            with self._connect() as db:
                count = db.execute("SELECT count(*) FROM profiles WHERE user_id=?", (user["id"],)).fetchone()[0]
                if count >= 32:
                    raise AuthError(409, "profile_limit", "服务器数量已达上限")
                db.execute("INSERT INTO profiles VALUES(?,?,?,?,?,?,?,?,?)",
                           (profile_id, user["id"], name, host, port, username, workspace_root, fingerprint, _now()))
                if user["role"] == "owner":
                    db.execute("UPDATE sessions SET revoked_at=? WHERE revoked_at IS NULL AND user_id IN "
                               "(SELECT id FROM users WHERE role='member')", (_now(),))
        except sqlite3.IntegrityError as failure:
            raise AuthError(409, "profile_exists", "该服务器名称已存在") from failure
        return next(profile for profile in self.list_profiles(user) if profile["id"] == profile_id)

    def delete_profile(self, user: dict, profile_id: str):
        if user["role"] not in {"owner", "member"}:
            raise AuthError(403, "forbidden", "账号无权删除服务器")
        with self.lock, self._connect() as db:
            db.execute("BEGIN IMMEDIATE")
            cursor = db.execute("DELETE FROM profiles WHERE id=? AND user_id=?", (profile_id, user["id"]))
            if cursor.rowcount and user["role"] == "owner":
                dot_bridge.revoke_profile_records(db, user["id"], profile_id, _now())
                db.execute("UPDATE sessions SET revoked_at=? WHERE revoked_at IS NULL AND user_id IN "
                           "(SELECT id FROM users WHERE role='member')", (_now(),))
        if cursor.rowcount == 0:
            raise AuthError(404, "not_found", "服务器配置不存在")

    def add_ssh_key(self, user: dict, public_key: object) -> dict:
        if user["role"] != "member":
            raise AuthError(403, "forbidden", "此接口只用于朋友的 Andri 工作区")
        if not isinstance(public_key, str) or len(public_key) > 8192:
            raise AuthError(400, "invalid_key", "SSH 公钥无效")
        parts = public_key.strip().split()
        if len(parts) < 2 or parts[0] not in {"ssh-ed25519", "ssh-rsa", "ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384", "ecdsa-sha2-nistp521"}:
            raise AuthError(400, "invalid_key", "仅支持 Ed25519、RSA 或 ECDSA SSH 公钥")
        try:
            blob = base64.b64decode(parts[1], validate=True)
            algorithm_length = int.from_bytes(blob[:4], "big")
            algorithm = blob[4:4 + algorithm_length].decode("ascii")
            if algorithm != parts[0] or algorithm_length < 1 or 4 + algorithm_length >= len(blob):
                raise ValueError("invalid key blob")
            if len(blob) < 32:
                raise ValueError("short key blob")
        except (ValueError, UnicodeDecodeError, base64.binascii.Error) as failure:
            raise AuthError(400, "invalid_key", "SSH 公钥格式无效") from failure
        normalized = parts[0] + " " + base64.b64encode(blob).decode("ascii")
        if len(parts) >= 3 and re.fullmatch(r"[A-Za-z0-9_.@+-]{1,64}", parts[2]):
            normalized += " " + parts[2]
        fingerprint = "SHA256:" + base64.b64encode(hashlib.sha256(blob).digest()).decode("ascii").rstrip("=")
        key_id = uuid.uuid4().hex
        with self._connect() as db:
            active = db.execute("SELECT count(*) FROM member_ssh_keys WHERE user_id=? AND revoked_at IS NULL",
                                (user["id"],)).fetchone()[0]
            if active >= 10:
                raise AuthError(409, "key_limit", "SSH 公钥数量已达上限")
            try:
                db.execute("INSERT INTO member_ssh_keys VALUES(?,?,?,?,?,?,NULL,NULL)",
                           (key_id, user["id"], parts[0], normalized, fingerprint, _now()))
            except sqlite3.IntegrityError:
                existing = db.execute("SELECT id,provisioned_at,revoked_at FROM member_ssh_keys WHERE user_id=? AND fingerprint=?",
                                      (user["id"], fingerprint)).fetchone()
                if existing is not None:
                    if existing["revoked_at"] is not None:
                        db.execute("UPDATE member_ssh_keys SET key_type=?,public_key=?,revoked_at=NULL,"
                                   "provisioned_at=NULL WHERE id=? AND user_id=?",
                                   (parts[0], normalized, existing["id"], user["id"]))
                        return {"id": existing["id"], "fingerprint": fingerprint,
                                "alreadyRegistered": True, "provisioned": False}
                    return {"id": existing["id"], "fingerprint": fingerprint,
                            "alreadyRegistered": True, "provisioned": existing["provisioned_at"] is not None}
                raise AuthError(409, "key_exists", "SSH 公钥已存在")
        return {"id": key_id, "fingerprint": fingerprint, "alreadyRegistered": False, "provisioned": False}

    def list_ssh_keys(self, user: dict) -> list[dict]:
        if user["role"] != "member":
            raise AuthError(403, "forbidden", "此接口只用于朋友的 Andri 工作区")
        with self._connect() as db:
            rows = db.execute("SELECT id,fingerprint,created_at,provisioned_at FROM member_ssh_keys "
                              "WHERE user_id=? AND revoked_at IS NULL ORDER BY created_at,id", (user["id"],)).fetchall()
        return [{"id": row["id"], "fingerprint": row["fingerprint"], "createdAt": row["created_at"],
                 "provisioned": row["provisioned_at"] is not None} for row in rows]

    def revoke_ssh_key(self, user: dict, key_id: str):
        with self._connect() as db:
            cursor = db.execute("UPDATE member_ssh_keys SET revoked_at=? WHERE id=? AND user_id=? AND revoked_at IS NULL",
                                (_now(), key_id, user["id"]))
        if cursor.rowcount == 0:
            raise AuthError(404, "not_found", "SSH 公钥不存在")

    def disable_user(self, user_id: str):
        with self._connect() as db:
            cursor = db.execute("UPDATE users SET status='disabled' WHERE id=? AND role='member'", (user_id,))
            if cursor.rowcount == 0:
                raise AuthError(404, "not_found", "朋友账号不存在")
            db.execute("UPDATE sessions SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL", (_now(), user_id))
            db.execute("UPDATE member_ssh_keys SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL", (_now(), user_id))

    def list_members(self) -> list[dict]:
        with self._connect() as db:
            rows = db.execute("SELECT id,username,status,created_at FROM users WHERE role='member' "
                              "ORDER BY created_at,username_key").fetchall()
        return [{"id": row["id"], "username": row["username"], "status": row["status"],
                 "createdAt": row["created_at"]} for row in rows]

    def reset_member_password(self, user_id: str, password: str):
        password = _password(password)
        salt, digest = _hash_password(password)
        with self._connect() as db:
            cursor = db.execute("UPDATE users SET password_salt=?,password_hash=? WHERE id=? AND role='member'",
                                (salt, digest, user_id))
            if cursor.rowcount == 0:
                raise AuthError(404, "not_found", "朋友账号不存在")
            db.execute("UPDATE sessions SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL", (_now(), user_id))

    def enable_user(self, user_id: str):
        with self._connect() as db:
            cursor = db.execute("UPDATE users SET status='active' WHERE id=? AND role='member'", (user_id,))
        if cursor.rowcount == 0:
            raise AuthError(404, "not_found", "朋友账号不存在")


def _token_from_header(value: str) -> str:
    scheme, separator, token = value.partition(" ")
    if not separator or scheme.lower() != "bearer" or not token:
        raise AuthError(401, "unauthorized", "请先登录")
    return token


def create_handler(store: AuthStore):
    class Handler(http.server.BaseHTTPRequestHandler):
        server_version = "AndriAuth"
        sys_version = ""

        def log_message(self, fmt, *args):
            # Avoid logging usernames, paths, tokens or request bodies.
            return

        def _json(self, status: int, value: dict):
            body = json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(body)

        def _body(self) -> dict:
            raw_length = self.headers.get("Content-Length", "0")
            try:
                length = int(raw_length)
            except ValueError as failure:
                raise AuthError(400, "invalid_request", "请求格式无效") from failure
            if length < 0 or length > MAX_BODY:
                raise AuthError(413, "body_too_large", "请求内容过大")
            try:
                value = json.loads(self.rfile.read(length) or b"{}")
            except (UnicodeDecodeError, json.JSONDecodeError) as failure:
                raise AuthError(400, "invalid_json", "请求格式无效") from failure
            if not isinstance(value, dict):
                raise AuthError(400, "invalid_json", "请求格式无效")
            return value

        def _auth(self):
            user, session_id = store.authenticate(_token_from_header(self.headers.get("Authorization", "")))
            return user, session_id

        def _success(self, value=None):
            self._json(200, {"ok": True, **(value or {})})

        def _error(self, error: AuthError):
            self._json(error.status, {"ok": False, "error": {"code": error.code, "message": error.message}})

        def _dispatch(self):
            path = urllib.parse.urlsplit(self.path).path
            if self.command == "POST" and path == "/v1/auth/login":
                body = self._body()
                peer = self.client_address[0]
                forwarded = self.headers.get("X-Forwarded-For", "")
                if peer in {"127.0.0.1", "::1"} and forwarded:
                    # Trust only the final address appended by the local reverse proxy.
                    candidate = forwarded.split(",")[-1].strip()
                    try:
                        peer = ipaddress.ip_address(candidate).compressed
                    except ValueError:
                        raise AuthError(400, "invalid_forwarded_address", "请求来源无效")
                peer_key = "ip:" + hashlib.sha256(peer.encode("ascii", "ignore")).hexdigest()[:32]
                return self._success(store.login(body.get("username"), body.get("password"), peer_key))
            if self.command == "POST" and path == "/v1/auth/refresh":
                body = self._body()
                return self._success(store.refresh(body.get("refreshToken")))
            if self.command == "POST" and path == "/v1/auth/logout":
                _, session_id = self._auth()
                store.logout(session_id)
                return self._success()
            if self.command == "GET" and path == "/v1/me":
                user, _ = self._auth()
                return self._success({"user": user, "profiles": store.list_profiles(user)})
            if self.command == "GET" and path == "/v1/profiles":
                user, _ = self._auth()
                return self._success({"profiles": store.list_profiles(user)})
            if self.command == "POST" and path == "/v1/me/ssh-keys":
                user, _ = self._auth()
                body = self._body()
                return self._json(201, {"ok": True, "key": store.add_ssh_key(user, body.get("publicKey"))})
            if self.command == "GET" and path == "/v1/me/ssh-keys":
                user, _ = self._auth()
                return self._success({"keys": store.list_ssh_keys(user)})
            match = re.fullmatch(r"/v1/me/ssh-keys/([a-f0-9]{32})", path)
            if self.command == "DELETE" and match:
                user, _ = self._auth()
                store.revoke_ssh_key(user, match.group(1))
                return self._success()
            if self.command == "POST" and path == "/v1/profiles":
                user, _ = self._auth()
                return self._json(201, {"ok": True, "profile": store.add_profile(user, self._body())})
            match = re.fullmatch(r"/v1/profiles/([a-f0-9]{32})", path)
            if self.command == "DELETE" and match:
                user, _ = self._auth()
                store.delete_profile(user, match.group(1))
                return self._success()
            if self.command == "POST" and path == "/v1/admin/users":
                user, _ = self._auth()
                if user["role"] != "owner":
                    raise AuthError(403, "forbidden", "仅所有者可以管理账号")
                body = self._body()
                return self._json(201, {"ok": True, "user": store.create_member(body.get("username"), body.get("password"))})
            if self.command == "GET" and path == "/v1/admin/users":
                user, _ = self._auth()
                if user["role"] != "owner":
                    raise AuthError(403, "forbidden", "仅所有者可以管理账号")
                return self._success({"users": store.list_members()})
            match = re.fullmatch(r"/v1/admin/users/([a-f0-9]{32})/disable", path)
            if self.command == "POST" and match:
                user, _ = self._auth()
                if user["role"] != "owner":
                    raise AuthError(403, "forbidden", "仅所有者可以管理账号")
                store.disable_user(match.group(1))
                return self._success()
            match = re.fullmatch(r"/v1/admin/users/([a-f0-9]{32})/password", path)
            if self.command == "PUT" and match:
                user, _ = self._auth()
                if user["role"] != "owner":
                    raise AuthError(403, "forbidden", "仅所有者可以管理账号")
                store.reset_member_password(match.group(1), self._body().get("password"))
                return self._success()
            match = re.fullmatch(r"/v1/admin/users/([a-f0-9]{32})/enable", path)
            if self.command == "POST" and match:
                user, _ = self._auth()
                if user["role"] != "owner":
                    raise AuthError(403, "forbidden", "仅所有者可以管理账号")
                store.enable_user(match.group(1))
                return self._success()
            if path == "/v1/dot-bridge/grants":
                user, session_id = self._auth()
                if self.command == "POST":
                    return self._json(201, {"ok": True, "grant": dot_bridge.create_grant(store, user, session_id, self._body())})
                if self.command == "GET":
                    return self._success({"grants": dot_bridge.list_grants(store, user, session_id)})
            match = re.fullmatch(r"/v1/dot-bridge/grants/([a-f0-9]{32})", path)
            if match and self.command == "DELETE":
                user, session_id = self._auth()
                dot_bridge.revoke_grant(store, user, session_id, match.group(1))
                return self._success()
            if path == "/v1/dot-bridge/device/claim" and self.command == "POST":
                user, session_id = self._auth()
                return self._success({"command": dot_bridge.claim(store, user, session_id, self._body())})
            if path == "/v1/dot-bridge/device/complete" and self.command == "POST":
                user, session_id = self._auth()
                dot_bridge.complete(store, user, session_id, self._body())
                return self._success()
            if path == "/v1/dot-bridge/commands" and self.command == "POST":
                token = _token_from_header(self.headers.get("Authorization", ""))
                return self._json(202, {"ok": True, "command": dot_bridge.submit(store, token, self._body())})
            match = re.fullmatch(r"/v1/dot-bridge/commands/([a-f0-9]{32})", path)
            if match and self.command == "GET":
                token = _token_from_header(self.headers.get("Authorization", ""))
                return self._success({"command": dot_bridge.status(store, token, match.group(1))})
            if path == "/v1/workbook/items" and self.command == "GET":
                user, _ = self._auth()
                query = urllib.parse.parse_qs(urllib.parse.urlsplit(self.path).query, keep_blank_values=True)
                items = workbook_store.list_items(store, user,
                    kind=query.get("kind", [""])[0], since=query.get("since", ["0"])[0],
                    include_deleted=query.get("includeDeleted", ["false"])[0] == "true",
                    offset=query.get("offset", ["0"])[0], limit=query.get("limit", ["100"])[0])
                return self._success({"items": items, "serverTime": int(time.time() * 1000)})
            if path == "/v1/workbook/items" and self.command == "POST":
                user, _ = self._auth()
                return self._json(201, {"ok": True, "item": workbook_store.save_item(store, user, "", self._body(), creating=True)})
            match = re.fullmatch(r"/v1/workbook/items/([a-f0-9]{32})", path)
            if match and self.command == "GET":
                user, _ = self._auth()
                return self._success({"item": workbook_store.get_item(store, user, match.group(1))})
            if match and self.command == "PUT":
                user, _ = self._auth()
                return self._success({"item": workbook_store.save_item(store, user, match.group(1), self._body())})
            if match and self.command == "DELETE":
                user, _ = self._auth()
                return self._success({"item": workbook_store.delete_item(store, user, match.group(1), self._body())})
            raise AuthError(404, "not_found", "接口不存在")

        def do_GET(self):
            self._handle()

        def do_POST(self):
            self._handle()

        def do_PUT(self):
            self._handle()

        def do_DELETE(self):
            self._handle()

        def do_OPTIONS(self):
            self._json(405, {"ok": False, "error": {"code": "method_not_allowed", "message": "请求方法不支持"}})

        def _handle(self):
            try:
                self._dispatch()
            except (AuthError, dot_bridge.BridgeError) as failure:
                self._error(failure)
            except (BrokenPipeError, ConnectionResetError):
                pass
            except Exception:
                self._json(500, {"ok": False, "error": {"code": "internal_error", "message": "服务暂时不可用"}})

    return Handler


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", required=True)
    parser.add_argument("--owner-profiles", required=True)
    parser.add_argument("--listen", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8760)
    parser.add_argument("--init-owner", action="store_true")
    parser.add_argument("--create-member", metavar="USERNAME")
    args = parser.parse_args()
    store = AuthStore(args.data_dir, args.owner_profiles)
    if args.init_owner:
        username = input("Owner username: ").strip()
        password = getpass.getpass("Owner password: ")
        confirm = getpass.getpass("Confirm password: ")
        if password != confirm:
            raise SystemExit("Passwords do not match")
        print(json.dumps(store.create_initial_owner(username, password), ensure_ascii=False))
        return
    if args.create_member:
        password = getpass.getpass("Member password: ")
        confirm = getpass.getpass("Confirm password: ")
        if password != confirm:
            raise SystemExit("Passwords do not match")
        print(json.dumps(store.create_member(args.create_member, password), ensure_ascii=False))
        return
    if not store.has_users():
        raise SystemExit("Initialize the owner account before starting the service")
    load_owner_profiles(args.owner_profiles)
    server = http.server.ThreadingHTTPServer((args.listen, args.port), create_handler(store))
    server.daemon_threads = True
    try:
        server.serve_forever(poll_interval=0.5)
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
