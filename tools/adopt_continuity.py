#!/usr/bin/env python3
"""Safe adoption installer for AI Continuity System v4.3.

Usage:
  python tools/adopt_continuity.py /path/to/project
  python tools/adopt_continuity.py /path/to/project --apply

Default is a dry run. Existing files are never overwritten.
"""
from __future__ import annotations
import argparse
from datetime import datetime
from pathlib import Path

PACKAGE_ROOT = Path(__file__).resolve().parents[1]
FILES = [
    ("ai/PROTOCOL.md", "ai/PROTOCOL.md"),
    ("ai/PROJECT.md", "ai/PROJECT.md"),
    ("ai/STATE.md", "ai/STATE.md"),
    ("ai/tasks/_TEMPLATE.md", "ai/tasks/_TEMPLATE.md"),
    ("ai/decisions/_TEMPLATE.md", "ai/decisions/_TEMPLATE.md"),
    ("tools/ai_continuity_check.py", "tools/ai_continuity_check.py"),
    ("tools/new_task.py", "tools/new_task.py"),
]
AGENT_BLOCK = """

<!-- AI-CONTINUITY:BEGIN v4.3 -->
## AI Development Continuity

This project uses the AI Continuity System v4.3.

Before substantial work:
1. Read `ai/STATE.md`.
2. Open the task referenced by `primary_task`, if one exists.
3. Read `ai/PROJECT.md`.
4. Read `ai/PROTOCOL.md`.
5. Inspect the actual workspace before trusting historical notes.
6. Continue the existing task when one exists; do not create a duplicate.
7. Before finishing meaningful work, record durable task history and update `ai/STATE.md` last.

Critical rules:
- User requirements define desired behavior.
- Actual files/code/configuration define current implementation.
- Fresh evidence defines what has actually been verified.
- Never claim `VERIFIED` without appropriate evidence.
- Never discard unexplained uncommitted changes.
- Do not copy full AI responses into continuity files; record durable substance only.
- Explain work to the user in simple, clear English without reducing technical rigor.

The detailed, portable rules are in `ai/PROTOCOL.md`.
<!-- AI-CONTINUITY:END -->
"""

def content(source: str, project_name: str) -> str:
    text = (PACKAGE_ROOT / source).read_text(encoding="utf-8")
    today = datetime.now().strftime("%Y-%m-%d")
    if source == "ai/PROJECT.md":
        text = text.replace("<PROJECT NAME>", project_name).replace("<YYYY-MM-DD>", today)
    elif source == "ai/STATE.md":
        text = text.replace(
            "<YYYY-MM-DD HH:MM TZ>",
            datetime.now().astimezone().strftime("%Y-%m-%d %H:%M %Z"),
        )
    return text

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("target", help="existing project folder")
    ap.add_argument("--apply", action="store_true", help="make changes")
    args = ap.parse_args()
    target = Path(args.target).expanduser().resolve()
    if not target.is_dir():
        raise SystemExit(f"Target is not a directory: {target}")

    print("AI CONTINUITY ADOPTION — v4.3")
    print(f"Target: {target}")
    print(f"Mode: {'APPLY' if args.apply else 'DRY RUN'}\n")
    creates, conflicts = [], []
    for src, dst in FILES:
        p = target / dst
        if p.exists():
            conflicts.append(dst)
            print(f"CONFLICT  {dst}  (existing file preserved)")
        else:
            creates.append((src, dst))
            print(f"CREATE    {dst}")

    agents = target / "AGENTS.md"
    if agents.exists():
        existing = agents.read_text(encoding="utf-8")
        if "<!-- AI-CONTINUITY:BEGIN" in existing:
            agents_action = "unchanged"
            print("AGENTS.md  continuity gateway already present; unchanged")
        else:
            agents_action = "append"
            print("UPDATE    AGENTS.md  (append-only; existing content preserved)")
    else:
        agents_action = "create"
        print("CREATE    AGENTS.md  (continuity gateway)")

    print(f"\nPlanned new files: {len(creates)}")
    print(f"Existing-file conflicts: {len(conflicts)}")
    if conflicts:
        print("\nConflicts require manual review. No existing file will be overwritten.")
    if not args.apply:
        print("\nDRY RUN ONLY — no changes made.")
        print("Run again with --apply after reviewing the plan.")
        return 0

    for src, dst in creates:
        p = target / dst
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content(src, target.name), encoding="utf-8")

    if agents_action == "append":
        with agents.open("a", encoding="utf-8") as f:
            f.write(AGENT_BLOCK)
    elif agents_action == "create":
        agents.write_text("# Project Instructions\n" + AGENT_BLOCK, encoding="utf-8")

    print("\nADOPTION COMPLETE")
    print("No existing project file was overwritten.")
    if conflicts:
        print("WARNING: resolve the listed conflicts before relying on the complete continuity system.")
    print("Next:")
    print("1. Review ai/PROJECT.md and replace project-specific placeholders.")
    print("2. Review ai/STATE.md.")
    print("3. Run: python tools/ai_continuity_check.py")
    return 2 if conflicts else 0

if __name__ == "__main__":
    raise SystemExit(main())
