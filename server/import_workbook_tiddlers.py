"""Import an existing Work-book TiddlyWiki directory into the Andri API store.

This is a one-time migration. It never deletes or rewrites the source wiki.
"""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import sqlite3
import sys

import workbook_store


def parse_tiddler(path: Path) -> tuple[str, dict, str]:
    raw = path.read_text(encoding="utf-8")
    header, separator, text = raw.partition("\n\n")
    fields: dict[str, str] = {}
    for line in header.splitlines():
        key, marker, value = line.partition(": ")
        if marker:
            fields[key] = value
    return fields.get("title", path.stem), fields, text if separator else ""


def infer_kind(title: str, fields: dict[str, str]) -> str | None:
    explicit = fields.get("wb-kind")
    if explicit in workbook_store.KINDS:
        return explicit
    tags = set(fields.get("tags", "").split())
    if "模板" in tags or title.endswith("模板"):
        return "template"
    return None


def timestamp(value: str) -> int:
    if not value:
        return 0
    try:
        parsed = datetime.strptime(value[:14], "%Y%m%d%H%M%S").replace(tzinfo=timezone.utc)
        return int(parsed.timestamp() * 1000)
    except ValueError:
        return 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--wiki", required=True, help="Work-book wiki/tiddlers directory")
    parser.add_argument("--database", required=True, help="Andri auth SQLite database")
    parser.add_argument("--user-id", required=True, help="Target Andri account id")
    args = parser.parse_args()
    root = Path(args.wiki).resolve()
    db_path = Path(args.database).resolve()
    if not root.is_dir():
        raise SystemExit("wiki directory does not exist")
    db = sqlite3.connect(db_path)
    db.row_factory = sqlite3.Row
    workbook_store.initialize(db)
    imported = skipped = 0
    for path in sorted(root.glob("*.tid")):
        title, fields, text = parse_tiddler(path)
        if title == "工作簿/今日计划":
            for slot in range(1, 4):
                label = fields.get(f"task-{slot}-text", "").strip()
                if not label:
                    continue
                data = {"wb-label": label, "wb-done": fields.get(f"task-{slot}-done", "no"),
                        "wb-priority": "normal", "wb-due": ""}
                item_id = hashlib.sha256((args.user_id + f"\0{title}\0{slot}").encode("utf-8")).hexdigest()[:32]
                cursor = db.execute("INSERT OR IGNORE INTO workbook_items(id,user_id,kind,data,revision,created_at,updated_at) "
                                    "VALUES(?,?,?,?,1,?,?)", (item_id, args.user_id, "task",
                                    json.dumps(data, ensure_ascii=False, separators=(",", ":")),
                                    timestamp(fields.get("created", "")), timestamp(fields.get("modified", ""))))
                imported += cursor.rowcount
        kind = infer_kind(title, fields)
        if kind is None or title.startswith("$:"):
            skipped += 1
            continue
        data = {key: value for key, value in fields.items() if key not in {"title", "type", "modified", "created"}}
        data["title"] = title
        data["text"] = text
        encoded = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        item_id = hashlib.sha256((args.user_id + "\0" + title).encode("utf-8")).hexdigest()[:32]
        cursor = db.execute("INSERT OR IGNORE INTO workbook_items(id,user_id,kind,data,revision,created_at,updated_at) "
                            "VALUES(?,?,?,?,1,?,?)", (item_id, args.user_id, kind, encoded,
                            timestamp(fields.get("created", "")), timestamp(fields.get("modified", ""))))
        imported += cursor.rowcount
    db.commit()
    db.close()
    print(json.dumps({"imported": imported, "skipped": skipped}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
