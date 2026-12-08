# Multi-user authentication foundation

`multiuser_auth.py` is the first implementation slice for account login and
server-profile ownership. It uses only the Python standard library and keeps
accounts, sessions and member-owned profile metadata in a local SQLite file.
It must run behind an HTTPS reverse proxy and bind to loopback.

## Implemented API

- `POST /v1/auth/login`, `POST /v1/auth/refresh`, `POST /v1/auth/logout`
- `GET /v1/me`, `GET /v1/profiles`
- `POST /v1/profiles`, `DELETE /v1/profiles/{profile-id}` for user-owned
  profiles (the owner may add or remove manual server entries; members can
  manage only their own entries)
- `/v1/workbook/items` provides account-scoped GET/POST and per-item GET/PUT/DELETE.
  Records use stable TiddlyWiki-compatible kinds/fields, optimistic revisions,
  and soft deletion so clients can synchronize without overwriting concurrent edits.

The Work-book website's `工作簿/云端工作簿` page calls this API through a
same-origin HTTPS reverse proxy configured on the Work-book host; its template
is `Work-book/deploy/nginx-workbook-shared.conf.in`.
`server/import_workbook_tiddlers.py`
is a one-time, non-destructive importer for eligible tagged `.tid` files; it
does not replace or rewrite the source wiki. Existing local TiddlyWiki pages
remain available, while the cloud page and Andri native page use the account
database as their shared source.

For an initial import, copy the source `wiki/tiddlers` directory to a protected
temporary directory on the Andri API host, then run the importer as a database
writer with the target account id:

```sh
python3 -B /opt/andri/multiuser/server/import_workbook_tiddlers.py \
  --wiki /path/to/copied/wiki/tiddlers \
  --database /var/lib/andri-auth/accounts.sqlite3 \
  --user-id ACCOUNT_ID
```

The import is repeatable: stable IDs and `INSERT OR IGNORE` avoid duplicate
records. It imports records with supported `wb-kind` fields, tagged templates,
and the three legacy focus slots. Review the reported imported/skipped counts
before exposing the shared page. The original `wiki/` remains untouched.
- `GET/POST /v1/admin/users`, and owner-only enable, disable, and password
  reset operations for friend accounts

Passwords are stored as scrypt hashes. Access tokens expire after 15 minutes;
refresh tokens rotate on every use and remain valid for ten years unless the
user logs out or the owner disables the account or resets its password.
Only token hashes are stored. There is no public registration. Login failures
are throttled by source and account pair. Requests and tokens are not logged.

Owners receive the single fixed Andri server from a protected JSON configuration
and can add other servers manually from the app. Those saved owner servers are
visible only to the owner. Friends receive their private Andri workspace and
their own saved server profiles; they never receive the owner's saved profiles.
Members receive only their own profile rows and can add their own SSH target
metadata. The examples in `owner-profiles.example.json` are placeholders and
must not be deployed. The service rejects a config file writable by group or
other users. It contains no retired-server default.

Before inviting friends, populate `protectedDestinations` with any owner server
addresses that are not represented by a saved owner profile, then set
`memberIsolationReady` to `true`. The API refuses to create friend accounts
until that explicit switch is enabled. Every saved owner server is rejected in
member profiles and blocked by per-Unix-user egress firewall rules, except for
the host shared with the member Andri workspace. That shared host must remain
reachable so members can connect to their own Unix accounts; its owner HOME,
workspace, and `.codex` paths are protected with targeted POSIX ACLs instead.
The rules also block loopback and link-local networks to
keep member processes away from host-local services and metadata endpoints.
Include stable IPv4/IPv6 addresses and hostnames where relevant; the provisioner resolves hostnames when it applies rules. Review this
list whenever server addresses change. General internet access remains enabled,
and no owner SSH keys or Codex credentials are copied into a member account.
When a fixed owner profile shares the Andri host, the root provisioner also
uses POSIX ACLs to hide the owner HOME, workspace, and `.codex` directory from
member UIDs; install Ubuntu’s `acl` package before enabling that configuration.
Each friend gets a distinct Unix UID, private HOME, private `.codex`, and empty
workspace. SSH public keys are installed with OpenSSH's `restrict` option.
The isolation installer copies the active architecture's Codex CLI into the
root-owned `/opt/andri/multiuser/codex-cli` tree and exposes it through
`/usr/local/bin/codex`; it must not depend on the owner's private home. Each
active member gets a separate systemd app-server running as that member UID,
listening on the socket inside that member's `.codex/mobile-control` directory.
The member app-server gets its default Responses model through the local
`andri-member-model-relay.service`. The relay is bound to `127.0.0.1:18081`,
accepts only `GET /v1/models` and `POST /v1/responses`, and always connects to
the configured upstream provider. It reads the owner's provider key in its own
service process; it never writes that key to a member HOME, Codex config, or
log. The per-UID firewall rules permit members to reach only this one loopback
TCP port while continuing to reject other loopback services. Model usage draws
from the owner's provider account and quota. The provisioner creates the
initial shared-provider selection in each member's own Codex config only when
that file does not already exist.
For the Andri profile, the Android SSH launcher derives HOME from the Unix UID,
sets `CODEX_HOME` to that account's `.codex`, and clears inherited XDG config,
data, and cache locations before starting Codex. Install the Codex executable
in a root-controlled location available in member login PATH; do not depend on
an executable or config stored only in the owner's HOME.
The task-monitor runtime and thread-gateway socket remain under the owner's
private directories, so friends run their own Codex process and cannot attach
to the owner's shared task services.

