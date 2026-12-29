#!/usr/bin/env python3
"""Rebrand the Wupp fork into Mero Chat.

Text-level changes only: strings resources, string literals in Kotlin, the package id
and the version metadata. Class names stay as they are.
"""
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
JAVA = ROOT / "app/src/main/java"

NEW_NAME = "Mero Chat"
NEW_ID = "com.mero.chat"

STRING_RE = re.compile(r'"(?:[^"\\]|\\.)*"')


def rewrite_strings(path: Path) -> int:
    changed = 0
    out = []
    for line in path.read_text(encoding="utf-8").splitlines(keepends=True):
        # Only touch the text of a <string ...> element, never its name attribute.
        m = re.match(r'(\s*<string\b[^>]*>)(.*)(</string>\s*)$', line, re.S)
        if m and "Wupp" in m.group(2):
            body = m.group(2).replace("Wupp", NEW_NAME)
            line = m.group(1) + body + m.group(3)
            changed += 1
        out.append(line)
    path.write_text("".join(out), encoding="utf-8")
    return changed


def rewrite_kotlin(path: Path) -> int:
    src = path.read_text(encoding="utf-8")
    if "Wupp" not in src:
        return 0
    count = 0

    def repl(m: re.Match) -> str:
        nonlocal count
        lit = m.group(0)
        if "Wupp" not in lit:
            return lit
        count += lit.count("Wupp")
        return lit.replace("Wupp", NEW_NAME)

    src = STRING_RE.sub(repl, src)
    if count:
        path.write_text(src, encoding="utf-8")
    return count


def main() -> None:
    total = 0
    for name in ("values", "values-ar"):
        p = RES / name / "strings.xml"
        if p.exists():
            n = rewrite_strings(p)
            total += n
            print(f"{p.relative_to(ROOT)}: {n} strings")
    for p in JAVA.rglob("*.kt"):
        total += rewrite_kotlin(p)
    print("string literals rewritten:", total)

    # Package id inside resources and code (shortcut targets, notification actions).
    for p in list(RES.rglob("*.xml")) + list(JAVA.rglob("*.kt")):
        src = p.read_text(encoding="utf-8")
        if "com.wupp.app" in src:
            p.write_text(src.replace("com.wupp.app", NEW_ID), encoding="utf-8")
            print("package id:", p.relative_to(ROOT))

    # Locales: English and Arabic only.
    for loc in ("values-es", "values-fr", "values-it", "values-tr"):
        d = RES / loc
        if d.exists():
            shutil.rmtree(d)
            print("removed locale", loc)


if __name__ == "__main__":
    main()
