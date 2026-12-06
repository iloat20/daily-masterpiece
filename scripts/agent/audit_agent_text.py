#!/usr/bin/env python3
"""Guard the repository's agent-facing text.

The project keeps one tiny root contract and two short files under docs/agent.
Everything else is user-facing/legal or must be removed rather than left as
stale agent context. This script makes that rule executable.

Usage:
    python scripts/agent/audit_agent_text.py
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
AGENT = ROOT / "AGENT.md"
ALIAS = ROOT / "AGENTS.md"
INVARIANTS = ROOT / "docs" / "agent" / "INVARIANTS.md"
ENFORCEMENT = ROOT / "docs" / "agent" / "ENFORCEMENT.md"

ROOT_LIMIT = 4096
INVARIANTS_LIMIT = 12000
ROOT_BULLET_LIMIT = 12
TEST_COUNT_RE = re.compile(r"\b\d{3}\s*(?:项单测|项单元测试|tests?)\b", re.I)

USER_FACING = {
    "README.md",
    "NOTICE.md",
    "PRIVACY.md",
    "releases/README.md",
}
NORMATIVE = {
    "docs/agent/INVARIANTS.md",
    "docs/agent/ENFORCEMENT.md",
}


def tracked_markdown() -> list[Path]:
    try:
        raw = subprocess.check_output(
            ["git", "ls-files", "-co", "--exclude-standard", "*.md"],
            cwd=ROOT,
            text=True,
        )
    except (OSError, subprocess.CalledProcessError):
        return sorted(p.relative_to(ROOT) for p in ROOT.rglob("*.md"))
    return sorted(
        {
            Path(line)
            for line in raw.splitlines()
            if line and (ROOT / line).is_file()
        }
    )


def status_for(path: Path) -> str:
    posix = path.as_posix()
    if posix == "AGENT.md":
        return "root"
    if posix == "AGENTS.md":
        return "alias"
    if posix in NORMATIVE:
        return "normative"
    if posix in USER_FACING:
        return "user-facing"
    return "unclassified"


def check() -> int:
    failures: list[str] = []

    if not AGENT.is_file():
        failures.append("AGENT.md is missing")
    else:
        text = AGENT.read_text(encoding="utf-8")
        if len(text.encode("utf-8")) > ROOT_LIMIT:
            failures.append(f"AGENT.md exceeds {ROOT_LIMIT} bytes")
        if text.count("\n- ") > ROOT_BULLET_LIMIT:
            failures.append(f"AGENT.md has more than {ROOT_BULLET_LIMIT} rules")
        if "docs/agent/INVARIANTS.md" not in text:
            failures.append("AGENT.md must point at docs/agent/INVARIANTS.md")
        if TEST_COUNT_RE.search(text):
            failures.append("AGENT.md hardcodes a test count")

    if not ALIAS.is_file():
        failures.append("AGENTS.md alias is missing")
    else:
        alias = ALIAS.read_text(encoding="utf-8")
        if len(alias.encode("utf-8")) > 256:
            failures.append("AGENTS.md must stay a tiny alias")
        if "AGENT.md" not in alias:
            failures.append("AGENTS.md must point at AGENT.md")

    if not INVARIANTS.is_file():
        failures.append("docs/agent/INVARIANTS.md is missing")
    else:
        text = INVARIANTS.read_text(encoding="utf-8")
        if len(text.encode("utf-8")) > INVARIANTS_LIMIT:
            failures.append(f"INVARIANTS.md exceeds {INVARIANTS_LIMIT} bytes")
        ids = re.findall(r"^- INV-\d{3}\b", text, re.M)
        if len(ids) < 8:
            failures.append("INVARIANTS.md needs at least 8 numbered rules")
        if TEST_COUNT_RE.search(text):
            failures.append("INVARIANTS.md hardcodes a test count")

    if not ENFORCEMENT.is_file():
        failures.append("docs/agent/ENFORCEMENT.md is missing")

    for path in tracked_markdown():
        if status_for(path) == "unclassified":
            failures.append(f"unclassified Markdown: {path}")

    if failures:
        print("agent-doc check failed:", file=sys.stderr)
        for failure in failures:
            print(f"  - {failure}", file=sys.stderr)
        return 1
    print("agent-doc check passed")
    return 0


def main() -> int:
    return check()


if __name__ == "__main__":
    raise SystemExit(main())
