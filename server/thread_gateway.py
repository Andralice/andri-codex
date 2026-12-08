"""Local Unix WebSocket gateway: resume each chat on its existing writer.

New chats and global configuration stay on the mobile backend. Desktop-owned
chats use the desktop backend without claiming them on another app-server.
No prompts, responses, upstream error messages or credentials are logged.
"""

import argparse
import base64
from concurrent.futures import Future, TimeoutError as FutureTimeout
import hashlib
import json
import os
from pathlib import Path
import socket
import socketserver
import struct
import threading
import time
import subprocess
import sys

from task_monitor_rpc import Rpc, RpcError
from thread_visibility import hidden_from_thread_list
from task_monitor_presentation import MonitorPresentation
from scheduled_tasks import ScheduleError, api as scheduled_task_api
import model_providers


MAX_MESSAGE = 16 * 1024 * 1024


class Client:
    """RFC 6455 framing for the existing SSH app-server proxy transport."""

    def __init__(self, sock):
        self.sock = sock
        self.stream = sock.makefile("rb", buffering=0)
        self.lock = threading.Lock()
        sock.settimeout(15)
        if not self.stream.readline(4096).startswith(b"GET / HTTP/1.1"):
            raise ValueError("Invalid WebSocket request")
        headers = {}
        for _ in range(64):
            line = self.stream.readline(4096)
            if line == b"\r\n":
                break
            if not line or len(line) >= 4096:
                raise ValueError("Invalid WebSocket headers")
            name, value = line.decode("ascii").split(":", 1)
            headers[name.lower()] = value.strip()
        else:
            raise ValueError("Oversized WebSocket headers")
        key = headers.get("sec-websocket-key", "")
        if (headers.get("upgrade", "").lower() != "websocket" or
                headers.get("sec-websocket-version") != "13" or
                "upgrade" not in [s.strip() for s in headers.get("connection", "").lower().split(",")] or
                len(base64.b64decode(key, validate=True)) != 16):
            raise ValueError("Invalid WebSocket handshake")
        accept = base64.b64encode(hashlib.sha1(
            (key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest())
        sock.sendall(b"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\n"
                     b"Connection: Upgrade\r\nSec-WebSocket-Accept: " + accept + b"\r\n\r\n")
        sock.settimeout(None)

    def frame(self, payload, opcode=1):
        size = len(payload)
        prefix = bytes([0x80 | opcode])
        if size < 126:
            prefix += bytes([size])
        elif size < 65536:
            prefix += b"\x7e" + struct.pack("!H", size)
        else:
            prefix += b"\x7f" + struct.pack("!Q", size)
        with self.lock:
            self.sock.sendall(prefix + payload)

    def send(self, message):
        self.frame(json.dumps(message, ensure_ascii=False).encode())

    def exact(self, size):
        data = bytearray()
        while len(data) < size:
            chunk = self.stream.read(size - len(data))
            if not chunk:
                raise ConnectionError("Client closed")
            data.extend(chunk)
        return bytes(data)

    def receive(self):
        fragments = bytearray()
        fragmented = False
        while True:
            first, second = self.exact(2)
            opcode, size = first & 15, second & 127
            if first & 0x70 or not second & 0x80:
                raise ValueError("Invalid client frame")
            if size >= 126:
                size = int.from_bytes(self.exact(2 if size == 126 else 8), "big")
            if size + len(fragments) > MAX_MESSAGE:
                raise ValueError("Oversized client message")
            if opcode >= 8 and (size > 125 or not first & 128):
                raise ValueError("Invalid control frame")
            mask = self.exact(4)
            payload = bytes(b ^ mask[i % 4] for i, b in enumerate(self.exact(size)))
            if opcode == 8:
                raise ConnectionError("Client closed")
            if opcode == 9:
                self.frame(payload, 10)
                continue
            if opcode == 10:
                continue
            if opcode not in (0, 1) or (opcode == 0) != fragmented:
                raise ValueError("Invalid fragmented message")
            fragments.extend(payload)
            if first & 128:
                message = json.loads(fragments)
                if not isinstance(message, dict):
                    raise ValueError("Invalid RPC message")
                return message
            fragmented = True


class Backend:
    def __init__(self, session, name, path, timeout=20):
        self.session, self.name = session, name
        self.rpc = Rpc(path, timeout=timeout, initialize_params=session.initialize_params)
        self.pending = {}
        self.sequence = 0
        self.lock = threading.Lock()
        self.closed = False
        threading.Thread(target=self.read, daemon=True).start()

    def request(self, method, params):
        with self.lock:
            if self.closed:
                raise ConnectionError("Backend unavailable")
            self.sequence += 1
            request_id = "gateway:" + str(self.sequence)
            future = Future()
            self.pending[request_id] = future
            try:
                self.rpc.send({"id": request_id, "method": method, "params": params})
            except Exception:
                self.pending.pop(request_id, None)
                future.set_exception(ConnectionError("Backend unavailable"))
        return future

    def call(self, method, params, timeout=20):
        response = self.request(method, params).result(timeout=timeout)
        if "error" in response:
            raise ConnectionError("Backend query failed")
        return response["result"]

    def send(self, message):
        with self.lock:
            if self.closed:
                raise ConnectionError("Backend unavailable")
            self.rpc.send(message)

    def read(self):
        try:
            while True:
                message = self.rpc.receive(time.monotonic() + 86400 * 365)
                if "method" not in message:
                    with self.lock:
                        future = self.pending.pop(message.get("id"), None)
                    if future:
                        future.set_result(message)
                elif "id" in message:
                    # Different servers may issue the same request ID. Keep the
                    # origin in the ID so user answers return to exactly one.
                    message["id"] = self.session.server_request(self.name, message["id"])
                    self.session.client.send(message)
                else:
                    if message.get("method") == "thread/started":
                        thread = message.get("params", {}).get("thread", {})
                        if hidden_from_thread_list(thread):
                            self.session.hidden_threads.add(thread.get("id", ""))
                            continue
                        message["params"] = {**message.get("params", {}), "thread": self.session.presentation.tag_thread(thread)}
                    tid = message.get("params", {}).get("threadId", "")
                    self.session.presentation.refresh()
                    if (tid and message.get('method') != 'serverRequest/resolved' and tid not in self.session.explicit_threads
                            and (tid in self.session.hidden_threads or tid in self.session.presentation.workers)):
                        continue
                    message = self.session.presentation.notification(message)
                    if message.get("method") == "serverRequest/resolved":
                        params = message.get("params", {})
                        mapped = self.session.resolve_server_request(self.name, params.get("requestId"))
                        if mapped is None:
                            continue
                        message["params"] = {**params, "requestId": mapped}
                    self.session.client.send(message)
        except (OSError, ValueError):
            pass
        finally:
            self.close()

    def close(self):
        with self.lock:
            if self.closed:
                return
            self.closed = True
            pending, self.pending = self.pending, {}
        # Shutdown before closing the buffered stream, waking its reader.
        try:
            self.rpc.sock.shutdown(socket.SHUT_RDWR)
        except OSError:
            pass
        self.rpc.close()
        for future in pending.values():
            future.set_exception(ConnectionError("Backend disconnected; request not replayed"))
        self.session.backend_disconnected(self.name)


class Session:
    def __init__(self, client, paths, monitor_runtime=None):
        self.client, self.paths = client, paths
        self.backends, self.owners = {}, {}
        self.initialize_params = None
        self.monitor_runtime = monitor_runtime
        self.presentation = MonitorPresentation(monitor_runtime)
        self.hidden_threads = set()
        self.explicit_threads = set()
        self.server_requests = {}
        self.server_answered = set()
        self.server_request_lock = threading.Lock()
        self.server_request_sequence = 0
        self.closed = False

    def backend_disconnected(self, name):
        # The phone's socket can outlive a restarted backend. Keeping it open
        # would retain its ready-thread and approval IDs against a new writer.
        # Force the normal phone reconnect/resume flow; never replay a write.
        # An unused optional desktop connection must not interrupt mobile work.
        if self.closed or (name != "mobile" and name not in self.owners.values()):
            return
        try:
            self.client.sock.shutdown(socket.SHUT_RDWR)
        except OSError:
            pass

    def server_request(self, name, original_id):
        with self.server_request_lock:
            for key, origin in self.server_requests.items():
                if origin == (name, original_id):
                    return key
            self.server_request_sequence += 1
            request_id = "gateway-server:" + str(self.server_request_sequence)
            self.server_requests[request_id] = (name, original_id)
        return request_id

    def resolve_server_request(self, name, original_id):
        with self.server_request_lock:
            matches = [key for key, origin in self.server_requests.items() if origin == (name, original_id)]
            for key in matches:
                del self.server_requests[key]
                self.server_answered.discard(key)
        return matches[-1] if matches else None

    def backend(self, name, timeout=20):
        backend = self.backends.get(name)
        if backend is None or backend.closed:
            backend = Backend(self, name, self.paths[name], timeout=timeout)
            self.backends[name] = backend
        return backend

    def route(self, method, params):
        thread_id = params.get("threadId")
        if not thread_id:
            return self.backend("mobile")
        if method != "thread/resume" and thread_id in self.owners:
            return self.backend(self.owners[thread_id])
        owners = []
        for name in self.paths:
            try:
                backend = self.backend(name)
                cursor = None
                while True:
                    page = backend.call("thread/loaded/list", {"limit": 100, "cursor": cursor})
                    if thread_id in page["data"]:
                        owners.append(name)
                        break
                    cursor = page.get("nextCursor")
                    if not cursor:
                        break
            except (OSError, ValueError, RpcError, FutureTimeout):
                # A missing optional desktop service must not prevent new mobile
                # work. Resuming a foreign writer still fails safely upstream.
                if name == "mobile":
                    raise
        if len(owners) > 1:
            raise ValueError("Ambiguous thread ownership")
        name = owners[0] if owners else "mobile"
        self.owners[thread_id] = name
        return self.backend(name)

    def error(self, request_id):
        self.client.send({"id": request_id, "error": {"code": -32001,
                          "message": "连接任务所在的服务失败；请重连后核对任务状态。请求未自动重发。"}})

    def provider_catalog_path(self):
        config_path = Path.home() / ".codex" / "config.toml"
        raw = next((line.split("=", 1)[1].strip() for line in config_path.read_text(encoding="utf-8").splitlines()
                    if line.lstrip().startswith("model_catalog_json") and "=" in line), "")
        try:
            path = json.loads(raw)
        except (TypeError, ValueError):
            path = None
        if not isinstance(path, str) or not path.startswith("/"):
            raise ValueError("模型目录尚未配置为可重载的服务器目录。")
        return path

    def active_provider_id(self):
        config_path = Path.home() / ".codex" / "config.toml"
        try:
            for line in config_path.read_text(encoding="utf-8").splitlines():
                stripped = line.strip()
                if stripped.startswith("model_provider") and "=" in stripped:
                    key, value = stripped.split("=", 1)
                    if key.strip() == "model_provider":
                        return value.strip().strip("\"'")
        except OSError:
            pass
        return ""

    def activate_provider(self, provider):
        provider_id = provider["id"]
        env_key = "ANDRI_PROVIDER_" + provider_id.upper().replace("-", "_") + "_API_KEY"
        edits = [
            {"keyPath": "model_provider", "value": provider_id, "mergeStrategy": "replace"},
            {"keyPath": "model", "value": provider["model"], "mergeStrategy": "replace"},
            {"keyPath": "model_catalog_json", "value": self.provider_catalog_path(), "mergeStrategy": "replace"},
            {"keyPath": f"model_providers.{provider_id}.name", "value": provider["name"], "mergeStrategy": "replace"},
            {"keyPath": f"model_providers.{provider_id}.base_url", "value": provider["base_url"], "mergeStrategy": "replace"},
            {"keyPath": f"model_providers.{provider_id}.env_key", "value": env_key, "mergeStrategy": "replace"},
            {"keyPath": f"model_providers.{provider_id}.wire_api", "value": provider["wire_api"], "mergeStrategy": "replace"},
            {"keyPath": f"model_providers.{provider_id}.requires_openai_auth", "value": False, "mergeStrategy": "replace"},
        ]
        self.backend("mobile").call("config/batchWrite", {"edits": edits, "reloadUserConfig": True})

    def queue_provider_restart(self):
        root = Path(__file__).resolve().parents[1]
        state = Path.home() / ".codex" / "mobile-control" / "provider-activation.json"
        try:
            current = json.loads(state.read_text(encoding="utf-8"))
            if current.get("phase") in ("waiting_for_idle", "restarting", "verifying"):
                return
        except (OSError, ValueError):
            pass
        command = [sys.executable, "-B", str(root / "server" / "restart_when_idle.py"),
                   "--socket", self.paths["mobile"], "--status", str(state),
                   "--check", str(root / "codex" / "checks" / "check_blocking_questions.py")]
        subprocess.Popen(command, cwd=str(root), stdin=subprocess.DEVNULL,
                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                         start_new_session=True, close_fds=True)

    def handle_provider_rpc(self, method, params, request_id):
        try:
            if method == "andri/providers/list":
                rows = model_providers.public_list()
                status_path = Path.home() / ".codex" / "mobile-control" / "provider-activation.json"
                try:
                    status = json.loads(status_path.read_text(encoding="utf-8"))
                    phase = status.get("phase", "")
                except (OSError, ValueError):
                    phase = ""
                result = {"providers": rows, "activation": phase}
            elif method == "andri/providers/save":
                row = model_providers.save(params)
                self.queue_provider_restart()
                result = {"provider": row, "activation": "waiting_for_idle"}
            elif method == "andri/providers/activate":
                row = model_providers.get(params.get("id"))
                if row is None:
                    raise ValueError("找不到这个供应商配置。")
                self.activate_provider(row)
                self.queue_provider_restart()
                result = {"provider": row, "activation": "waiting_for_idle"}
            elif method == "andri/providers/delete":
                provider_id = str(params.get("id", "")).strip().lower()
                if self.active_provider_id() == provider_id:
                    raise ValueError("当前正在使用这个供应商，请先切换到其他模型后再删除。")
                model_providers.delete(provider_id)
                self.queue_provider_restart()
                result = {"deleted": provider_id, "activation": "waiting_for_idle"}
            else:
                raise ValueError("不支持的供应商操作。")
            self.client.send({"id": request_id, "result": result})
        except ValueError as error:
            self.client.send({"id": request_id, "error": {"code": -32602, "message": str(error)}})
        except (OSError, KeyError, TypeError, RuntimeError):
            self.client.send({"id": request_id, "error": {"code": -32602,
                              "message": "供应商配置未能保存；请检查服务器配置后重试。"}})

    def complete(self, future, request_id, backend, method, params=None):
        try:
            response = self.presentation.response(method, params or {}, future.result())
            if method in ("thread/start", "thread/fork", "thread/resume"):
                tid = response.get("result", {}).get("thread", {}).get("id")
                if tid:
                    self.owners[tid] = backend.name
            self.client.send({**response, "id": request_id})
        except (OSError, ValueError):
            try:
                self.error(request_id)
            except OSError:
                pass

    def list_threads(self, request_id, params):
        # Run on a worker: Backend.read must stay free to receive RPC replies.
        # Keep upstream cursors; skip empty filtered pages so a first-page-only
        # mobile refresh can still find real conversations below test records.
        try:
            backend = self.backend("mobile")
            query = dict(params)
            cursors = {query.get("cursor")}
            while True:
                response = backend.request("thread/list", query).result(timeout=20)
                if "error" in response or params.get("attachedToThreadId"):
                    break  # Explicit worker discovery keeps its original semantics.
                page = response["result"]
                rows = [self.presentation.tag_thread(row) for row in page["data"] if not hidden_from_thread_list(row)]
                response = {**response, "result": {**page, "data": self.live_thread_statuses(rows)}}
                cursor = page.get("nextCursor")
                if rows or not cursor:
                    break
                if cursor in cursors:
                    raise ValueError("Repeated thread list cursor")
                cursors.add(cursor)
                query = {**query, "cursor": cursor}
            self.client.send({**response, "id": request_id})
        except (OSError, ValueError, KeyError, RpcError, FutureTimeout):
            try:
                self.error(request_id)
            except OSError:
                pass

    def live_thread_statuses(self, rows):
        # A mobile snapshot can say notLoaded while the desktop writer is active.
        # Read live status only; never resume, subscribe, or change writer ownership.
        needed = {row["id"] for row in rows if row.get("status", {}).get("type") != "active" and row.get("id")}
        active = {}
        deadline = time.monotonic() + 2
        for name in self.paths:
            if name == "mobile" or not needed or time.monotonic() >= deadline:
                continue
            try:
                backend = self.backend(name, timeout=max(.001, deadline - time.monotonic()))
                cursor = None
                seen = set()
                while needed and time.monotonic() < deadline:
                    page = backend.call("thread/loaded/list", {"limit": 100, "cursor": cursor},
                                        timeout=max(.001, deadline - time.monotonic()))
                    for tid in needed.intersection(page["data"]):
                        if time.monotonic() >= deadline:
                            break
                        try:
                            thread = backend.call("thread/read", {"threadId": tid, "includeTurns": False},
                                                  timeout=max(.001, deadline - time.monotonic()))["thread"]
                            if thread["status"]["type"] == "active":
                                active[tid] = thread["status"]
                                needed.discard(tid)
                        except (OSError, ValueError, RpcError, FutureTimeout):
                            continue
                    cursor = page.get("nextCursor")
                    if not cursor or cursor in seen:
                        break
                    seen.add(cursor)
            except (OSError, ValueError, RpcError, FutureTimeout):
                continue  # Optional backend failure must not break the existing list.
        return [{**row, "status": active[row["id"]]} if row.get("id") in active else row for row in rows]

    def handle(self, message):
        method = message.get("method")
        if not method:
            request_id = message.get("id")
            with self.server_request_lock:
                # Keep the mapping until serverRequest/resolved, so the phone
                # can dismiss a question answered here or on the desktop.
                origin = self.server_requests.get(request_id)
                if request_id in self.server_answered:
                    origin = None
                elif origin:
                    self.server_answered.add(request_id)
            if origin:
                name, original_id = origin
                # Do not open a new connection to answer an old approval.
                self.backends[name].send({**message, "id": original_id})
            return
        params = message.get("params") or {}
        if not isinstance(params, dict):
            raise ValueError("Invalid RPC parameters")
        if method == "initialize":
            if self.initialize_params is not None:
                raise ValueError("Already initialized")
            self.initialize_params = params
            self.client.send({"id": message["id"], "result": self.backend("mobile").rpc.initialized})
        elif method == "initialized":
            pass  # Each backend is initialized once by its connection.
        elif self.initialize_params is None:
            raise ValueError("Not initialized")
        elif method == "andri/monitor/overview" and "id" in message:
            try:
                self.client.send({"id": message["id"], "result": self.presentation.overview(params)})
            except (ValueError, TypeError):
                self.client.send({"id": message["id"], "error": {"code": -32602, "message": "管家查询参数无效。"}})
        elif method.startswith("andri/providers/") and "id" in message:
            threading.Thread(target=self.handle_provider_rpc,
                             args=(method, params, message["id"]), daemon=True).start()
        elif method.startswith("andri/schedules/") and "id" in message:
            try:
                if not self.monitor_runtime:
                    raise ScheduleError("scheduler_unavailable")
                config_path = Path(self.monitor_runtime) / "config.json"
                config = json.loads(config_path.read_text())
                result = scheduled_task_api(self.monitor_runtime, config, method, params)
                self.client.send({"id": message["id"], "result": result})
            except ScheduleError as error:
                messages = {
                    "scheduler_unavailable": "定时任务服务尚未配置或暂不可用。",
                    "invalid_thread": "请选择一个持久会话。",
                    "thread_unavailable": "找不到这个会话，或当前服务无法访问它。",
                    "ephemeral_unsupported": "临时会话不能创建定时任务，请选择持久会话。",
                    "invalid_prompt": "任务内容不能为空且不能超过 12000 字。",
                    "invalid_time": "执行时间无效，至少需要提前一分钟。",
                    "invalid_timezone": "时区无效，请刷新后重试。",
                    "invalid_repeat": "重复方式无效。",
                    "invalid_title": "任务标题无效。",
                    "schedule_missing": "定时任务不存在或已取消。",
                    "owner_ambiguous": "这个会话同时由多个服务持有，无法安全操作。",
                    "unknown_method": "不支持的定时任务操作。",
                }
                code = -32020 if error.code == "scheduler_unavailable" else -32602
                self.client.send({"id": message["id"], "error": {"code": code,
                                  "message": messages.get(error.code, "定时任务操作失败，请刷新后重试。")}})
            except (OSError, ValueError, KeyError, TypeError):
                self.client.send({"id": message["id"], "error": {"code": -32020,
                                  "message": "定时任务服务暂不可用；没有重复提交请求。"}})
        elif method == "thread/list" and "id" in message:
            threading.Thread(target=self.list_threads, args=(message["id"], params), daemon=True).start()
        elif "id" in message:
            try:
                if params.get("threadId"):
                    self.explicit_threads.add(params["threadId"])
                backend = self.route(method, params)
                future = backend.request(method, params)
                future.add_done_callback(lambda f: self.complete(f, message["id"], backend, method, params))
            except (OSError, ValueError, RpcError, FutureTimeout):
                self.error(message["id"])
        else:
            self.route(method, params).send(message)

    def close(self):
        self.closed = True
        for backend in list(self.backends.values()):
            backend.close()


class Handler(socketserver.BaseRequestHandler):
    def handle(self):
        session = client = None
        try:
            client = Client(self.request)
            session = Session(client, self.server.paths, self.server.monitor_runtime)
            while True:
                session.handle(client.receive())
        except (OSError, ValueError, KeyError, RpcError, FutureTimeout):
            pass
        finally:
            if session:
                session.close()
            if client:
                client.stream.close()


class Gateway(socketserver.ThreadingUnixStreamServer):
    daemon_threads = True

    def __init__(self, path, paths, monitor_runtime=None):
        self.paths = paths
        self.monitor_runtime = monitor_runtime
        super().__init__(str(path), Handler)
        os.chmod(path, 0o600)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--listen", required=True)
    parser.add_argument("--mobile", required=True)
    parser.add_argument("--desktop", required=True)
    parser.add_argument("--monitor-runtime", default=str(Path(__file__).resolve().parents[1] / "codex/task-monitor/runtime"))
    args = parser.parse_args()
    path = Path(args.listen)
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    # Refuse to replace a live listener or a symlink owned by a daemon.
    if path.is_symlink():
        raise RuntimeError("Remove the retired endpoint symlink before starting the gateway")
    if path.exists():
        probe = socket.socket(socket.AF_UNIX)
        try:
            probe.connect(str(path))
        except ConnectionRefusedError:
            path.unlink()
        else:
            raise RuntimeError("Gateway listener already active")
        finally:
            probe.close()
    with Gateway(path, {"mobile": args.mobile, "desktop": args.desktop}, args.monitor_runtime) as gateway:
        gateway.serve_forever()


if __name__ == "__main__":
    main()
