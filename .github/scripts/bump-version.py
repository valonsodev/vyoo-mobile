#!/usr/bin/env python3
"""Sets the app's version for a release, and writes its Fastlane changelog from CHANGELOG.md.

A changelog already there for the version, written by hand, is kept.
"""

import pathlib
import re
import sys

GRADLE = pathlib.Path("app/build.gradle.kts")
CHANGELOG = pathlib.Path("CHANGELOG.md")
FASTLANE = pathlib.Path("fastlane/metadata/android/en-US/changelogs")
# What F-Droid clients show of a changelog.
FASTLANE_LIMIT = 500


def version_code(version: str) -> int:
    """1.2.3 as 10203, which grows with every version while minor and patch stay under 100."""
    match = re.fullmatch(r"(\d+)\.(\d{1,2})\.(\d{1,2})", version)
    if not match:
        sys.exit(f"cannot make a version code from {version}")
    major, minor, patch = map(int, match.groups())
    return major * 10000 + minor * 100 + patch


def replace_once(text: str, pattern: str, replacement: str) -> str:
    updated, count = re.subn(pattern, replacement, text, count=1, flags=re.MULTILINE)
    if count != 1:
        sys.exit(f"{GRADLE}: nothing matches {pattern}")
    return updated


def latest_changes(changelog: str) -> list[str]:
    """The entries of the newest version, as plain text without scopes or links to commits."""
    section = re.split(r"^#{1,2} .*\d+\.\d+\.\d+.*$", changelog, flags=re.MULTILINE)[1]
    changes = []
    for entry in re.findall(r"^\* (.+)$", section, flags=re.MULTILINE):
        entry = re.sub(r"\s*\(\[[0-9a-f]{7,}\]\([^)]*\)\).*$", "", entry)
        entry = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", entry)
        entry = re.sub(r"^\*\*[^*]+:\*\* ", "", entry)
        changes.append(f"- {entry[:1].upper()}{entry[1:]}")
    return changes


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(f"usage: {sys.argv[0]} VERSION")
    version = sys.argv[1]
    code = version_code(version)

    gradle = GRADLE.read_text()
    gradle = replace_once(gradle, r"versionCode = \d+", f"versionCode = {code}")
    gradle = replace_once(gradle, r'versionName = "[^"]+"', f'versionName = "{version}"')
    GRADLE.write_text(gradle)

    notes = FASTLANE / f"{code}.txt"
    if notes.exists():
        return
    text = ""
    for change in latest_changes(CHANGELOG.read_text()):
        if len(text) + len(change) + 1 > FASTLANE_LIMIT:
            break
        text += change + "\n"
    notes.write_text(text or "- Small fixes and improvements\n")


if __name__ == "__main__":
    main()
