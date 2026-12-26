"""Opens a few files at a time in a private folder, asks the app's rules, deletes them. Writes results.csv and a summary."""
import collections, csv, glob, json, math, os, shutil, socket, subprocess, sys, tempfile
import facts
W = sys.argv[1]; HERE = os.path.dirname(os.path.abspath(__file__))
try:
    socket.create_connection(("1.1.1.1", 443), 3); sys.exit("The network is still on. Nothing was opened.")
except OSError: pass
pack = json.load(open(f"{W}/pack/pack.json")); lists = tempfile.mkdtemp()
open(lists + "/hashes.txt", "w").write("\n".join(x.lower() for x in pack["malware_sha256"]))
open(lists + "/stalker.txt", "w").write("\n".join("\t".join([s["name"], s.get("type", ""), ",".join(s.get("packages") or []), ",".join(s.get("certificates") or [])]) for s in pack["stalkerware"]))
jobs = [(p, {"sha": os.path.basename(p)[:-4], "group": "clean", "family": "", "seen": ""}) for p in sorted(glob.glob(f"{W}/clean/*.apk"))]
if os.path.exists(f"{W}/malware/list.json"): jobs += [(f"{W}/malware/{x['sha']}.zip", x) for x in json.load(open(f"{W}/malware/list.json")) if os.path.exists(f"{W}/malware/{x['sha']}.zip")]
rows = []
for i in range(0, len(jobs), 20):
    t = tempfile.mkdtemp(); os.chmod(t, 0o700); info = {}
    try:
        for p, x in jobs[i:i + 20]:
            f = f"{t}/{x['sha']}.apk"; info[x["sha"]] = x
            try:
                if p.endswith(".zip"):
                    import pyzipper
                    with pyzipper.AESZipFile(p) as z, open(f, "wb") as o: shutil.copyfileobj(z.open(z.namelist()[0], pwd=b"infected"), o)
                else: os.symlink(p, f)
                x["facts"] = facts.write(f, f"{t}/{x['sha']}.facts")
            except Exception as e: x["facts"] = {"error": type(e).__name__}
        out = subprocess.run([os.environ["JAVA"], "-cp", os.environ["CP"], "com.horusict.shield.LabKt", t, lists], capture_output=True, text=True)
        got = {l.split("\t")[0]: l.split("\t")[1:] for l in out.stdout.splitlines() if "\t" in l}
        if len(got) < 2 and any("error" not in x["facts"] for x in info.values()): sys.exit("The rules did not run:\n" + out.stderr[-800:])
        for s, x in info.items():
            a, b, why = (got.get(s) or ["unreadable", "unreadable", ""])[:3]; fx = x["facts"]
            rows.append({"sha256": s, "group": x["group"], "family": x["family"], "first_seen": x["seen"], "with_list": a, "rules_only": b, "why": why, "pkg": fx.get("pkg", ""), "label": fx.get("label", ""),
                         "flags": fx.get("flags", ""), "perms": " ".join(p.replace("android.permission.", "") for p in fx.get("perms", [])), "error": fx.get("error", "")})
    finally: shutil.rmtree(t)
    print(f"\r  {len(rows)}/{len(jobs)}", end="", flush=True)
shutil.rmtree(lists); os.makedirs(f"{W}/results", exist_ok=True)
with open(f"{W}/results/results.csv", "w", newline="", encoding="utf-8") as f:
    w = csv.DictWriter(f, list(rows[0])); w.writeheader(); w.writerows(rows)


def ci(k, n):   # Wilson, 95%
    if not n: return "-"
    p, z = k / n, 1.96; c = (p + z * z / 2 / n) / (1 + z * z / n); h = z * math.sqrt(p * (1 - p) / n + z * z / 4 / n / n) / (1 + z * z / n)
    return f"{100 * p:5.1f}%  ({100 * max(0, c - h):.0f}-{100 * min(1, c + h):.0f})"


txt = ["", f"HORUS LAB   threat pack {pack['generatedAt']}", f"{'group':10}{'files':>6}  {'judged by':11}{'danger':>20}{'suspicious':>20}{'unread':>8}"]
for g in ("new", "families", "clean"):
    r = [x for x in rows if x["group"] == g]
    for col in ("rules_only", "with_list"):
        c = collections.Counter(x[col] for x in r)
        if r: txt.append(f"{g:10}{len(r):6}  {col:11}{ci(c['danger'], len(r)):>20}{ci(c['suspicious'], len(r)):>20}{c['unreadable'] + c['error']:8}")
txt.append("results.csv holds fingerprints and verdicts only.")
open(f"{W}/results/summary.txt", "w").write("\n".join(txt)); print("\n".join(txt))
