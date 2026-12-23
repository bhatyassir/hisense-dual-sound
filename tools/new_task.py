#!/usr/bin/env python3
"""
Create a collision-checked task file from the task template.

Usage:
    python tools/new_task.py "Fix HDFC parser regression"
"""

from __future__ import annotations

from pathlib import Path
import argparse
import re
import secrets
from datetime import datetime

ROOT = Path(__file__).resolve().parents[1]
TASK_DIR = ROOT / "ai" / "tasks"
TEMPLATE = TASK_DIR / "_TEMPLATE.md"


def slugify(value: str) -> str:
    value = value.lower()
    value = re.sub(r"[^a-z0-9]+", "-", value).strip("-")
    return value[:48] or "task"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("title")
    args = parser.parse_args()

    if not TEMPLATE.exists():
        raise SystemExit("Missing ai/tasks/_TEMPLATE.md")

    today = datetime.now().strftime("%Y%m%d")
    slug = slugify(args.title)

    for _ in range(100):
        suffix = secrets.token_hex(4).upper()
        task_id = f"T-{today}-{suffix}"
        path = TASK_DIR / f"{task_id}-{slug}.md"

        if path.exists():
            continue

        text = TEMPLATE.read_text(encoding="utf-8")
        text = text.replace("T-YYYYMMDD-XXXXXXXX", task_id)
        text = text.replace("<SHORT TASK TITLE>", args.title)
        text = text.replace("<brief-slug>", slug)
        text = text.replace("<YYYY-MM-DD>", datetime.now().strftime("%Y-%m-%d"))

        path.write_text(text, encoding="utf-8")
        print(task_id)
        print(path.relative_to(ROOT))
        return 0

    raise SystemExit("Could not allocate a collision-free task ID after 100 attempts.")


if __name__ == "__main__":
    main()
