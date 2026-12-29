#!/usr/bin/env python3
"""Fail when a workflow `run:` block pipes curl/wget output into a shell."""
import pathlib
import re
import sys

SHELLS = r"(?:sudo\s+(?:-\S+\s+)*)?(?:env\s+\S+=\S+\s+)*(?:\S*/)?(?:ba|z|da|k|a)?sh"
# Interpreters only count when they read the script from stdin (no arguments, or `-`).
INTERP = r"(?:python3?|perl|ruby|node)(?=\s*(?:-\s*)?(?:$|[;&|)]))"
PIPE = re.compile(r"\b(?:curl|wget)\b[^\n]*\|\s*(?:(?:" + SHELLS + r")\b|" + INTERP + r")")
PROCSUB = re.compile(r"\b(?:ba|z)?sh\b[^\n]*<\(\s*(?:curl|wget)\b")
SUBST = re.compile(r"\b(?:ba|z)?sh\s+-c\s+[\"']?\$\(\s*(?:curl|wget)\b")


def violations(text):
    # Join backslash continuations so a pipe on the next line is still seen.
    joined = re.sub(r"\\\n\s*", " ", text)
    for n, line in enumerate(joined.splitlines(), 1):
        if line.lstrip().startswith("#"):
            continue
        if PIPE.search(line) or PROCSUB.search(line) or SUBST.search(line):
            yield n, line.strip()


def main(argv):
    root = pathlib.Path(argv[1] if len(argv) > 1 else ".github/workflows")
    bad = 0
    for f in sorted([*root.glob("*.yml"), *root.glob("*.yaml")]):
        for n, line in violations(f.read_text()):
            print(f"{f}: pipes a download into a shell: {line}")
            bad += 1
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
