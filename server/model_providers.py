"""Private storage and validation for mobile-managed OpenAI-compatible models."""

import json
import os
from pathlib import Path
import re
import tempfile
from urllib.parse import urlparse


PROVIDER_ID = re.compile(r"^[a-z][a-z0-9_-]{1,39}$")
MODEL_ID = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._:/-]{0,119}$")


def _home():
    return Path.home() / ".codex" / "mobile-control"


def _atomic_json(path, value):
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    os.chmod(path.parent, 0o700)
    fd, temporary = tempfile.mkstemp(prefix=".provider-", dir=path.parent)
    try:
        os.fchmod(fd, 0o600)
        with os.fdopen(fd, "w", encoding="utf-8") as stream:
            json.dump(value, stream, ensure_ascii=False, separators=(",", ":"))
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def _read(path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return default


def public_list():
    data = _read(_home() / "providers.json", {"providers": []})
    return [{k: row[k] for k in ("id", "name", "base_url", "wire_api", "model")}
            for row in data.get("providers", [])]


def get(provider_id):
    provider_id = str(provider_id or "").strip().lower()
    return next((row for row in public_list() if row["id"] == provider_id), None)


def save(params):
    provider_id = str(params.get("id", "")).strip().lower()
    name = str(params.get("name", "")).strip()
    base_url = str(params.get("baseUrl", "")).strip().rstrip("/")
    wire_api = params.get("wireApi")
    model = str(params.get("model", "")).strip()
    api_key = params.get("apiKey")
    if not PROVIDER_ID.fullmatch(provider_id):
        raise ValueError("供应商标识需为 2–40 位小写字母、数字、下划线或连字符，并以字母开头。")
    if not name or len(name) > 80:
        raise ValueError("请填写不超过 80 个字符的供应商名称。")
    parsed = urlparse(base_url)
    if parsed.scheme not in ("https", "http") or not parsed.netloc or parsed.username or parsed.password:
        raise ValueError("API 地址必须是有效的 HTTP 或 HTTPS URL，且不能包含账号密码。")
    if parsed.scheme == "http" and parsed.hostname not in ("localhost", "127.0.0.1", "::1"):
        raise ValueError("非本机 API 地址必须使用 HTTPS。")
    if wire_api != "responses":
        raise ValueError("当前 Codex 仅支持 Responses 接口，不能使用 Chat Completions。")
    if not MODEL_ID.fullmatch(model):
        raise ValueError("模型名称格式无效。")
    if not isinstance(api_key, str) or not api_key.strip() or len(api_key) > 4096:
        raise ValueError("请填写有效的 API 密钥。")
    home = _home()
    profiles_path = home / "providers.json"
    secrets_path = home / "provider-secrets.json"
    profiles = _read(profiles_path, {"providers": []})
    secrets = _read(secrets_path, {})
    if any(p.get("id") == provider_id for p in profiles.get("providers", [])):
        raise ValueError("这个供应商标识已经存在，请使用新的标识。")
    if any(p.get("model") == model for p in profiles.get("providers", [])):
        raise ValueError("另一个供应商已使用这个模型名称，请改用唯一的模型名称。")
    row = {"id": provider_id, "name": name, "base_url": base_url,
           "wire_api": wire_api, "model": model}
    profiles["providers"].append(row)
    secrets["ANDRI_PROVIDER_" + provider_id.upper().replace("-", "_") + "_API_KEY"] = api_key.strip()
    _atomic_json(profiles_path, profiles)
    _atomic_json(secrets_path, secrets)
    return row


def delete(provider_id):
    provider_id = str(provider_id or "").strip().lower()
    profiles_path = _home() / "providers.json"
    secrets_path = _home() / "provider-secrets.json"
    profiles = _read(profiles_path, {"providers": []})
    matching = [row for row in profiles.get("providers", []) if row.get("id") == provider_id]
    if not matching:
        raise ValueError("找不到这个供应商配置。")
    profiles["providers"] = [row for row in profiles.get("providers", []) if row.get("id") != provider_id]
    secrets = _read(secrets_path, {})
    secrets.pop("ANDRI_PROVIDER_" + provider_id.upper().replace("-", "_") + "_API_KEY", None)
    _atomic_json(profiles_path, profiles)
    _atomic_json(secrets_path, secrets)


def load_environment():
    """Load private keys into the app-server process without logging them."""
    path = _home() / "provider-secrets.json"
    values = _read(path, {})
    if not isinstance(values, dict):
        raise ValueError("Invalid private provider secrets file")
    for name, value in values.items():
        if (not re.fullmatch(r"ANDRI_PROVIDER_[A-Z0-9_]+_API_KEY", name) or
                not isinstance(value, str) or not value):
            raise ValueError("Invalid private provider secret entry")
        os.environ[name] = value


def merge_catalog(catalog):
    profiles = _read(_home() / "providers.json", {"providers": []})
    models = catalog.get("models")
    if not isinstance(models, list) or not models:
        return catalog
    template = models[0]
    known = {row.get("slug") for row in models if isinstance(row, dict)}
    for provider in profiles.get("providers", []):
        slug = provider["model"]
        if slug in known:
            continue
        custom = json.loads(json.dumps(template))
        custom.update({"slug": slug, "display_name": provider["name"] + " · " + slug,
                       "description": "自定义供应商模型", "visibility": "list",
                       "supported_in_api": True})
        models.append(custom)
        known.add(slug)
    return catalog
