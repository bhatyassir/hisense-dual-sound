#!/usr/bin/env python3
"""
Read-only continuity health checker for AI Continuity System v4.3.

Checks structural invariants plus common false-verification mistakes.
It does not prove narrative truth; source code, Git, and actual test execution remain authoritative.

Usage:
    python tools/ai_continuity_check.py
"""

from __future__ import annotations

from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
STATE = ROOT / "ai" / "STATE.md"
PROJECT = ROOT / "ai" / "PROJECT.md"
TASK_DIR = ROOT / "ai" / "tasks"
DECISION_DIR = ROOT / "ai" / "decisions"

VALID_STATUS = {"PLANNED", "IN_PROGRESS", "BLOCKED", "DONE", "ABANDONED"}
VALID_VERIFICATION = {"NOT_APPLICABLE", "NOT_VERIFIED", "VERIFIED"}

TASK_ID_RE = re.compile(r"^T-\d{8}-[0-9A-Fa-f]{8}$")
TASK_FILENAME_RE = re.compile(r"^T-\d{8}-[0-9A-Fa-f]{8}-.+\.md$")
DECISION_ID_RE = re.compile(r"^D-\d{8}-[0-9A-Fa-f]{8}$")
DECISION_FILENAME_RE = re.compile(r"^D-\d{8}-[0-9A-Fa-f]{8}\.md$")
PLACEHOLDER_RE = re.compile(r"<[^>\n]+>")

PLACEHOLDER_EXCEPTIONS = {
    "<NONE>",
    "<NONE / DETAILS>",
    "<NONE / IMPORTANT CAUTION>",
    "<NONE / N/A>",
}


def parse_frontmatter(text: str) -> dict[str, str]:
    if not text.startswith("---"):
        return {}
    parts = text.split("---", 2)
    if len(parts) < 3:
        return {}
    data: dict[str, str] = {}
    for line in parts[1].splitlines():
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        data[key.strip()] = value.strip().strip('"')
    return data


def strip_code_markup(value: str) -> str:
    return value.strip().strip("`").strip().strip('"').strip("'")


def substantive(value: str) -> bool:
    value = strip_code_markup(value)
    if not value:
        return False
    if value.upper() in {"NONE", "N/A", "NOT APPLICABLE"}:
        return False
    return not PLACEHOLDER_RE.fullmatch(value)


def real_field(text: str, label: str) -> str | None:
    pattern = re.compile(rf"(?im)^\s*-\s*\*\*{re.escape(label)}:\*\*\s*(.+?)\s*$")
    match = pattern.search(text)
    return match.group(1).strip() if match else None


def has_substantive_history_evidence(text: str) -> bool:
    # Each history entry begins with a level-3 heading under ## 6. History.
    sections = re.split(r"(?m)^###\s+.+$", text)
    for entry in sections[1:]:
        if not re.search(r"(?im)^\*\*Evidence\*\*\s*$", entry):
            continue

        result = real_field(entry, "Result / Metric")
        verification = real_field(entry, "Verification")
        evidence_type = real_field(entry, "Type")
        command_or_procedure = real_field(entry, "Command / Procedure")

        # A real evidence record needs a substantive result and verification,
        # plus either a type and procedure/command or a clearly applicable evidence artifact.
        artifact = real_field(entry, "Evidence Artifact")

        if not (result and verification and substantive(result) and substantive(verification)):
            continue

        if strip_code_markup(verification).upper().startswith("VERIFIED"):
            if not (evidence_type and substantive(evidence_type)):
                continue
            if command_or_procedure and substantive(command_or_procedure):
                return True
            if artifact and substantive(artifact):
                return True

        # Non-verified entries can still be evidence; they just don't establish VERIFIED.
    return False


def git_available() -> bool:
    try:
        return subprocess.run(
            ["git", "--version"],
            cwd=ROOT,
            capture_output=True,
            text=True,
            check=False,
        ).returncode == 0
    except OSError:
        return False


def check_git_staleness(project_text: str, warnings: list[str]) -> None:
    """
    Scan durable fact blocks for provenance and report whether tracked paths changed
    after the recorded commit. This is deliberately advisory: a change means re-check,
    not necessarily that the fact is false.
    """
    if not git_available():
        return

    blocks = re.split(r"(?m)^###\s+", project_text)[1:]
    for block in blocks:
        commit_m = re.search(r"(?im)^\*\*Commit:\*\*\s*([0-9a-fA-F]{7,40}|NONE)\s*$", block)
        paths_m = re.search(r"(?im)^\*\*Paths:\*\*\s*(.+?)\s*$", block)
        if not commit_m or not paths_m:
            continue
        commit = commit_m.group(1)
        paths = strip_code_markup(paths_m.group(1))
        if commit == "NONE" or paths.upper() in {"NONE", "N/A"}:
            continue

        path_list = [p.strip() for p in paths.split(",") if p.strip()]
        if not path_list:
            continue

        try:
            proc = subprocess.run(
                ["git", "log", "--oneline", f"{commit}..HEAD", "--", *path_list],
                cwd=ROOT,
                capture_output=True,
                text=True,
                check=False,
            )
        except OSError:
            return

        if proc.returncode == 0 and proc.stdout.strip():
            first_line = block.strip().splitlines()[0] if block.strip() else "durable fact"
            warnings.append(
                f"Possible stale durable fact '{first_line}': relevant paths changed since {commit}."
            )


