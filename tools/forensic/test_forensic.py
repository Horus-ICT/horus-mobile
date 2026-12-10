"""Checks horus_forensic.py. Run: python tools/forensic/test_forensic.py

Outside proof: real dumpsys files from MVT's test data (Amnesty International's Mobile Verification Toolkit), fetched
at a fixed commit at test time (MVT's licence does not allow copying them here), checked against the values MVT's own
tests expect from the same files. Plus small inline cases for the analysis.
"""
import os, sys, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import horus_forensic as hf

MVT = "https://raw.githubusercontent.com/mvt-project/mvt/829becf8e7a34af64b3db33089d5b84b0917fdd5/tests/artifacts/android_data/"
n = 0
def ok(m):
    global n; n += 1; print(f"ok {n} - {m}")

def fetch(name):
    try:
        return urllib.request.urlopen(MVT + name, timeout=30).read().decode("utf-8")
    except Exception as e:
        print(f"skip {name}: {e}"); return None

t = fetch("dumpsys_appops.txt")
if t is not None:
    r = hf.parse_appops(t)
    # the same values MVT's test_artifact_dumpsys_appops.py expects
    assert len(r) == 13, len(r)
    assert r[0]["package"] == "com.android.phone" and r[0]["uid"] == "0"
    assert len(r[0]["permissions"]) == 1 and r[0]["permissions"][0]["name"] == "MANAGE_IPSEC_TUNNELS" and r[0]["permissions"][0]["mode"] == "allow"
    assert r[6]["package"] == "com.sec.factory.camera" and len(r[6]["permissions"][1]["entries"]) == 1
    assert len(r[11]["permissions"]) == 4
    assert next(p for p in r[11]["permissions"] if p["name"] == "WAKE_LOCK")["entries"][0]["duration"] == "+126ms"
    ok("appops: real Samsung dump parsed exactly as MVT's own tests expect")
    fb = next(a for a in r if a["package"] == "com.facebook.katana")
    rc = next(p for p in fb["permissions"] if p["name"] == "READ_CONTACTS")["entries"][0]
    assert rc == {"event": "access", "state": "bg-tpd", "time": "2022-03-07 18:05:34.325", "duration": None}
    ok("appops: access time and background state read from a real entry")

t = fetch("dumpsys_accessibility_v14_or_later.txt")
if t is not None:
    acc = hf.parse_accessibility(t)
    assert ("com.malware.accessibility", "com.malware.service.malwareservice") in acc, acc
    ok("accessibility: the enabled service in MVT's Android 14 sample is found")
    res = hf.analyze([], acc, {"com.malware.accessibility": {"path": "/data/app/x/base.apk", "installer": None, "uid": "10200"}}, {})
    assert res["verdict"] == "suspicious" and "outside a store" in res["findings"][0]["what"]
    ok("accessibility: enabled for an app from outside a store is suspicious")

# inline: the analysis rules
ops = hf.parse_appops("""  Uid u0a200:
    state=fgsvc
    Package com.spy.app:
      RECORD_AUDIO (allow):
          Access: [fgsvc-s] 2026-12-01 03:12:44.010 (-9d) duration=+5m2s
      CAMERA (allow):
          Access: [top-s] 2026-12-01 10:00:00.000 (-9d) duration=+3s
  Uid u0a201:
    Package com.whatsapp:
      RECORD_AUDIO (allow):
          Access: [top-s] 2026-12-02 12:00:00.000 (-8d) duration=+20s
  Uid 1000:
    Package com.android.systemui:
      CAMERA (allow):
          Access: [bg-s] 2026-12-02 12:00:00.000 (-8d)
""")
pk = {"com.spy.app": {"path": "/data/app/a/base.apk", "installer": None, "uid": "10200"}, "com.whatsapp": {"path": "/data/app/b/base.apk", "installer": "com.android.vending", "uid": "10201"},
      "com.android.systemui": {"path": "/system_ext/priv-app/SystemUI/SystemUI.apk", "installer": None, "uid": "1000"}}
res = hf.analyze(ops, [], pk, {})
assert [f["package"] for f in res["findings"]] == ["com.spy.app"] and "microphone" in res["findings"][0]["what"], res["findings"]
ok("microphone in a foreground service is flagged; on-screen use and system apps are not")
res = hf.analyze(ops, [], pk, {"com.spy.app": {"name": "TestSpy", "type": "stalkerware"}})
assert res["verdict"] == "compromised" and res["findings"][0]["level"] == "compromised"
ok("a package on the threat pack's list makes the verdict compromised")
assert hf.analyze([], [], {}, {})["verdict"] == "clean"
ok("nothing found: clean")
p = hf.parse_packages("package:/data/app/~~x==/com.spy.app-1/base.apk=com.spy.app  installer=null uid:10200\npackage:/system/app/X/X.apk=com.x installer=com.android.vending uid:1000")
assert p["com.spy.app"] == {"path": "/data/app/~~x==/com.spy.app-1/base.apk", "installer": None, "uid": "10200"} and hf.is_system("com.x", p)
ok("pm list packages: path, installer and uid, with = inside the path")
print(f"\nall {n} checks passed")
