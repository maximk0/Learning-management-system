#!/usr/bin/env python3
"""Check whitespace and source layout for submitted files."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
SUFFIXES = {".java", ".sql", ".html", ".css", ".yaml", ".yml", ".py", ".md", ".xml"}
paths = [ROOT / "README.md", ROOT / "compose.yml", ROOT / "pom.xml"]
for directory in ("src", "scripts", ".github"):
    paths.extend(path for path in (ROOT / directory).rglob("*") if path.suffix in SUFFIXES)
issues = []
for path in sorted(paths):
    data = path.read_bytes()
    if not data.endswith(b"\n") or data.endswith(b"\n\n"):
        issues.append(f"{path.relative_to(ROOT)}: expected a single final newline")
    for line_number, line in enumerate(data.decode("utf-8").splitlines(), start=1):
        if line.rstrip() != line or "\t" in line:
            issues.append(f"{path.relative_to(ROOT)}:{line_number}: trailing whitespace or tab")
        if path.suffix == ".java" and line and len(line) - len(line.lstrip()) in (1, 2, 3):
            issues.append(f"{path.relative_to(ROOT)}:{line_number}: indent by four spaces")
if issues:
    print("\n".join(issues), file=sys.stderr)
    sys.exit(1)
print(f"Style check passed for {len(paths)} files.")
