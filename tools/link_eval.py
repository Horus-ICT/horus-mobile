#!/usr/bin/env python3
"""
Link-check benchmark for Horus Shield.

The labels come from outside Horus, so the app never grades its own work:
  phish_new    OpenPhish community feed: phishing links reported in the last hours
  phish_known  Phishing.Database ACTIVE links (the same family of data the app ships)
  benign_top   Tranco ranks 1-1,000 (should be "trusted")
  benign_tail  Tranco ranks 300,001-1,000,000: real, less known sites (should not be flagged)
  benign_eg    .eg sites in the Tranco list

  build   python3 tools/link_eval.py build  OUT_DIR   -> OUT_DIR/eval-in.tsv
  report  python3 tools/link_eval.py report OUT_DIR   -> OUT_DIR/eval-report.{json,md}
"""
import csv, datetime as dt, io, json, os, random, sys, urllib.request, zipfile
from collections import Counter, defaultdict

UA = {"User-Agent": "HorusShield-eval/1.0 (+https://horusict.com)"}
SIZES = {"phish_new": 400, "phish_known": 200, "benign_top": 150, "benign_tail": 400, "benign_eg": 150}
ONLINE = {"phish_new": 100, "benign_tail": 100, "benign_eg": 50}   # also checked online: redirects, age, page text
CAUGHT = {"danger", "suspicious"}


def get(url, timeout=120):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout) as r:
        return r.read()


def source_age(path):
    """When Phishing.Database last changed the list the app is built from (an outside check on our own data)."""
    tok = os.environ.get("GITHUB_TOKEN", "")
    req = urllib.request.Request(f"https://api.github.com/repos/Phishing-Database/Phishing.Database/commits?path={path}&per_page=1",
                                 headers={**UA, **({"Authorization": f"Bearer {tok}"} if tok else {})})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.load(r)[0]["commit"]["committer"]["date"]
    except Exception as e:
        return f"unknown ({e.__class__.__name__})"