These controls block direct connections from a friend's Andri Unix account to
configured owner-server IP addresses that are not the shared Andri workspace
host, and reject those servers in the friend's saved profile list. General
internet access means this is not a network-wide relay prohibition; preventing
relays would require restricting general egress or mediating every outbound
connection.

## Initial setup

Create a private data directory and a protected owner-profile file, then
initialize the first owner interactively:

```sh
sudo useradd --system --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin andri-auth
sudo install -d -o andri-auth -g andri-auth -m 0700 /var/lib/andri-auth
sudo install -d -o root -g andri-auth -m 0750 /etc/andri
sudo install -o root -g andri-auth -m 0640 owner-profiles.json /etc/andri/owner-profiles.json
sudo install -d -o root -g root -m 0755 /opt/andri/multiuser/server
sudo install -o root -g root -m 0644 server/multiuser_auth.py /opt/andri/multiuser/server/multiuser_auth.py
sudo install -o root -g root -m 0644 server/workbook_store.py /opt/andri/multiuser/server/workbook_store.py
sudo install -o root -g root -m 0644 server/import_workbook_tiddlers.py /opt/andri/multiuser/server/import_workbook_tiddlers.py
sudo install -o root -g root -m 0644 server/provision_member_accounts.py /opt/andri/multiuser/server/provision_member_accounts.py
sudo -u andri-auth python3 -B /opt/andri/multiuser/server/multiuser_auth.py \
  --data-dir /var/lib/andri-auth \
  --owner-profiles /etc/andri/owner-profiles.json \
  --init-owner
```

Create `owner-profiles.json` from the example only after replacing every
placeholder with verified current server values. The `andri-auth` account owns
the database; the root provisioner reads it to create Unix accounts.

The profile file must contain exactly one current Andri server record with a
verified host-key fingerprint. It must be readable by the service account and not
writable by group/other users. The HTTPS reverse proxy must strip incoming
`X-Forwarded-For` and set its own value before forwarding to `127.0.0.1:8760`.
Do not expose port 8760 publicly.

The systemd template `multiuser-auth.service.in` shows the intended low-
privilege, loopback-only service shape. Installation still requires creating
the service account, assigning profile-file read access, configuring TLS and
the Android `ANDRI_AUTH_BASE_URL`, and validating the target host identities.
`nginx-multiuser-auth.conf.in` is the HTTPS reverse-proxy template. Replace
`@AUTH_DOMAIN@`, `@TLS_FULLCHAIN@`, and `@TLS_PRIVATE_KEY@` with the verified
login IP and certificate paths before installing it. For the no-domain setup,
the Android APK pins the self-signed certificate in
`app/src/main/res/raw/andri_auth_certificate.pem`; keep its matching private key
only on the server, never in Git or the APK. Replacing that certificate requires
building and distributing an APK with the replacement certificate. The
configured public endpoint is
`https://113.142.217.35:654`, forwarded by NAT to local port 443. The proxy
overwrites `X-Forwarded-For` with the direct client address and forwards only
to the loopback API; do not expose port 8760 publicly.
Install `multiuser_auth.py` and `provision_member_accounts.py` into a dedicated
root-owned, world-readable code directory such as `/opt/andri/multiuser/server`
(directories `0755`, Python files `0644`). Substitute `@REPO@` with
`/opt/andri/multiuser`; do not point the unprivileged API service at a private
developer checkout.
Install the provisioner as `andri-multiuser-provision.service`, the API as
`andri-multiuser-auth.service`, and enable the provisioner timer. Install
`ssh-provisioning.conf.in` as a drop-in for the active SSH daemon unit, then run
`systemctl daemon-reload`; the drop-in requires provisioning to succeed before
SSH accepts connections after boot.

## Before inviting users

The Android client binds login sessions, SSH keys, host fingerprints,
workspaces, and background workers to the authenticated account/profile. The
provisioner creates distinct Unix identities with a blank `.codex` and empty
workspace. These local changes have not been deployed or accepted on a device.
Until the real Andri profile, protected destination list, member workspace
host, verified fingerprints, HTTPS address, and service installation are
configured, the app cannot issue usable friend accounts and must not be shared.
The provisioning service must run before SSH starts. Install
`ssh-provisioning.conf.in` as a drop-in for the host's SSH service; this makes
SSH wait for per-user firewall and ACL setup at boot. The one-minute timer keeps
new keys, disabled accounts, and firewall state synchronized afterward.

When changing the protected-host list on an active installation, first set
`memberIsolationReady` to `false` and run the provisioner. This immediately
blocks member API use and removes their SSH keys/sessions. Update and verify the
full list while the flag remains false, then set it to `true`. If any protected hostname cannot be resolved, the
provisioner revokes member SSH access until it can apply all network rules.

Members' own private SSH keys remain in Android Keystore. The service stores
member SSH public keys only so the Andri host provisioner can authorize each
distinct Unix identity; private keys are never sent to it. Member-added profile
records are metadata only and use each member's own SSH key.

The owner model relay is installed as a separate systemd service. Install
`member_model_relay.py` under the root-owned multiuser server directory and
install `member-model-relay.service.in` as
`/etc/systemd/system/andri-member-model-relay.service`, then enable and start
that unit.
