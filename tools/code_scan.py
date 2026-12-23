#!/usr/bin/env python3
"""Runs mobsfscan over app/src and fails on any finding that is not explained in code-scan-known.json.

  pip install mobsfscan==1.2.0 semgrep==1.172.0 && python3 tools/code_scan.py

A known finding is "rule" -> {"why": reason, "files": [where it is expected]}. The same rule in another file is new.
A known entry that no longer occurs is reported, so the list does not grow old. The scan runs on this machine only.
"""
import json, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "..", "app", "src")


def compare(results, known):
    new, seen = [], set()
    for rule, r in results.items():
        files = sorted({re.split(r"(?:^|/)app/src/", f["file_path"].replace("\\", "/"))[-1] for f in r.get("files", [])}) or [""]
        for f in files:
            k = known.get(rule)
            if k and (f == "" or f in k["files"]):
                seen.add((rule, f))
            else:
                new.append((r["metadata"]["severity"], rule, f, r["metadata"]["description"][:200]))
    gone = [(rule, f) for rule, k in known.items() for f in (k["files"] or [""]) if (rule, f) not in seen]
    return new, gone


def main():
    known = json.load(open(os.path.join(HERE, "code-scan-known.json"), encoding="utf-8"))
    out = os.path.join(tempfile.mkdtemp(), "scan.json")
    subprocess.run(["mobsfscan", "--json", "-o", out, os.path.abspath(SRC)], env={**os.environ, "SEMGREP_SEND_METRICS": "off", "SEMGREP_ENABLE_VERSION_CHECK": "0"})
    d = json.load(open(out, encoding="utf-8"))
    if d.get("errors") or len(d.get("results", {})) < 3:
        print(f"::error::The scan did not run properly: {str(d.get('errors'))[:300]}")
        return 2
    new, gone = compare(d["results"], known)
    for sev, rule, f, text in new:
        print(f"::error file=app/src/{f}::{sev} {rule}: {text}")
    for rule, f in gone:
        print(f"::warning::{rule} no longer occurs{' in ' + f if f else ''}; remove it from tools/code-scan-known.json")
    print(f"{len(d['results'])} rules matched, {len(new)} new findings")
    return 1 if new else 0


if __name__ == "__main__":
    sys.exit(main())
