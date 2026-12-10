#!/usr/bin/env python3
"""
Link-check benchmark for Horus Shield.

The labels come from outside Horus, so the app never grades its own work:
  phish_new    OpenPhish community feed: phishing links reported in the last hours
  phish_known  domains in the signed pack's phishing list today (phishunt.io, CC0, kept 30 days;
               horus-intel phish-state.json): checks the in-app lookup itself
  benign_top   Tranco ranks 1-1,000 that open a web page (should be "trusted"). Tranco ranks by
               DNS and traffic data, so its top also holds CDN, DNS, telemetry and ad-SDK names that
               nobody opens in a browser (msedge.net, dnsowl.com, rlcdn.com); a link check only meets
               sites people visit, so a name whose https:// address does not answer with an HTML page
               is left out. So are link shorteners and open publishing platforms (OPEN_PLATFORMS):
               anyone can put a page there, so the app deliberately never calls them "trusted".
               The counts left out are in eval-meta.json.
  benign_tail  Tranco ranks 300,001-1,000,000: real, less known sites (should not be flagged)
  benign_eg    .eg sites in the Tranco list

  build   python3 tools/link_eval.py build  OUT_DIR   -> OUT_DIR/eval-in.tsv
  report  python3 tools/link_eval.py report OUT_DIR   -> OUT_DIR/eval-report.{json,md}
  gate    python3 tools/link_eval.py gate   OUT_DIR   -> exit 1 if a red line is crossed (pull requests)

Each missed phishing link gets a cause ("why missed"); the report ranks the causes (Pareto) so work
goes to the few causes behind most misses.
"""
import csv, datetime as dt, io, json, os, random, sys, urllib.request, zipfile
from concurrent.futures import ThreadPoolExecutor
from collections import Counter, defaultdict

UA = {"User-Agent": "HorusShield-eval/1.0 (+https://horusict.com)"}
SIZES = {"phish_new": 400, "phish_known": 200, "benign_top": 150, "benign_tail": 400, "benign_eg": 150}
ONLINE = {"phish_new": 100, "benign_tail": 100, "benign_eg": 50}   # also checked online: redirects, age, page text
CAUGHT = {"danger", "suspicious"}
INTEL_STATE = "https://github.com/Horus-ICT/horus-intel/releases/download/intel/phish-state.json"
# Link shorteners and platforms where anyone can publish. The app never vouches for a page on them (a note says why),
# so they are not "top sites that should show as trusted". Public, well-known names only; kept here, not taken from the
# app, so the benchmark does not borrow the app's own lists.
OPEN_PLATFORMS = {
    "bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly", "cutt.ly", "rebrand.ly", "shorturl.at", "t.ly",
    "dropbox.com", "netlify.app", "duckdns.org", "github.io", "pages.dev", "workers.dev", "vercel.app", "herokuapp.com",
    "blogspot.com", "wixsite.com", "weebly.com", "firebaseapp.com", "web.app", "glitch.me", "000webhostapp.com",
}
MIN_N = 40   # a gate is only judged on at least this many links (a source may be down)

# Red lines (gate) stop a pull request that makes things worse than the 2026-12-02 baseline, with
# room for day-to-day noise. Targets are where we are heading; the report shows the gap.
#  (name, how it is measured, direction, gate, target)
GATES = [
    ("Phishing shown as trusted", "phish_new, offline + online: % trusted", "max", 6.0, 0.0),
    # a list hit on a platform's own address (railway.app, hashnode.dev) is only a note, by design: not 100%.
    # First real run (2026-12-02): 98.5% (the 1.5% were such platform addresses).
    ("Known phishing caught", "phish_known (in today's pack), offline: % flagged", "min", 95.0, 99.0),
    ("Real .eg sites flagged", "benign_eg, offline + online: % flagged", "max", 2.0, 1.0),
    ("Real less-known sites flagged", "benign_tail, offline + online: % flagged", "max", 2.0, 1.0),
    ("Top sites shown as trusted", "benign_top, offline: % trusted", "min", 92.0, 97.0),
    ("New phishing caught, online", "phish_new, online: % flagged", None, None, 60.0),
]


def why_missed(online, x):
    """The main reason a phishing link was not flagged. Ordered: the first that fits wins."""
    if x["verdict"] == "trusted":
        return "Shown as trusted (on a popular or shared host)"
    if x["verdict"] in ("error", "badurl", "missing"):
        return "Check failed or bad link"
    if online == "1" and x["reach"] == "unreachable":
        return "Site already down when checked"
    if online == "1" and x["reach"] == "local":
        return "Points to a local address (not visited, by design)"
    if x["warn"] == 0 and x["bad"] == 0 and x["note"] > 0 and ("free hosting" in x["top"] or "استضافة" in x["top"]):
        return "Only a free-hosting note"
    if online == "1" and x["reach"] == "ok" and not x["page"]:
        return "Page not read"
    if online == "1" and x["page"]:
        return "Page read, nothing suspicious found"
    if online == "0":
        return "Offline: not in Horus lists, nothing in the link itself"
    return "Other"


