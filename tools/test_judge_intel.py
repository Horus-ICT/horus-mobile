"""Offline checks for judge_intel. Run: python3 tools/test_judge_intel.py"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from judge_intel import INTEL_FLOOR, judge_intel

good = {"stalkerware": 138, "c2Domains": 8268, "phishingDomains": 515_725, "popularDomains": 1_564_003}
ok = {"ok": True, "problems": [], "stale": []}
assert judge_intel(5, 6463, good, ok, [])[0] == "ok"
# 2026-12-23, as published: a fresh pack, a green build, and a phishing list of 1,348
r = judge_intel(6, 6463, {**good, "phishingDomains": 1348}, None, [])
assert r[0] == "bad" and "1,348" in r[2], r
for k in INTEL_FLOOR:
    assert judge_intel(1, 1, {**good, k: 0}, ok, [])[0] == "bad", k
assert judge_intel(1, 1, {}, None, [])[0] == "bad"
r = judge_intel(5, 1, good, {"ok": False, "problems": ["oui: 0"], "stale": []}, [])
assert r[0] == "bad" and "oui: 0" in r[2]
assert judge_intel(40, 1, good, ok, [])[0] == "bad"
assert judge_intel(5, 1, good, {**ok, "stale": ["destroylist failed"]}, [])[0] == "warn"
print("ok - a broken, stopped or old threat pack is never called healthy")
