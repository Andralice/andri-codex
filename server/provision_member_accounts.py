"""Provision isolated Andri Unix accounts from the multi-user auth database.

Run manually as root after profiles are configured and members have registered
their SSH public key. Never run this program as an API request or with user
controlled path/command arguments.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import pwd
import re
import shutil
import socket
import sqlite3
import subprocess
import tempfile
import ipaddress
import shlex
import time

from multiuser_auth import load_member_workspace
from multiuser_auth import load_owner_profiles
from multiuser_auth import load_protected_destinations
from multiuser_auth import MEMBER_USERNAME_PREFIX
from multiuser_auth import address_variants


def _run(*arguments: str, input_text: str | None = None) -> str:
    result = subprocess.run(arguments, input=input_text, text=True, capture_output=True,
                            check=False, timeout=30)
    if result.returncode:
        # Surface the operating-system reason in the root-only systemd journal;
        # without this, a failed useradd/usermod only reports a generic error.
        detail = (result.stderr or result.stdout).strip()
        raise RuntimeError("Account provisioning command failed" +
                           (f": {detail[:500]}" if detail else ""))
    return result.stdout.strip()


def _password_hash() -> str:
    # Create a valid but unknowable Unix password so sshd accepts public-key
    # authentication without enabling a usable shared password.
    import secrets
    random_password = secrets.token_urlsafe(48)
    result = _run("/usr/bin/openssl", "passwd", "-6", "-stdin", input_text=random_password + "\n")
    if not result.startswith("$6$"):
        raise RuntimeError("Unable to create a non-login password hash")
    return result


def _resolved_addresses(host: str) -> set[str]:
    try:
        return {ipaddress.ip_address(host).compressed}
    except ValueError:
        try:
            return {ipaddress.ip_address(answer[4][0].split("%", 1)[0]).compressed
                    for answer in socket.getaddrinfo(host, None, type=socket.SOCK_STREAM)}
        except OSError as failure:
            raise RuntimeError("Unable to resolve a configured server host") from failure


def _owner_profile_hosts(database: str | Path) -> set[str]:
    with sqlite3.connect(database) as db:
        row = db.execute("SELECT id FROM users WHERE role='owner' LIMIT 1").fetchone()
        if row is None:
            return set()
        return {item[0] for item in db.execute("SELECT host FROM profiles WHERE user_id=?", (row[0],)).fetchall()}


def _owner_addresses(profiles_file: str | Path, database: str | Path) -> set[ipaddress.IPv4Address | ipaddress.IPv6Address]:
    owner_hosts = _owner_profile_hosts(database)
    hosts = sorted(load_protected_destinations(profiles_file, owner_hosts))
    hosts.extend(("169.254.169.254", "fd00:ec2::254"))
    addresses = set()
    for host in hosts:
        try:
            address = ipaddress.ip_address(host)
            addresses.update(ipaddress.ip_address(value) for value in address_variants(address))
            continue
        except ValueError:
            pass
        try:
            answers = socket.getaddrinfo(host, None, type=socket.SOCK_STREAM)
        except OSError as failure:
            raise RuntimeError("Unable to resolve a protected server destination") from failure
        if not answers:
            raise RuntimeError("Protected server hostname resolved to no addresses")
        for answer in answers:
            address = ipaddress.ip_address(answer[4][0].split("%", 1)[0])
            addresses.update(ipaddress.ip_address(value) for value in address_variants(address))
    # The fixed Andri profile and the member workspace intentionally share this
    # host. Members must reach their own Unix account over SSH, so protect the
    # owner's paths with ACLs and account separation rather than blocking the
    # whole destination address. Other owner-controlled hosts remain blocked.
    member_host = load_member_workspace(profiles_file, "0" * 32)["host"]
    member_addresses = set()
    for value in _resolved_addresses(member_host):
        member_addresses.add(ipaddress.ip_address(value))
    addresses.difference_update(member_addresses)
    return addresses


def _ensure_egress_denied(uid: int, user_id: str, destinations):
    comment = "andri-m-" + user_id[:20]
    for address in destinations:
        binary = "/usr/sbin/ip6tables" if address.version == 6 else "/usr/sbin/iptables"
        prefix = 128 if address.version == 6 else 32
        destination = f"{address.compressed}/{prefix}"
        rule = ["-m", "owner", "--uid-owner", str(uid), "-d", destination,
                "-m", "comment", "--comment", comment, "-j", "REJECT"]
        check = subprocess.run([binary, "-w", "-C", "OUTPUT", *rule], check=False,
                               capture_output=True, timeout=10)
        if check.returncode == 0:
            continue
        result = subprocess.run([binary, "-w", "-I", "OUTPUT", "1", *rule], check=False,
                                capture_output=True, timeout=10)
        if result.returncode:
            detail = (result.stderr or result.stdout).decode("utf-8", "replace").strip()
            raise RuntimeError("Unable to apply member network isolation rule" +
                               (f": {detail[:500]}" if detail else ""))


def _ensure_local_network_denied(uid: int, user_id: str):
    comment = "andri-m-" + user_id[:20] + "-local"
    rules = [
        ("/usr/sbin/iptables", ["-m", "owner", "--uid-owner", str(uid), "-o", "lo",
                                "-m", "comment", "--comment", comment, "-j", "REJECT"]),
        ("/usr/sbin/iptables", ["-m", "owner", "--uid-owner", str(uid), "-d", "169.254.0.0/16",
                                "-m", "comment", "--comment", comment, "-j", "REJECT"]),
        ("/usr/sbin/ip6tables", ["-m", "owner", "--uid-owner", str(uid), "-d", "fe80::/10",
                                  "-m", "comment", "--comment", comment, "-j", "REJECT"]),
    ]
    for binary, rule in rules:
        check = subprocess.run([binary, "-w", "-C", "OUTPUT", *rule], check=False,
                               capture_output=True, timeout=10)
        if check.returncode == 0:
            continue
        result = subprocess.run([binary, "-w", "-I", "OUTPUT", "1", *rule], check=False,
                                capture_output=True, timeout=10)
        if result.returncode:
            raise RuntimeError("Unable to apply member local-network isolation rule")

    # Allow access only to the fixed-upstream model relay. Keep the general
    # loopback rejection above this narrow exception in the chain ordering.
    relay_rule = ["-m", "owner", "--uid-owner", str(uid), "-o", "lo",
                  "-p", "tcp", "--dport", "18081",
                  "-m", "comment", "--comment", "andri-m-" + user_id[:20] + "-relay",
                  "-j", "ACCEPT"]
    relay_check = subprocess.run(["/usr/sbin/iptables", "-w", "-C", "OUTPUT", *relay_rule],
                                 check=False, capture_output=True, timeout=10)
    if relay_check.returncode:
        result = subprocess.run(["/usr/sbin/iptables", "-w", "-I", "OUTPUT", "1", *relay_rule],
                                check=False, capture_output=True, timeout=10)
        if result.returncode:
            raise RuntimeError("Unable to allow member access to the fixed model relay")


def _ensure_member_model_config(codex_home: Path, uid: int, gid: int):
    config = codex_home / "config.toml"
    if config.is_symlink():
        raise RuntimeError("Member Codex config cannot be a symlink")
    if not config.exists():
        content = ("model = \"gpt-6-luna\"\n"
                   "model_provider = \"andri_shared\"\n"
                   "web_search = \"live\"\n\n"
                   "[model_providers.andri_shared]\n"
                   "name = \"Andri shared model\"\n"
                   "base_url = \"http://127.0.0.1:18081/v1\"\n"
                   "wire_api = \"responses\"\n"
                   "requires_openai_auth = false\n")
        fd, temporary = tempfile.mkstemp(prefix=".member-config-", dir=codex_home)
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as stream:
                stream.write(content)
                stream.flush()
                os.fsync(stream.fileno())
            os.chown(temporary, uid, gid)
            os.chmod(temporary, 0o600)
            os.replace(temporary, config)
        finally:
            try:
                os.unlink(temporary)
            except FileNotFoundError:
                pass


def _remove_member_firewall_rules(user_id: str):
    comment = "andri-m-" + user_id[:20]
    for binary in ("/usr/sbin/iptables", "/usr/sbin/ip6tables"):
        result = subprocess.run([binary, "-w", "-S", "OUTPUT"], check=False,
                                capture_output=True, text=True, timeout=10)
        if result.returncode:
            raise RuntimeError("Unable to inspect existing member network rules")
        for line in result.stdout.splitlines():
            parts = shlex.split(line)
            if len(parts) < 3 or parts[0] != "-A":
                continue
            try:
                marker = parts[parts.index("--comment") + 1]
            except (ValueError, IndexError):
                continue
            if marker not in {comment, comment + "-local", comment + "-relay"}:
                continue
            deleted = subprocess.run([binary, "-w", "-D", "OUTPUT", *parts[1:]],
                                     check=False, capture_output=True, timeout=10)
            if deleted.returncode:
                raise RuntimeError("Unable to replace an old member network rule")


def _member_app_server_socket(username: str) -> Path:
    return Path("/var/lib/andri-members") / username / ".codex" / "mobile-control" / "app-server.sock"


def _stop_member_app_server(username: str):
    unit = f"andri-member-app-server@{username}.service"
    active = subprocess.run(["/usr/bin/systemctl", "is-active", "--quiet", unit],
                            check=False, capture_output=True, timeout=10)
    if active.returncode:
        return
    _run("/usr/bin/systemctl", "stop", unit)


def _start_member_app_server(username: str):
    unit = f"andri-member-app-server@{username}.service"
    _run("/usr/bin/systemctl", "start", unit)
    endpoint = _member_app_server_socket(username)
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        if endpoint.is_socket():
            return
        time.sleep(0.2)
    raise RuntimeError("Member Codex app-server did not create its control socket")


def _ensure_member_login_state(username: str, active: bool):
    account = pwd.getpwnam(username)
    result = subprocess.run(["/usr/bin/passwd", "-S", username], check=False,
                            capture_output=True, text=True, timeout=10)
    fields = result.stdout.split()
    if result.returncode or len(fields) < 2:
        raise RuntimeError("Unable to inspect member Unix account status")
    locked = fields[1] in {"L", "LK"}
    desired_shell = "/bin/bash" if active else "/usr/sbin/nologin"
    if active and (locked or account.pw_shell != desired_shell):
        _run("/usr/sbin/usermod", "--unlock", "--shell", desired_shell, username)
    elif not active and (not locked or account.pw_shell != desired_shell):
        _run("/usr/sbin/usermod", "--lock", "--shell", desired_shell, username)


def _isolation_policy_hash(profiles_file: str | Path, addresses, database: str | Path) -> str:
    owner_profiles = load_owner_profiles(profiles_file)
    dynamic_owner_hosts = _owner_profile_hosts(database)
    member_profile = load_member_workspace(profiles_file, "0" * 32)
    value = {
        "owners": [{key: profile[key] for key in ("host", "username", "workspaceRoot")}
                   for profile in owner_profiles],
        "ownerHosts": sorted(dynamic_owner_hosts),
        "member": {key: member_profile[key] for key in ("host", "username", "workspaceRoot")},
        # Runtime code updates do not change the firewall/ACL policy. Hash only
        # the resolved policy inputs so a routine bug fix does not temporarily
        # remove valid member rules.
        "addresses": sorted(address.compressed for address in addresses),
    }
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


def _deny_local_owner_paths(username: str, user_id: str, profiles_file: str | Path, database: str | Path):
    """Use targeted ACLs when an owner profile shares the Andri workspace host."""
    acl_tool = shutil.which("setfacl")
    member_host = load_member_workspace(profiles_file, user_id)["host"]
    member_addresses = _resolved_addresses(member_host)
    private_paths = set()
    owner_profiles = load_owner_profiles(profiles_file)
    with sqlite3.connect(database) as db:
        owner = db.execute("SELECT id FROM users WHERE role='owner' LIMIT 1").fetchone()
        if owner is not None:
            rows = db.execute("SELECT host,workspace_root,username FROM profiles WHERE user_id=?", (owner[0],)).fetchall()
            owner_profiles.extend({"host": row[0], "workspaceRoot": row[1], "username": row[2]} for row in rows)
    for profile in owner_profiles:
        if not (member_addresses & _resolved_addresses(profile["host"])):
            continue
        private_paths.add(profile["workspaceRoot"])
        try:
            owner_home = Path(pwd.getpwnam(profile["username"]).pw_dir)
        except KeyError:
            continue
        private_paths.add(str(owner_home))
        private_paths.add(str(owner_home / ".codex"))
    if not private_paths:
        return
    if not acl_tool:
        raise RuntimeError("Install the acl package before provisioning shared-host profiles")
    for raw_path in sorted(private_paths):
        candidate = Path(raw_path)
        if not candidate.exists() or candidate.is_symlink():
            raise RuntimeError("Protected owner workspace path is missing or unsafe")
        resolved = candidate.resolve(strict=True)
        if not resolved.is_dir() or resolved == Path("/"):
            raise RuntimeError("Protected owner workspace path must be a real directory")
        result = subprocess.run([acl_tool, "-m", f"u:{username}:---", "--", str(resolved)],
                                check=False, capture_output=True, timeout=10)
        if result.returncode:
            raise RuntimeError("Unable to deny member access to an owner workspace path")


def _replace_authorized_keys(account, content: str) -> str:
    home = Path(account.pw_dir)
    ssh_dir = home / ".ssh"
    if ssh_dir.is_symlink():
        ssh_dir.unlink()
    elif ssh_dir.exists() and not ssh_dir.is_dir():
        ssh_dir.unlink()
    ssh_dir.mkdir(mode=0o700, parents=True, exist_ok=True)
    os.chown(ssh_dir, account.pw_uid, account.pw_gid)
    os.chmod(ssh_dir, 0o700)
    authorized_keys = ssh_dir / "authorized_keys"
    previous = ""
    if authorized_keys.is_file() and not authorized_keys.is_symlink():
        previous = authorized_keys.read_text(encoding="ascii")
    fd, temp_name = tempfile.mkstemp(prefix=".authorized_keys-", dir=ssh_dir)
    try:
        with os.fdopen(fd, "w", encoding="ascii") as stream:
            stream.write(content)
            stream.flush()
            os.fsync(stream.fileno())
        os.chown(temp_name, account.pw_uid, account.pw_gid)
        os.chmod(temp_name, 0o600)
        os.replace(temp_name, authorized_keys)
    finally:
        try:
            os.unlink(temp_name)
        except FileNotFoundError:
            pass
    return previous


def _revoke_member_access(username: str, account):
    _stop_member_app_server(username)
    _run("/usr/sbin/usermod", "--lock", "--shell", "/usr/sbin/nologin", username)
    result = subprocess.run(["/usr/bin/pkill", "-KILL", "-u", username],
                            check=False, capture_output=True, timeout=10)
    if result.returncode not in (0, 1):
        raise RuntimeError("Unable to close sessions for a member account")
    _replace_authorized_keys(account, "")


def _revoke_all_members(members):
    for row in members:
        user_id = row["id"]
        if not re.fullmatch(r"[a-f0-9]{32}", user_id):
            raise RuntimeError("Invalid account identity in database")
        # Keep this source-controlled so broken profile JSON cannot prevent us
        # from locating and revoking existing member Unix accounts.
        username = MEMBER_USERNAME_PREFIX + user_id[:12]
        try:
            account = pwd.getpwnam(username)
        except KeyError:
            continue
        expected_home = Path("/var/lib/andri-members") / username
        if Path(account.pw_dir) != expected_home or expected_home.is_symlink():
            _revoke_member_access(username, account)
            raise RuntimeError("Member Unix account has an unexpected home")
        _revoke_member_access(username, account)
    print("Member isolation is unavailable; friend SSH access was revoked")


def sync(data_dir: str | Path, profiles_file: str | Path):
    if os.geteuid() != 0:
        raise PermissionError("Run member account provisioning as root")
    database = Path(data_dir).resolve() / "accounts.sqlite3"
    if not database.is_file():
        raise RuntimeError("Multi-user auth database is missing")
    service_user = pwd.getpwnam("andri-auth")
    with sqlite3.connect(database) as db:
        db.row_factory = sqlite3.Row
        members = db.execute("SELECT id,status FROM users WHERE role='member' ORDER BY created_at,id").fetchall()
        key_rows = db.execute("SELECT id,user_id,public_key FROM member_ssh_keys WHERE revoked_at IS NULL "
                              "ORDER BY created_at,id").fetchall()
    keys_by_user: dict[str, list[sqlite3.Row]] = {}
    for row in key_rows:
        keys_by_user.setdefault(row["user_id"], []).append(row)
    try:
        protected_destinations = _owner_addresses(profiles_file, database)
    except Exception:
        _revoke_all_members(members)
        return
    policy_hash = _isolation_policy_hash(profiles_file, protected_destinations, database)
    policy_marker = Path("/var/lib/andri-members/.isolation-policy.sha256")
    previous_policy = policy_marker.read_text(encoding="ascii").strip() if policy_marker.is_file() else ""
    policy_changed = previous_policy != policy_hash
    if policy_changed:
        _revoke_all_members(members)
        for row in members:
            user_id = row["id"]
            if re.fullmatch(r"[a-f0-9]{32}", user_id):
                _remove_member_firewall_rules(user_id)

    # The service config is root-controlled; still constrain account homes to
    # the dedicated member tree to prevent a config mistake from chowning paths.
    for row in members:
        user_id = row["id"]
        if not re.fullmatch(r"[a-f0-9]{32}", user_id):
            raise RuntimeError("Invalid account identity in database")
        profile = load_member_workspace(profiles_file, user_id)
        username = profile["username"]
        home = Path(profile["workspaceRoot"]).parent
        if (home.parent != Path("/var/lib/andri-members") or
                not username.startswith(MEMBER_USERNAME_PREFIX) or
                not re.fullmatch(r"[a-z][a-z0-9_-]{1,10}[a-f0-9]{12}", username)):
            raise RuntimeError("Member workspace must stay under /var/lib/andri-members")
        # Members may traverse directly to their own private home, but cannot
        # enumerate other member account names under the shared base.
        home.parent.mkdir(mode=0o711, parents=True, exist_ok=True)
        if home.parent.is_symlink() or home.parent.stat().st_uid != 0:
            raise RuntimeError("Member account base must be a root-owned real directory")
        os.chmod(home.parent, 0o711)
        try:
            account = pwd.getpwnam(username)
            if Path(account.pw_dir).resolve() != home:
                raise RuntimeError("Existing Unix account has an unexpected home")
        except KeyError:
            if home.is_symlink():
                raise RuntimeError("Member account home cannot be a symlink")
            _run("/usr/sbin/useradd", "--system", "--user-group", "--create-home",
                 "--home-dir", str(home), "--shell", "/bin/bash", "--password", _password_hash(), username)
            account = pwd.getpwnam(username)

        if (Path(account.pw_dir) != home or home.is_symlink() or not home.is_dir() or
                home.resolve(strict=True) != home):
            raise RuntimeError("Member account home is missing or unsafe")

        active = row["status"] == "active"
        # Keep the Unix home private as well as its managed subdirectories.
        # The account still has normal SSH access to its own home contents.
        os.chown(home, account.pw_uid, account.pw_gid)
        os.chmod(home, 0o700)
        user_keys = keys_by_user.get(user_id, []) if active else []
        keys = sorted({row["public_key"] for row in user_keys})
        content = "".join("restrict " + key + "\n" for key in keys)

        workspace = Path(profile["workspaceRoot"])
        codex_home = home / ".codex"
        for directory in (workspace, codex_home, codex_home / "mobile-control",
                          home / ".cache", home / ".local", home / ".local" / "share"):
            directory.mkdir(mode=0o700, parents=True, exist_ok=True)
            if directory.is_symlink():
                raise RuntimeError("Member workspace paths cannot be symlinks")
            os.chown(directory, account.pw_uid, account.pw_gid)
            os.chmod(directory, 0o700)
        _ensure_member_model_config(codex_home, account.pw_uid, account.pw_gid)
        try:
            _ensure_member_login_state(username, active)
            _ensure_egress_denied(account.pw_uid, user_id, protected_destinations)
            _ensure_local_network_denied(account.pw_uid, user_id)
            _deny_local_owner_paths(username, user_id, profiles_file, database)
        except Exception:
            _revoke_member_access(username, account)
            print(f"{username}: isolation failed; SSH access revoked")
            continue
        previous_keys = _replace_authorized_keys(account, content)
        if previous_keys != content:
            _stop_member_app_server(username)
            result = subprocess.run(["/usr/bin/pkill", "-KILL", "-u", username],
                                    check=False, capture_output=True, timeout=10)
            if result.returncode not in (0, 1):
                raise RuntimeError("Unable to close sessions after SSH key change")
        if active and user_keys:
            with sqlite3.connect(database) as db:
                db.executemany("UPDATE member_ssh_keys SET provisioned_at=? WHERE id=? AND user_id=? AND revoked_at IS NULL",
                               [(int(time.time()), row["id"], user_id) for row in user_keys])
            try:
                _start_member_app_server(username)
            except Exception:
                _revoke_member_access(username, account)
                raise
        else:
            _stop_member_app_server(username)
        print(f"{username}: {'active' if active else 'disabled'}, {len(keys)} SSH key(s)")
    policy_marker.parent.mkdir(mode=0o755, parents=True, exist_ok=True)
    fd, marker_temp = tempfile.mkstemp(prefix=".isolation-policy-", dir=policy_marker.parent)
    try:
        with os.fdopen(fd, "w", encoding="ascii") as stream:
            stream.write(policy_hash + "\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.chown(marker_temp, 0, 0)
        os.chmod(marker_temp, 0o600)
        os.replace(marker_temp, policy_marker)
    finally:
        try:
            os.unlink(marker_temp)
        except FileNotFoundError:
            pass
    with sqlite3.connect(database) as db:
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    for candidate in (database, Path(str(database) + "-wal"), Path(str(database) + "-shm")):
        if candidate.exists():
            os.chown(candidate, service_user.pw_uid, service_user.pw_gid)
            os.chmod(candidate, 0o600)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", required=True)
    parser.add_argument("--owner-profiles", required=True)
    args = parser.parse_args()
    sync(args.data_dir, args.owner_profiles)


if __name__ == "__main__":
    main()
