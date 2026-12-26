"""get.py clean|malware DIR N. Malware stays in the zip MalwareBazaar sends (AES, password "infected"); it is never written unzipped here."""
import datetime as dt, getpass, hashlib, json, os, random, sys, time, urllib.parse, urllib.request
kind, W, N = sys.argv[1], sys.argv[2], int(sys.argv[3])
MB = os.environ.get("LAB_MB", "https://mb-api.abuse.ch/api/v1/"); FD = os.environ.get("LAB_FD", "https://f-droid.org/repo")
FAMILIES = ["Hydra", "SpyNote", "Cerberus", "Anatsa", "TeaBot", "Ermac", "Hook", "Octo", "Coper", "GodFather", "Alien", "IRATA", "SpyMax", "Copybara", "BTMOB", "ToxicPanda", "Joker", "FluBot", "SharkBot", "Medusa"]


def get(url, data=None, head=None, tries=3):
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, data=data, headers={"User-Agent": "horus-lab", **(head or {})}), timeout=180) as r: return r.read()
        except Exception as e:
            if i == tries - 1: raise
            time.sleep(4 * (i + 1))


def clean():
    idx = json.loads(get(FD + "/index-v2.json")); out = []
    since = (time.time() - 2 * 365 * 86400) * 1000
    for pkg, p in idx["packages"].items():
        vs = sorted(p["versions"].values(), key=lambda v: v.get("added", 0)); f = vs[-1]["file"]
        if vs[-1].get("added", 0) > since and f.get("size", 0) < 60_000_000: out.append((pkg, f["name"], f["sha256"]))
    random.Random(26).shuffle(out); have = 0
    for pkg, name, sha in sorted(out[:N]):
        path = f"{W}/clean/{sha}.apk"
        if not os.path.exists(path):
            try: b = get(FD + name)
            except Exception as e: print("  skipped", pkg, type(e).__name__); continue
            if hashlib.sha256(b).hexdigest() != sha: print("  wrong fingerprint", pkg); continue
            open(path, "wb").write(b)
        have += 1; print(f"\r  {have} clean apps", end="", flush=True)
    print()


def malware():
    done = json.load(open(f"{W}/malware/list.json")) if os.path.exists(f"{W}/malware/list.json") else None
    if done and all(os.path.exists(f"{W}/malware/{x['sha']}.zip") for x in done): print("  already here:", len(done)); return
    key = os.environ.get("LAB_KEY") or getpass.getpass("  abuse.ch Auth-Key (typed here only, not shown, not saved): ").strip()
    def ask(**q):
        r = json.loads(get(MB, urllib.parse.urlencode(q).encode(), {"Auth-Key": key}))
        if r.get("query_status") in ("unknown_auth_key", "no_api_key"): sys.exit("  The key was refused. Run again and type it carefully.")
        return [x for x in r.get("data") or [] if str(x.get("file_type")).lower() == "apk" and int(x.get("file_size") or 0) < 100_000_000]
    row = lambda x, g: {"sha": x["sha256_hash"].lower(), "group": g, "family": x.get("signature") or "", "seen": x.get("first_seen") or ""}
    if not done:
        # "by file type" answers with about a day's files, so tags fill the group of the newest
        seen = {}
        for q in ({"query": "get_file_type", "file_type": "apk"}, {"query": "get_taginfo", "tag": "apk"}, {"query": "get_taginfo", "tag": "android"}):
            try: seen.update({x["sha256_hash"]: x for x in ask(**q, limit=1000)})
            except Exception as e: print("  skipped", q, type(e).__name__)
        recent = sorted(seen.values(), key=lambda x: x.get("first_seen") or "", reverse=True)
        pick = {}
        for x in recent[:N]: pick[x["sha256_hash"]] = row(x, "new")
        since = (dt.datetime.now(dt.timezone.utc) - dt.timedelta(days=183)).strftime("%Y-%m-%d"); pool = list(recent[N:])
        for f in FAMILIES:
            try: pool += ask(query="get_siginfo", signature=f, limit=200)
            except Exception as e: print("  family skipped", f, type(e).__name__)
        random.Random(26).shuffle(pool); per, old = {}, 0
        for x in pool:
            f = x.get("signature") or "?"
            if old >= N or x["sha256_hash"] in pick or (x.get("first_seen") or "") < since or per.get(f, 0) >= 40: continue
            pick[x["sha256_hash"]] = row(x, "families"); per[f] = per.get(f, 0) + 1; old += 1
        done = list(pick.values()); json.dump(done, open(f"{W}/malware/list.json", "w"))
        print(f"  chosen: {len(done)} ({old} by family)")
    for i, x in enumerate(done, 1):
        p = f"{W}/malware/{x['sha']}.zip"
        if not os.path.exists(p):
            b = get(MB, urllib.parse.urlencode({"query": "get_file", "sha256_hash": x["sha"]}).encode(), {"Auth-Key": key})
            if b[:2] != b"PK": print("\n  stopped by the source:", b[:80]); break
            open(p + ".part", "wb").write(b); os.rename(p + ".part", p); os.chmod(p, 0o400)
        print(f"\r  {i}/{len(done)} samples", end="", flush=True)
    print()


clean() if kind == "clean" else malware()
