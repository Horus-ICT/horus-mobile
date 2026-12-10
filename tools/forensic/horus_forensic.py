#!/usr/bin/env python3
"""
Horus forensic check: is this Android phone compromised, in Android's own words.

Run from a computer with the phone connected by USB (USB debugging on). It reads what Android itself records and the
app cannot see from inside the phone:

  * dumpsys appops        every app's recent use of the camera, microphone, location, SMS, contacts and call log,
                          with the state it was in (top = on screen, fgsvc = foreground service, bg/cch = background)
  * dumpsys accessibility which apps the system has bound as Accessibility services right now
  * pm list packages      every app with its installer and uid

and checks them against the signed Horus threat pack (stalkerware and mercenary spyware packages). It writes
the raw files with their SHA-256 (so the evidence can be checked later), report.json and report.html.

Nothing is sent anywhere, and nothing on the phone is changed. Horus Sec can call this script; it needs only Python 3
and adb. Usage:
  python horus_forensic.py --out case-01 [--intel horus-intel.json] [--serial SERIAL]
  python horus_forensic.py --out case-01 --from-dir earlier-case   # re-analyse files collected before
"""
import argparse, datetime as dt, hashlib, html, json, os, re, subprocess, sys

SENSITIVE = {
    "CAMERA": ("camera", "الكاميرا"), "RECORD_AUDIO": ("microphone", "الميكروفون"), "PHONE_CALL_MICROPHONE": ("microphone in calls", "الميكروفون في المكالمات"),
    "FINE_LOCATION": ("precise location", "الموقع الدقيق"), "COARSE_LOCATION": ("location", "الموقع"),
    "READ_SMS": ("SMS", "الرسائل"), "RECEIVE_SMS": ("incoming SMS", "الرسائل الواردة"), "READ_CONTACTS": ("contacts", "جهات الاتصال"),
    "READ_CALL_LOG": ("call log", "سجل المكالمات"), "READ_CLIPBOARD": ("clipboard", "الحافظة"),
}
STORES = ("com.android.vending", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.market", "com.heytap.market", "com.oppo.market", "com.vivo.appstore", "com.amazon.venezia")
# Android's process states in appops: on screen, or a foreground service, or in the background
BACKGROUND = ("bg", "cch", "fgsvc")
SYSTEM_PREFIXES = ("android", "com.android.", "com.google.android.", "com.samsung.", "com.sec.", "com.qualcomm.", "com.qti.", "com.mediatek.",
                   "com.miui.", "com.xiaomi.", "com.huawei.", "com.oppo.", "com.coloros.", "com.oneplus.", "com.vivo.", "com.transsion.", "com.motorola.", "com.sonymobile.")

PKG = re.compile(r"^\s{4}Package (\S+?):\s*$")
UID = re.compile(r"^\s{2}Uid (\S+?):\s*$")
OP = re.compile(r"^\s{6}([A-Z_]+) \(([a-z_]+)(?: / [a-z_]+)?\):\s*$")
ENTRY = re.compile(r"^\s+(Access|Reject): \[([a-z-]+)\]\s*(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})(?:\s*\(([^)]*)\))?(?:\s*duration=(\S+))?")
RUNNING = re.compile(r"^\s+Running start at: (\S+)")


def parse_appops(text):
    """-> [{"package", "uid", "permissions": [{"name", "mode", "entries": [{"event", "state", "time", "duration"}]}]}]"""
    out, uid, cur, op = [], None, None, None
    for line in text.splitlines():
        m = UID.match(line)
        if m:
            uid, cur, op = m.group(1), None, None
            continue
        m = PKG.match(line)
        if m:
            cur = {"package": m.group(1), "uid": uid, "permissions": []}
            out.append(cur); op = None
            continue
        if cur is None:
            continue
        m = OP.match(line)
        if m:
            op = {"name": m.group(1), "mode": m.group(2), "entries": []}
            cur["permissions"].append(op)
            continue
        if op is None:
            continue
        m = ENTRY.match(line)
        if m:
            op["entries"].append({"event": m.group(1).lower(), "state": m.group(2), "time": m.group(3), "duration": m.group(5)})
            continue
        m = RUNNING.match(line)
        if m:
            op["entries"].append({"event": "running", "state": "", "time": None, "duration": None, "relative_time": m.group(1)})
    return out


def parse_accessibility(text):
    """Enabled Accessibility services as [(package, service)], from 'Enabled services:{{pkg/svc}, ...}' (Android 14+) or older dumps."""
    out = []
    for m in re.finditer(r"Enabled services:\{(.*?)\}\s*$", text, re.M):
        for comp in re.findall(r"\{?([\w.]+)/([\w.$]+)\}?", m.group(1)):
            out.append((comp[0], comp[0] + comp[1] if comp[1].startswith(".") else comp[1]))
    return sorted(set(out))


def parse_packages(text):
    """'pm list packages -f -i -U' lines -> {package: {"installer", "uid", "path"}}"""
    out = {}
    for line in text.splitlines():
        m = re.match(r"^package:(?:(\S+)=)?([\w.]+)(.*)$", line.strip())
        if not m:
            continue
        rest = m.group(3)
        inst = re.search(r"installer=(\S+)", rest)
        uid = re.search(r"uid:(\d+)", rest)
        out[m.group(2)] = {"path": m.group(1) or "", "installer": None if not inst or inst.group(1) == "null" else inst.group(1), "uid": uid.group(1) if uid else None}
    return out


def is_system(pkg, packages):
    p = packages.get(pkg)
    if p and p["path"]:
        return p["path"].startswith(("/system/", "/product/", "/vendor/", "/system_ext/", "/apex/"))
    return pkg.startswith(SYSTEM_PREFIXES)


def load_indicators(path):
    """Stalkerware and mercenary spyware packages from the Horus threat pack (full or phone pack JSON)."""
    if not path:
        return {}
    try:
        p = json.load(open(path, encoding="utf-8"))
    except Exception as e:
        print(f"threat pack not read: {e}", file=sys.stderr); return {}
    out = {}
    for s in p.get("stalkerware", []):
        for pk in s.get("packages", []):
            out[pk] = {"name": s.get("name", ""), "type": s.get("type", "stalkerware")}
    return out


def analyze(appops, accessibility, packages, indicators):
    findings, uses = [], []
    for a in appops:
        pkg = a["package"]
        sys_app = is_system(pkg, packages)
        if pkg in indicators:
            i = indicators[pkg]
            findings.append({"level": "compromised", "package": pkg, "what": f"Known {i['type']} app: {i['name']}",
                             "ar": f"تطبيق {('تجسس حكومي' if i['type'] == 'mercenary' else 'تجسس')} معروف: {i['name']}"})
        for op in a["permissions"]:
            if op["name"] not in SENSITIVE:
                continue
            for e in op["entries"]:
                if e["event"] != "access" or not e["time"]:
                    continue
                bg = e["state"].startswith(BACKGROUND)
                uses.append({"package": pkg, "system": sys_app, "op": op["name"], "state": e["state"], "background": bg, "time": e["time"], "duration": e["duration"]})
    # a non-system app using the camera or microphone while not on screen is the pattern spyware leaves
    for u in uses:
        if u["system"] or not u["background"] or u["op"] not in ("CAMERA", "RECORD_AUDIO", "PHONE_CALL_MICROPHONE"):
            continue
        en, ar = SENSITIVE[u["op"]]
        findings.append({"level": "suspicious", "package": u["package"], "what": f"Used the {en} while not on screen ({u['state']}) at {u['time']}",
                         "ar": f"استخدم {ar} وهو ليس على الشاشة ({u['state']}) في {u['time']}"})
    for pkg, svc in accessibility:
        if not is_system(pkg, packages):
            p = packages.get(pkg)
            outside = p is not None and p["installer"] not in STORES
            findings.append({"level": "suspicious" if outside else "review", "package": pkg, "what": f"Accessibility service enabled: {svc}" + (" (installed from outside a store)" if outside else ""),
                             "ar": "خدمة Accessibility مفعّلة" + (" (مثبّت من خارج المتجر)" if outside else "")})
    order = {"compromised": 0, "suspicious": 1, "review": 2}
    findings.sort(key=lambda f: (order[f["level"]], f["package"]))
    verdict = findings[0]["level"] if findings else "clean"
    uses.sort(key=lambda u: u["time"], reverse=True)
    return {"verdict": verdict, "findings": findings, "uses": uses}


def adb(serial, *args):
    cmd = ["adb"] + (["-s", serial] if serial else []) + list(args)
    return subprocess.run(cmd, capture_output=True, text=True, timeout=300, encoding="utf-8", errors="replace").stdout


COMMANDS = {
    "dumpsys_appops.txt": ["shell", "dumpsys", "appops"],
    "dumpsys_accessibility.txt": ["shell", "dumpsys", "accessibility"],
    "packages.txt": ["shell", "pm", "list", "packages", "-f", "-i", "-U"],
    "getprop.txt": ["shell", "getprop"],
}


def collect(out, serial):
    os.makedirs(out, exist_ok=True)
    manifest = {}
    for name, args in COMMANDS.items():
        data = adb(serial, *args)
        open(os.path.join(out, name), "w", encoding="utf-8").write(data)
        manifest[name] = hashlib.sha256(data.encode("utf-8")).hexdigest()
    manifest["collectedAt"] = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    json.dump(manifest, open(os.path.join(out, "sha256.json"), "w"), indent=1)


def report_html(r, device):
    words = {"compromised": ("Signs of compromise", "توجد علامات اختراق", "#d64545"), "suspicious": ("Needs a review", "يحتاج إلى مراجعة", "#d99a2b"),
             "review": ("Things to check", "أمور للتحقق", "#d99a2b"), "clean": ("No signs of compromise found", "لم نجد علامات اختراق", "#2e9e6a")}
    en, ar, col = words[r["verdict"]]
    rows = "".join(f"<tr><td>{html.escape(f['level'])}</td><td dir=ltr>{html.escape(f['package'])}</td><td>{html.escape(f['what'])}<br><span dir=rtl>{html.escape(f['ar'])}</span></td></tr>" for f in r["findings"])
    uses = "".join(f"<tr><td dir=ltr>{html.escape(u['time'])}</td><td dir=ltr>{html.escape(u['package'])}</td><td>{html.escape(SENSITIVE[u['op']][0])}</td><td>{html.escape(u['state'])}{' (background)' if u['background'] else ''}</td></tr>"
                   for u in r["uses"] if not u["system"])[:200000]
    return f"""<!doctype html><meta charset=utf-8><title>Horus forensic report</title>
<style>body{{font:15px/1.5 system-ui,Segoe UI,Tahoma,sans-serif;margin:24px;max-width:1000px}}h1{{color:{col}}}table{{border-collapse:collapse;width:100%}}td,th{{border-bottom:1px solid #ddd;padding:6px;text-align:start;vertical-align:top}}</style>
<h1>{html.escape(en)} · <span dir=rtl>{html.escape(ar)}</span></h1>
<p>{html.escape(device)} · Horus forensic check · nothing was changed on the phone</p>
<h2>Findings</h2><table><tr><th>Level</th><th>App</th><th>What</th></tr>{rows or '<tr><td colspan=3>None</td></tr>'}</table>
<h2>Camera, microphone, location and messages: last uses by installed apps</h2>
<table><tr><th>Time (phone clock)</th><th>App</th><th>What</th><th>State</th></tr>{uses or '<tr><td colspan=4>None recorded</td></tr>'}</table>"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--serial")
    ap.add_argument("--intel", help="Horus threat pack JSON (horus-intel.json from the horus-intel release)")
    ap.add_argument("--from-dir", help="analyse files collected earlier instead of a connected phone")
    a = ap.parse_args()
    src = a.from_dir or a.out
    if not a.from_dir:
        collect(a.out, a.serial)
    read = lambda n: open(os.path.join(src, n), encoding="utf-8", errors="replace").read() if os.path.exists(os.path.join(src, n)) else ""
    props = dict(re.findall(r"^\[([^\]]+)\]: \[([^\]]*)\]", read("getprop.txt"), re.M))
    g = lambda *keys: next((props[k] for k in keys if props.get(k)), None)
    rel, patch = g("ro.build.version.release"), g("ro.build.version.security_patch")
    device = " ".join(x for x in [g("ro.product.manufacturer", "ro.product.vendor.manufacturer"), g("ro.product.model", "ro.product.vendor.model"),
                                  rel and "Android " + rel, patch and "patch " + patch] if x) or "Android phone"
    r = analyze(parse_appops(read("dumpsys_appops.txt")), parse_accessibility(read("dumpsys_accessibility.txt")), parse_packages(read("packages.txt")), load_indicators(a.intel))
    r["device"] = device
    os.makedirs(a.out, exist_ok=True)
    json.dump(r, open(os.path.join(a.out, "report.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    open(os.path.join(a.out, "report.html"), "w", encoding="utf-8").write(report_html(r, device))
    print(f"{r['verdict']}: {len(r['findings'])} findings, {sum(1 for u in r['uses'] if not u['system'])} sensitive uses by installed apps -> {a.out}/report.html")


if __name__ == "__main__":
    main()
