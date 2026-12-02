#!/usr/bin/env python3
"""Serialize Andri builds in a bounded user-systemd slice, outside chat cgroups."""
import fcntl
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import uuid

CONFIG = Path.home() / ".config/andri-build/config.json"
JVM_ARGS = "-Xmx768m -XX:MaxMetaspaceSize=512m -XX:ActiveProcessorCount=2 -Dfile.encoding=UTF-8"


def run_locked(command, lock_path, environment=None):
    """Keep the lock in the isolated worker until the actual build exits."""
    lock_path = Path(lock_path)
    lock_path.parent.mkdir(parents=True, exist_ok=True)
    with lock_path.open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            print("Andri：已有构建在运行，当前构建排队等待。", file=sys.stderr, flush=True)
            fcntl.flock(lock, fcntl.LOCK_EX)
        child = subprocess.Popen(command, env=environment, start_new_session=True)

        def forward(signum, _frame):
            try:
                os.killpg(child.pid, signum)
            except ProcessLookupError:
                pass

        previous = {sig: signal.signal(sig, forward) for sig in (signal.SIGTERM, signal.SIGINT)}
        try:
            code = child.wait()
            return code if code >= 0 else 128 - code
        finally:
            for sig, handler in previous.items():
                signal.signal(sig, handler)


def main():
    config = json.loads(CONFIG.read_text())
    args = sys.argv[1:]
    worker = bool(args and args[0] == "--worker")
    if worker:
        args.pop(0)
    if not args:
        raise ValueError("请指定 Gradle wrapper 及构建参数。")
    wrapper = Path(args[0]).resolve(strict=True)
    git_dir = subprocess.check_output(
        ["git", "-C", str(wrapper.parent), "rev-parse", "--path-format=absolute", "--git-common-dir"],
        text=True, stderr=subprocess.DEVNULL).strip()
    if Path(git_dir).resolve() != Path(config["git_common_dir"]).resolve():
        raise ValueError("这个 Gradle wrapper 不属于已配置的 Andri 项目。")
    if worker:
        if "/andri-build.slice/" not in Path("/proc/self/cgroup").read_text():
            raise ValueError("构建未进入独立资源组，已停止启动。")
        environment = {**os.environ, "ANDRI_BUILD_ISOLATED": "1"}
        command = [str(wrapper), *args[1:], "--no-daemon", "--max-workers=1",
                   "-Dorg.gradle.jvmargs=" + JVM_ARGS,
                   "-Pkotlin.compiler.execution.strategy=in-process"]
        return run_locked(command, config["lock_path"], environment)
    environment = {**os.environ, "XDG_RUNTIME_DIR": f"/run/user/{os.getuid()}",
                   "DBUS_SESSION_BUS_ADDRESS": f"unix:path=/run/user/{os.getuid()}/bus"}
    unit = "andri-build-" + uuid.uuid4().hex
    # The slice supplies the aggregate budget; the scope also bounds each job.
    command = ["systemd-run", "--user", "--scope", "--quiet", "--collect",
               "--slice=andri-build.slice", "--unit=" + unit,
               "-p", "MemoryHigh=3G", "-p", "MemoryMax=4G", "-p", "MemorySwapMax=1G",
               "-p", "TasksMax=512",
               sys.executable, "-B", str(Path(__file__).resolve()), "--worker", str(wrapper), *args[1:]]
    return subprocess.call(command, env=environment)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        print("Andri 构建保护未能启动：" + str(error), file=sys.stderr)
        sys.exit(1)