def build(out):
    os.makedirs(out, exist_ok=True)
    rnd = random.Random(dt.date.today().isoformat())
    groups, meta = {}, {"date": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"), "sources": {}}

    def lines(b):
        return [x.strip() for x in b.decode("utf-8", "replace").splitlines() if x.strip() and not x.startswith("#")]

    try:
        op = [u for u in lines(get("https://openphish.com/feed.txt")) if u.startswith("http")]
        groups["phish_new"] = rnd.sample(op, min(SIZES["phish_new"], len(op)))
        meta["sources"]["openphish"] = len(op)
    except Exception as e:
        meta["sources"]["openphish"] = f"failed: {e}"
    try:
        # ACTIVE-NOW is published empty at times; ACTIVE is the list the app's phishing filter is built from
        pd = [u for u in lines(get("https://raw.githubusercontent.com/Phishing-Database/Phishing.Database/master/phishing-links-ACTIVE.txt", timeout=300)) if u.startswith("http")]
        groups["phish_known"] = rnd.sample(pd, min(SIZES["phish_known"], len(pd)))
        meta["sources"]["phishing_database"] = len(pd)
    except Exception as e:
        meta["sources"]["phishing_database"] = f"failed: {e}"
    meta["sources"]["phishing_database_list_updated"] = source_age("phishing-domains-ACTIVE.txt")

    z = zipfile.ZipFile(io.BytesIO(get("https://tranco-list.eu/top-1m.csv.zip", timeout=300)))
    rank = [(int(r[0]), r[1].strip().lower()) for r in csv.reader(io.TextIOWrapper(z.open(z.namelist()[0]), "utf-8")) if len(r) >= 2]
    meta["sources"]["tranco"] = len(rank)
    top = [d for n, d in rank if n <= 1000]
    tail = [d for n, d in rank if 300_000 < n]
    eg = [d for n, d in rank if d.endswith(".eg")]
    groups["benign_top"] = ["https://" + d + "/" for d in rnd.sample(top, min(SIZES["benign_top"], len(top)))]
    groups["benign_tail"] = ["https://" + d + "/" for d in rnd.sample(tail, min(SIZES["benign_tail"], len(tail)))]
    groups["benign_eg"] = ["https://" + d + "/" for d in rnd.sample(eg, min(SIZES["benign_eg"], len(eg)))]

    rows = []
    for g, urls in groups.items():
        label = "phish" if g.startswith("phish") else "benign"
        for i, u in enumerate(urls):
            u = u.replace("\t", "").replace("\n", "")[:2048]
            rows.append((f"{g}-{i}-off", label, g, "0", u))
            if i < ONLINE.get(g, 0):
                rows.append((f"{g}-{i}-on", label, g, "1", u))
    with open(os.path.join(out, "eval-in.tsv"), "w", encoding="utf-8") as f:
        for r in rows:
            f.write("\t".join(r) + "\n")
    meta["rows"] = len(rows)
    meta["groups"] = {g: len(v) for g, v in groups.items()}
    json.dump(meta, open(os.path.join(out, "eval-meta.json"), "w"), indent=1)
    print(json.dumps(meta, indent=1))


def pct(a, b):
    return round(100.0 * a / b, 1) if b else None


def report(out):
    meta = json.load(open(os.path.join(out, "eval-meta.json")))
    inp = {r[0]: r for r in (l.rstrip("\n").split("\t") for l in open(os.path.join(out, "eval-in.tsv"), encoding="utf-8")) if len(r) >= 5}
    res = {}
    for l in open(os.path.join(out, "eval-out.tsv"), encoding="utf-8"):
        r = l.rstrip("\n").split("\t")
        if len(r) >= 12:
            res[r[0]] = dict(verdict=r[1] or "badurl", reach=r[2], domain=r[3], inlist=r[4] == "1", bad=int(r[5]), warn=int(r[6]),
                             note=int(r[7]), page=r[8] == "1", age=r[9], ms=int(r[10] or 0), top=r[11])

    table = defaultdict(Counter)
    for rid, (_, label, g, online, url) in inp.items():
        x = res.get(rid)
        mode = "online" if online == "1" else "offline"
        table[(g, mode)]["n"] += 1
        table[(g, mode)][x["verdict"] if x else "missing"] += 1
        if g == "phish_new" and x:
            table[(g + (" (in Horus lists)" if x["inlist"] else " (not in Horus lists)"), mode)]["n"] += 1
            table[(g + (" (in Horus lists)" if x["inlist"] else " (not in Horus lists)"), mode)][x["verdict"]] += 1

    def row(key):
        c = table.get(key, Counter())
        n = c["n"]
        return {"n": n, "danger": pct(c["danger"], n), "suspicious": pct(c["suspicious"], n), "unknown": pct(c["unknown"], n),
                "trusted": pct(c["trusted"], n), "error": pct(c["error"] + c["badurl"] + c["missing"], n),
                "flagged": pct(c["danger"] + c["suspicious"], n)}

    rows = {f"{g} / {m}": row((g, m)) for (g, m) in sorted(table)}
    head = {
        "new phishing caught, offline": row(("phish_new", "offline"))["flagged"],
        "new phishing caught, online": row(("phish_new", "online"))["flagged"],
        "new phishing shown as trusted (online)": row(("phish_new", "online"))["trusted"],
        "known phishing caught, offline": row(("phish_known", "offline"))["flagged"],
        "real sites flagged (tail, online)": row(("benign_tail", "online"))["flagged"],
        "real .eg sites flagged (online)": row(("benign_eg", "online"))["flagged"],
        "top sites shown as trusted": row(("benign_top", "offline"))["trusted"],
    }

    def sample(pred, k=20):
        out_ = []
        for rid, (_, label, g, online, url) in inp.items():
            x = res.get(rid)
            if x and pred(label, g, online, x):
                out_.append({"group": g, "mode": "online" if online == "1" else "offline", "url": url[:140], "verdict": x["verdict"], "reason": x["top"]})
        return out_[:k]

    misses = {
        "phishing shown as trusted": sample(lambda l, g, o, x: l == "phish" and x["verdict"] == "trusted"),
        "phishing not flagged (online)": sample(lambda l, g, o, x: l == "phish" and o == "1" and x["verdict"] not in CAUGHT),
        "real sites flagged as danger": sample(lambda l, g, o, x: l == "benign" and x["verdict"] == "danger"),
        "real sites flagged as suspicious": sample(lambda l, g, o, x: l == "benign" and x["verdict"] == "suspicious"),
    }
    rep = {"meta": meta, "headline": head, "groups": rows, "misses": misses,
           "median_ms_online": sorted([x["ms"] for k, x in res.items() if k.endswith("-on")] or [0])[len([1 for k in res if k.endswith("-on")]) // 2]}
    json.dump(rep, open(os.path.join(out, "eval-report.json"), "w"), indent=1, ensure_ascii=False)

    md = [f"# Horus Shield link-check benchmark", "", f"Run {meta['date']}. Labels from OpenPhish, Phishing.Database and Tranco, not from Horus.",
          f"Phishing.Database list last updated: {meta['sources'].get('phishing_database_list_updated')}", "",
          "| Measure | % |", "| --- | --- |"]
    md += [f"| {k} | {v if v is not None else 'n/a'} |" for k, v in head.items()]
    md += ["", "| Group / mode | n | danger | suspicious | unknown | trusted | error |", "| --- | --- | --- | --- | --- | --- | --- |"]
    md += [f"| {k} | {v['n']} | {v['danger']} | {v['suspicious']} | {v['unknown']} | {v['trusted']} | {v['error']} |" for k, v in rows.items()]
    for k, v in misses.items():
        md += ["", f"## {k} ({len(v)} shown)", ""] + [f"- `{m['url']}` ({m['group']}, {m['mode']}): {m['verdict']}. {m['reason']}" for m in v]
    open(os.path.join(out, "eval-report.md"), "w", encoding="utf-8").write("\n".join(md) + "\n")
    print("\n".join(md))


if __name__ == "__main__":
    {"build": build, "report": report}[sys.argv[1]](sys.argv[2])
