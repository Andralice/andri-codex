#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_HOME="${ANDROID_HOME:-/home/ubuntu/Android/Sdk}"
export ANDROID_HOME ANDROID_SDK_ROOT="$ANDROID_HOME"
BUILD_TOOLS_DIR="${ANDROID_BUILD_TOOLS:-$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d -printf '%f\n' | sort -V | tail -1)}"
APK_SIGNER="$ANDROID_HOME/build-tools/$BUILD_TOOLS_DIR/apksigner"
APK="$PROJECT_ROOT/app/build/outputs/apk/release/app-release.apk"
METADATA="$PROJECT_ROOT/app/build/outputs/apk/release/output-metadata.json"
RELEASE_ROOT="/home/ubuntu/codex/mobile-client/releases"
SHARED_RELEASE_ROOT="${ANDRI_SHARED_RELEASE_ROOT:-/var/lib/andri-downloads/releases}"
NOTES_INPUT="${1:-Server-built Andri Android update.}"
if [[ "$NOTES_INPUT" == @* ]]; then
  NOTES_FILE="${NOTES_INPUT#@}"
  test -f "$NOTES_FILE"
  NOTES="$(cat "$NOTES_FILE")"
else
  NOTES="$NOTES_INPUT"
fi

test -f "$APK"
SIGNER_OUTPUT="$("$APK_SIGNER" verify --print-certs "$APK")"
EXPECTED_CERT="ab9d091292bb569d7247f9d9e7bc3f3dec0b5269d68df44339f90334e430cb15"
if ! grep -Fq "Signer #1 certificate SHA-256 digest: $EXPECTED_CERT" <<<"$SIGNER_OUTPUT"; then
  echo "APK is not signed with this server's persistent release certificate" >&2
  exit 1
fi
mkdir -p "$RELEASE_ROOT"

python3 - "$APK" "$METADATA" "$RELEASE_ROOT" "$NOTES" <<'PY'
import hashlib, json, os, pathlib, shutil, sys, time
apk = pathlib.Path(sys.argv[1])
metadata_root = json.loads(pathlib.Path(sys.argv[2]).read_text())
metadata = metadata_root['elements'][0]
release_root = pathlib.Path(sys.argv[3])
notes = sys.argv[4]
if metadata_root.get('applicationId') != 'com.codexserver.mobile':
    raise SystemExit('Unexpected application ID')
version = metadata['versionName']
code = int(metadata['versionCode'])
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
manifest_path = release_root / 'latest.json'
if manifest_path.exists():
    current = json.loads(manifest_path.read_text())
    current_code = int(current.get('versionCode', 0))
    if code < current_code:
        raise SystemExit(f'versionCode {code} must be greater than published versionCode {current_code}')
    if code == current_code and (version != current.get('versionName') or digest != current.get('sha256')):
        raise SystemExit('Same-version metadata updates are allowed only for the identical published APK')
target = release_root / f"codex-server-{version}-{digest[:12]}.apk"
staged = release_root / f".{target.name}.{os.getpid()}.uploading"
shutil.copyfile(apk, staged)
if hashlib.sha256(staged.read_bytes()).hexdigest() != digest:
    raise SystemExit('Staged APK checksum mismatch')
os.chmod(staged, 0o644)
os.replace(staged, target)
manifest = {
    'versionCode': code,
    'versionName': version,
    'apkPath': str(target),
    'sha256': digest,
    'sizeBytes': target.stat().st_size,
    'notes': notes,
}
# Preserve immutable version records and maintain the catalog before exposing latest.
history_path = release_root / 'history.json'
rows = json.loads(history_path.read_text())['releases'] if history_path.exists() else []
if manifest_path.exists():
    current_row = json.loads(manifest_path.read_text())
    if not any(int(row['versionCode']) == int(current_row['versionCode']) for row in rows):
        rows.append(current_row)
rows.append(manifest)
by_code = {}
for row in rows:
    row_code = int(row['versionCode'])
    previous = by_code.get(row_code)
    if previous and previous['sha256'] != row['sha256']:
        raise SystemExit('Conflicting historical release metadata')
    by_code[row_code] = row