def get(url, timeout=120):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout) as r:
        return r.read()


def is_web_page(domain, timeout=8):
    """True if https://domain/ answers (after redirects) with an HTML page: the name is a website people
    can open, not an infrastructure host. Any error means no."""
    try:
        req = urllib.request.Request("https://" + domain + "/", headers={**UA, "Accept": "text/html"})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status == 200 and "html" in (r.headers.get("content-type") or "").lower()
    except Exception:
        return False


def web_sites(cands, want, workers=24):
    """The first `want` of `cands` (kept in order) that open a web page, and how many were looked at."""
    keep, looked = [], 0
    with ThreadPoolExecutor(workers) as ex:
        for i in range(0, len(cands), workers * 2):
            chunk = cands[i:i + workers * 2]
            looked += len(chunk)
            keep += [d for d, ok in zip(chunk, ex.map(is_web_page, chunk)) if ok]
            if len(keep) >= want:
                return keep[:want], looked
    return keep, looked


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
        # Phishing.Database stopped updating on 2026-10-02; the pack now takes phishunt.io and keeps
        # what it saw for 30 days in phish-state.json, published next to the pack
        st = json.loads(get(INTEL_STATE))["domains"]
        known = sorted(st)
        groups["phish_known"] = ["https://" + d + "/" for d in rnd.sample(known, min(SIZES["phish_known"], len(known)))]
        meta["sources"]["phish_state"] = len(known)
        meta["sources"]["phish_state_newest"] = max(st.values()) if st else None
    except Exception as e:
        meta["sources"]["phish_state"] = f"failed: {e}"

    z = zipfile.ZipFile(io.BytesIO(get("https://tranco-list.eu/top-1m.csv.zip", timeout=300)))
    rank = [(int(r[0]), r[1].strip().lower()) for r in csv.reader(io.TextIOWrapper(z.open(z.namelist()[0]), "utf-8")) if len(r) >= 2]
    meta["sources"]["tranco"] = len(rank)
    top = [d for n, d in rank if n <= 1000]
    tail = [d for n, d in rank if 300_000 < n]
    eg = [d for n, d in rank if d.endswith(".eg")]
    platforms = [d for d in top if d in OPEN_PLATFORMS]
    meta["sources"]["tranco_top_open_platforms"] = len(platforms)
    sites, looked = web_sites([d for d in rnd.sample(top, len(top)) if d not in OPEN_PLATFORMS], SIZES["benign_top"])
    meta["sources"]["tranco_top_not_web"] = looked - len(sites) if len(sites) >= SIZES["benign_top"] else f"{looked - len(sites)} of {looked}"
    groups["benign_top"] = ["https://" + d + "/" for d in sites]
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
    causes = {"offline": Counter(), "online": Counter()}
    for rid, (_, label, g, online, url) in inp.items():
        x = res.get(rid)
        mode = "online" if online == "1" else "offline"
        table[(g, mode)]["n"] += 1
        table[(g, mode)][x["verdict"] if x else "missing"] += 1
        if label == "phish" and x and x["verdict"] not in CAUGHT:
            causes[mode][why_missed(online, x)] += 1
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

    def both(g):
        c = table.get((g, "offline"), Counter()) + table.get((g, "online"), Counter())
        return c

    def share(c, keys):
        return pct(sum(c[k] for k in keys), c["n"]) if c["n"] else None

    measured = {
        "Phishing shown as trusted": (share(both("phish_new"), ["trusted"]), both("phish_new")["n"]),
        "Known phishing caught": (row(("phish_known", "offline"))["flagged"], row(("phish_known", "offline"))["n"]),
        "Real .eg sites flagged": (share(both("benign_eg"), CAUGHT), both("benign_eg")["n"]),
        "Real less-known sites flagged": (share(both("benign_tail"), CAUGHT), both("benign_tail")["n"]),
        "Top sites shown as trusted": (row(("benign_top", "offline"))["trusted"], row(("benign_top", "offline"))["n"]),
        "New phishing caught, online": (row(("phish_new", "online"))["flagged"], row(("phish_new", "online"))["n"]),
    }
    gates = []
    for name, how, d, gate, target in GATES:
        v, n = measured[name]
        if d is None or gate is None:
            state = "info"
        elif v is None or n < MIN_N:
            state = "not judged"
        else:
            state = "pass" if (v <= gate if d == "max" else v >= gate) else "FAIL"
        gates.append({"name": name, "how": how, "value": v, "n": n, "gate": (("≤ " if d == "max" else "≥ ") + str(gate)) if gate is not None else "",
                      "target": (("≤ " if d == "max" else "≥ ") + str(target)) if d else "≥ " + str(target), "state": state})

    pareto = {}
    for mode, c in causes.items():
        tot, run, rows_ = sum(c.values()), 0, []
        for cause, k in c.most_common():
            run += k
            rows_.append({"cause": cause, "n": k, "pct": pct(k, tot), "cum": pct(run, tot)})
        pareto[mode] = {"missed": tot, "causes": rows_}

    def sample(pred, k=20):
        out_ = []
        for rid, (_, label, g, online, url) in inp.items():
            x = res.get(rid)
            if x and pred(label, g, online, x):
                out_.append({"group": g, "mode": "online" if online == "1" else "offline", "url": url[:140], "verdict": x["verdict"],
                             "why": why_missed(online, x) if label == "phish" else "", "reason": x["top"]})
        return out_[:k]

    misses = {
        "phishing shown as trusted": sample(lambda l, g, o, x: l == "phish" and x["verdict"] == "trusted"),
        "phishing not flagged (online)": sample(lambda l, g, o, x: l == "phish" and o == "1" and x["verdict"] not in CAUGHT),
        "real sites flagged as danger": sample(lambda l, g, o, x: l == "benign" and x["verdict"] == "danger"),
        "real sites flagged as suspicious": sample(lambda l, g, o, x: l == "benign" and x["verdict"] == "suspicious"),
    }
    rep = {"meta": meta, "headline": head, "gates": gates, "pareto": pareto, "groups": rows, "misses": misses,
           "median_ms_online": sorted([x["ms"] for k, x in res.items() if k.endswith("-on")] or [0])[len([1 for k in res if k.endswith("-on")]) // 2]}
    json.dump(rep, open(os.path.join(out, "eval-report.json"), "w"), indent=1, ensure_ascii=False)

    md = [f"# Horus Shield link-check benchmark", "", f"Run {meta['date']}. Labels from OpenPhish, phishunt.io (via the pack's phish-state.json) and Tranco, not from Horus's own verdicts.",
          f"Known-phishing set: {meta['sources'].get('phish_state')} domains in today's pack, newest seen {meta['sources'].get('phish_state_newest')}.", "",
          "## Red lines and targets", "", "| | Measured | n | Red line (PR fails) | Target | |", "| --- | --- | --- | --- | --- | --- |"]
    md += [f"| {g['name']} | {g['value'] if g['value'] is not None else 'n/a'} | {g['n']} | {g['gate']} | {g['target']} | {g['state']} |" for g in gates]
    md += ["", f"_{', '.join(g['how'] for g in gates[:1])}; the others as named. Not judged under {MIN_N} links._"]
    for mode in ("online", "offline"):
        pz = pareto[mode]
        md += ["", f"## Why phishing was missed, {mode} ({pz['missed']} links, Pareto)", "", "| Cause | n | % | cumulative % |", "| --- | --- | --- | --- |"]
        md += [f"| {r['cause']} | {r['n']} | {r['pct']} | {r['cum']} |" for r in pz["causes"]]
    md += ["", "## All measures", "", "| Measure | % |", "| --- | --- |"]
    md += [f"| {k} | {v if v is not None else 'n/a'} |" for k, v in head.items()]
    md += ["", "| Group / mode | n | danger | suspicious | unknown | trusted | error |", "| --- | --- | --- | --- | --- | --- | --- |"]
    md += [f"| {k} | {v['n']} | {v['danger']} | {v['suspicious']} | {v['unknown']} | {v['trusted']} | {v['error']} |" for k, v in rows.items()]
    for k, v in misses.items():
        md += ["", f"## {k} ({len(v)} shown)", ""] + [f"- `{m['url']}` ({m['group']}, {m['mode']}): {m['verdict']}{' (' + m['why'] + ')' if m['why'] else ''}. {m['reason']}" for m in v]
    open(os.path.join(out, "eval-report.md"), "w", encoding="utf-8").write("\n".join(md) + "\n")
    print("\n".join(md))


def gate(out):
    rep = json.load(open(os.path.join(out, "eval-report.json")))
    bad = [g for g in rep["gates"] if g["state"] == "FAIL"]
    for g in bad:
        print(f"::error::Link check red line crossed: {g['name']} = {g['value']} (red line {g['gate']}, n={g['n']})")
    if bad:
        sys.exit(1)
    print("Link check: no red line crossed.")


if __name__ == "__main__":
    {"build": build, "report": report, "gate": gate}[sys.argv[1]](sys.argv[2])