def main() -> int:
    errors: list[str] = []
    warnings: list[str] = []
    task_meta: list[tuple[str, dict[str, str], Path]] = []

    required = [STATE, PROJECT, TASK_DIR, DECISION_DIR]
    for path in required:
        if not path.exists():
            errors.append(f"Missing required path: {path.relative_to(ROOT)}")

    if TASK_DIR.exists():
        for path in sorted(TASK_DIR.glob("T-*.md")):
            if path.name == "_TEMPLATE.md":
                continue

            text = path.read_text(encoding="utf-8")
            meta = parse_frontmatter(text)
            task_id = meta.get("id", "")

            if not TASK_FILENAME_RE.fullmatch(path.name):
                errors.append(
                    f"{path.relative_to(ROOT)}: filename must be T-YYYYMMDD-XXXXXXXX-slug.md"
                )

            if not TASK_ID_RE.fullmatch(task_id):
                errors.append(f"{path.relative_to(ROOT)}: invalid front-matter id '{task_id}'")

            if meta.get("status") not in VALID_STATUS:
                errors.append(f"{path.relative_to(ROOT)}: invalid status '{meta.get('status')}'")

            if meta.get("verification") not in VALID_VERIFICATION:
                errors.append(
                    f"{path.relative_to(ROOT)}: invalid verification '{meta.get('verification')}'"
                )

            if meta.get("verification") == "VERIFIED":
                if not has_substantive_history_evidence(text):
                    errors.append(
                        f"{path.relative_to(ROOT)}: VERIFIED without substantive evidence in a history entry"
                    )

            # Only warn about placeholders in a live task when they occur in
            # sections likely to be treated as populated records. Completely
            # untouched template sections are normal and not a health warning.
            if meta.get("status") != "PLANNED":
                live_placeholder_hits = []
                for label in [
                    "User Input / Correction",
                    "Understanding / Finding",
                    "Action",
                    "Result",
                    "Result / Metric",
                    "Next Action",
                ]:
                    value = real_field(text, label)
                    if value and PLACEHOLDER_RE.fullmatch(strip_code_markup(value)):
                        live_placeholder_hits.append(label)
                if live_placeholder_hits:
                    warnings.append(
                        f"{path.relative_to(ROOT)}: placeholder values remain in populated/live fields: "
                        + ", ".join(live_placeholder_hits)
                    )

            task_meta.append((task_id, meta, path))

    # Duplicate IDs: do not allow them even if filenames differ.
    seen_tasks: set[str] = set()
    for task_id, _, path in task_meta:
        if not task_id:
            continue
        if task_id in seen_tasks:
            errors.append(f"Duplicate task ID: {task_id}")
        seen_tasks.add(task_id)

    if DECISION_DIR.exists():
        seen_decisions: set[str] = set()
        for path in sorted(DECISION_DIR.glob("D-*.md")):
            if path.name == "_TEMPLATE.md":
                continue
            text = path.read_text(encoding="utf-8")
            meta = parse_frontmatter(text)
            decision_id = meta.get("id", "")

            if not DECISION_FILENAME_RE.fullmatch(path.name):
                errors.append(
                    f"{path.relative_to(ROOT)}: filename must be D-YYYYMMDD-XXXXXXXX.md"
                )

            if not DECISION_ID_RE.fullmatch(decision_id):
                errors.append(
                    f"{path.relative_to(ROOT)}: invalid front-matter id '{decision_id}'"
                )

            if meta.get("status") not in {"PROPOSED", "ACCEPTED", "SUPERSEDED"}:
                errors.append(
                    f"{path.relative_to(ROOT)}: invalid decision status '{meta.get('status')}'"
                )

            if decision_id in seen_decisions:
                errors.append(f"Duplicate decision ID: {decision_id}")
            seen_decisions.add(decision_id)

    if STATE.exists():
        state_text = STATE.read_text(encoding="utf-8")
        state = parse_frontmatter(state_text)
        active = state.get("primary_task", "")
        if active not in ("", "NONE"):
            matches = list(TASK_DIR.glob(f"{active}-*.md"))
            exact = TASK_DIR / f"{active}.md"
            if len(matches) == 0 and not exact.exists():
                errors.append(f"STATE primary_task points to missing task: {active}")
            elif len(matches) > 1:
                errors.append(f"STATE primary_task matches multiple task files: {active}")
            elif len(matches) == 1:
                active_meta = parse_frontmatter(matches[0].read_text(encoding="utf-8"))
                if active_meta.get("status") in {"DONE", "ABANDONED"}:
                    warnings.append(
                        f"STATE primary_task {active} is {active_meta.get('status')}; clear or replace STATE."
                    )

    if PROJECT.exists():
        project_text = PROJECT.read_text(encoding="utf-8")
        if PLACEHOLDER_RE.search(project_text):
            warnings.append("PROJECT.md contains placeholders; expected before project initialization.")
        check_git_staleness(project_text, warnings)

    if errors:
        print("CONTINUITY CHECK: FAIL")
        for item in errors:
            print(f"ERROR: {item}")
    else:
        print("CONTINUITY CHECK: PASS")

    for item in warnings:
        print(f"WARNING: {item}")

    print(f"Tasks checked: {len(task_meta)}")
    if DECISION_DIR.exists():
        decision_count = sum(1 for p in DECISION_DIR.glob("D-*.md") if p.name != "_TEMPLATE.md")
    else:
        decision_count = 0
    print(f"Decisions checked: {decision_count}")
    print("Note: structural checking cannot prove narrative truth.")

    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