history = {'releases': sorted(by_code.values(), key=lambda row: int(row['versionCode']), reverse=True)}
history_stage = release_root / f".history.json.{os.getpid()}.uploading"
history_stage.write_text(json.dumps(history, ensure_ascii=False, indent=2) + '\n')
os.chmod(history_stage, 0o644)
os.replace(history_stage, history_path)
record_stage = release_root / f".release-{code}.json.{os.getpid()}.uploading"
record_stage.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n')
os.chmod(record_stage, 0o644)
os.replace(record_stage, release_root / f"release-{code}.json")
manifest_stage = release_root / f".latest.json.{os.getpid()}.uploading"
manifest_stage.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n')
os.chmod(manifest_stage, 0o644)
os.replace(manifest_stage, release_root / 'latest.json')
print(f"Published {version} ({digest}) to the local update directory")
PY

if [[ ! -d "$SHARED_RELEASE_ROOT" || ! -w "$SHARED_RELEASE_ROOT" ]]; then
  echo "Published to the legacy owner update directory. Shared member downloads will be enabled after creating $SHARED_RELEASE_ROOT." >&2
  echo "One-time setup: sudo install -d -o ubuntu -g ubuntu -m 0755 /var/lib/andri-downloads /var/lib/andri-downloads/releases" >&2
  exit 0
fi

python3 - "$RELEASE_ROOT" "$SHARED_RELEASE_ROOT" <<'PY'
import hashlib, json, os, pathlib, shutil, sys
source = pathlib.Path(sys.argv[1])
target = pathlib.Path(sys.argv[2])
latest = json.loads((source / "latest.json").read_text())
source_apk = pathlib.Path(latest["apkPath"])
digest = latest["sha256"]
if hashlib.sha256(source_apk.read_bytes()).hexdigest() != digest:
    raise SystemExit("Published APK checksum mismatch before shared copy")
code = int(latest["versionCode"])
manifest_path = target / "latest.json"
history_path = target / "history.json"
rows = json.loads(history_path.read_text())["releases"] if history_path.exists() else []
if manifest_path.exists():
    current = json.loads(manifest_path.read_text())
    if int(current["versionCode"]) > code:
        raise SystemExit("Shared channel already has a newer version")
    if not any(int(row["versionCode"]) == int(current["versionCode"]) for row in rows):
        rows.append(current)
record_path = target / f"release-{code}.json"
if record_path.exists():
    rows.append(json.loads(record_path.read_text()))
for row in rows:
    if int(row["versionCode"]) == code and (row["sha256"] != digest or row["versionName"] != latest["versionName"]):
        raise SystemExit("Conflicting shared release metadata")
    if int(row["versionCode"]) > code:
        raise SystemExit("Shared history already has a newer version")
by_code = {}
for row in rows:
    row_code = int(row["versionCode"])
    previous = by_code.get(row_code)
    if previous and (previous["sha256"] != row["sha256"] or previous["versionName"] != row["versionName"]):
        raise SystemExit("Conflicting shared historical metadata")
    by_code.setdefault(row_code, row)
apk_name = source_apk.name
staged_apk = target / f".{apk_name}.{os.getpid()}.uploading"
shutil.copyfile(source_apk, staged_apk)
if hashlib.sha256(staged_apk.read_bytes()).hexdigest() != digest:
    raise SystemExit("Shared APK checksum mismatch")
os.chmod(staged_apk, 0o644)
os.replace(staged_apk, target / apk_name)
manifest = dict(latest, apkPath=str(target / apk_name))
by_code[code] = manifest
history = {"releases": sorted(by_code.values(), key=lambda row: int(row["versionCode"]), reverse=True)}
# Publish the catalog and immutable record before exposing the new latest.
for name, value in (("history.json", history), (f"release-{code}.json", manifest), ("latest.json", manifest)):
    stage = target / f".{name}.{os.getpid()}.uploading"
    stage.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")
    os.chmod(stage, 0o644)
    os.replace(stage, target / name)
print(f"Shared in-app APK download published to {target / apk_name}")
PY
