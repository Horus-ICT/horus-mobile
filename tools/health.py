#!/usr/bin/env python3
"""Horus Shield health check, for Horus Studio's Health page and the owner's alerts.

Runs every hour and after every build (see .github/workflows/guard.yml). Writes health.json:
  {"at": ..., "status": "ok|warn|bad", "checks": [{"id", "status", "title", "detail", "fix"}]}
Standard library only.
"""
import json, os, sys, time, urllib.request, urllib.error
from datetime import datetime, timezone, date
from judge_headers import PAGES, judge_headers
from judge_intel import judge_intel

REPO = os.environ.get("GITHUB_REPOSITORY", "Horus-ICT/horus-mobile")
TOKEN = os.environ.get("GH_TOKEN", "")
SITE = "https://horusict.com"
REL = "https://github.com/Horus-ICT/horus-mobile-releases/releases/download/apk"
UA = "Mozilla/5.0 (HorusShield health check)"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None


def http(url, follow=True, head=False):
    """(status, body or '', location). Never raises."""
    req = urllib.request.Request(url, method="HEAD" if head else "GET", headers={"User-Agent": UA})
    opener = urllib.request.build_opener() if follow else urllib.request.build_opener(NoRedirect)
    try:
        with opener.open(req, timeout=40) as r:
            return r.status, (b"" if head else r.read(200_000)).decode("utf-8", "replace"), r.headers.get("location", "")
    except urllib.error.HTTPError as e:
        return e.code, "", e.headers.get("location", "") if e.headers else ""
    except Exception as e:
        return 0, str(e)[:200], ""


def api(path):
    req = urllib.request.Request("https://api.github.com" + path, headers={
        "Authorization": f"Bearer {TOKEN}", "Accept": "application/vnd.github+json", "User-Agent": UA})
    with urllib.request.urlopen(req, timeout=40) as r:
        return json.load(r)


checks = []


def add(id, status, title, detail="", fix=""):
    checks.append({"id": id, "status": status, "title": title, "detail": detail, "fix": fix})


# 1. the website
code, body, _ = http(SITE + "/")
if code == 200 and "Horus" in body:
    add("site", "ok", "Website is up", "horusict.com opens normally.")
elif code in (403, 503) and ("challenge" in body.lower() or "cf-" in body.lower() or code == 403):
    add("site", "bad", "Website shows a \"verify you are human\" page", f"horusict.com answered {code}. Under Attack Mode or Bot Fight Mode is probably on.",
        "In Cloudflare: Security > Settings, turn off Under Attack Mode and Bot Fight Mode.")
else:
    add("site", "bad", "Website is down", f"horusict.com answered {code or 'nothing'}.", "Open Cloudflare and check the latest site deployment in Workers & Pages.")

# 1b. the site's security headers, as visitors really get them (tools/judge_headers.py)
missing, read = [], 0
for path in PAGES:
    try:
        req = urllib.request.Request(SITE + path, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=40) as r:
            missing += [f"{path}: {m}" for m in judge_headers(path, r.headers)]
            read += 1
    except Exception:
        continue      # a page that does not open is another check's news
if missing:
    add("headers", "bad", "The website lost a protection setting", " · ".join(missing)[:300], "Ask Claude to compare site/_headers with what Cloudflare serves.")
elif read == len(PAGES):
    add("headers", "ok", "Website protection settings are in place", "Security headers checked on the home, download and Studio pages.")
else:
    add("headers", "warn", "Could not check every page's protection settings", f"{read} of {len(PAGES)} pages opened.")

# 2. the download link and the file behind it
# Since site #16 (2026-12-10) /download goes to the download-by-code page /get/, which hands out the APK
# after a code approved in Studio; the old direct redirect to the APK is still accepted.
code, _, loc = http(SITE + "/download", follow=False)
apk_code, _, _ = http(REL + "/HorusShield.apk", head=True)
get_ok = False
# Only the site's own /get/ counts (relative, or absolute on horusict.com), never another host.
to_get = loc.rstrip("/") in ("/get", SITE + "/get", "https://www.horusict.com/get")
if code in (301, 302) and to_get:
    get_code, get_body, _ = http(SITE + "/get/", follow=False)  # the page itself, no hop elsewhere
    get_ok = get_code == 200 and "get.js" in get_body
to_apk = loc.split("?")[0] in (REL + "/HorusShield.apk",)  # the old direct link, only to our own release
if code in (301, 302) and (to_apk or get_ok) and apk_code == 200:
    add("download", "ok", "Download link works", "horusict.com/download opens the download page, and the latest version is published.")
elif apk_code != 200:
    add("download", "bad", "App file is missing", f"HorusShield.apk answered {apk_code}.", "The check republishes it by itself. If it stays red for an hour, ask Claude.")
else:
    add("download", "bad", "Download link on the website is broken", f"horusict.com/download answered {code}" + (f" to {loc}" if loc else "") + (", and the /get/ page did not open." if to_get else "."), "Check that the website is up, that the _redirects file exists and that site/get/ was deployed.")

# 3. what users have vs what was approved
live = None
code, body, _ = http(REL + "/version.json")
try:
    live = json.loads(body) if code == 200 else None
except Exception:
    live = None
if not live:
    add("version", "bad", "Update file is missing", f"version.json answered {code}.", "Installed apps will not see new versions. The check republishes it by itself.")

last_ok = None   # newest main build whose publish step succeeded
pending = None   # newest main build that finished but did not publish
running = None
if TOKEN:
    try:
        runs = api(f"/repos/{REPO}/actions/workflows/build.yml/runs?branch=main&per_page=15")["workflow_runs"]
        runs = [r for r in runs if r["event"] in ("push", "workflow_dispatch")]
        for r in runs:
            if r["status"] != "completed":
                running = running or r
                continue
            if r["conclusion"] == "cancelled":
                continue   # replaced by a newer push to main (one build at a time); that one publishes
            jobs = {j["name"]: j for j in api(f"/repos/{REPO}/actions/runs/{r['id']}/jobs")["jobs"]}
            pub = jobs.get("publish", {}).get("conclusion")
            if pub == "success":
                last_ok = r
                break
            if pending is None:
                failed = [n for n, j in jobs.items() if j.get("conclusion") == "failure"]
                pending = (r, failed, pub)
    except Exception as e:
        add("builds", "warn", "Could not read the build status", str(e)[:150])

if live and last_ok:
    v = live.get("versionName", "?")
    if pending and pending[0]["run_number"] > last_ok["run_number"]:
        r, failed, pub = pending
        why = ("the emulator test failed" if "smoke" in failed else "the build failed" if "build" in failed
               else "the publish step failed" if "publish" in failed else "the publish step was skipped")
        add("publish", "bad", "The latest change did not reach users",
            f"Build {r['run_number']} ({(r['head_commit'] or {}).get('message', '').splitlines()[0][:60]}): {why}. Users are still on {v}.",
            "Open Releases in Studio, or ask Claude to find the cause.")
    else:
        add("publish", "ok", f"Users have the latest version ({v})", "The last approved change was published.")
if running:
    add("building", "warn", "A version is being built now", f"Build {running['run_number']} is running; it takes about half an hour.")

# 4. the urgent alert
code, body, _ = http(SITE + "/alert.json")
try:
    a = json.loads(body) if code == 200 else None
except Exception:
    a = None
if a is None:
    add("alert", "warn", "Urgent alert file does not open", f"alert.json answered {code}. If you publish an alert, phones will not see it.",
        "Bot Fight Mode is probably blocking the app. Turn it off in Cloudflare.")
elif a.get("active"):
    until = a.get("until")
    txt = (a.get("text") or {}).get("eg") or (a.get("text") or {}).get("en") or ""
    expired = bool(until) and date.fromisoformat(until) < date.today()
    if expired:
        add("alert", "ok", "No alert showing", "The last alert has expired.")
    elif len(txt.strip()) < 15 or txt.strip().lower() in ("test", "تجربة", "تست"):
        add("alert", "bad", "A test-looking alert is showing to everyone", f"\"{txt[:60]}\" {'until ' + until if until else 'with no end date'}.",
            "In Studio: Urgent alert > Stop the alert.")
    else:
        add("alert", "warn", "An urgent alert is showing to users", f"\"{txt[:80]}\" {'until ' + until if until else 'with no end date - remember to stop it'}.")
else:
    add("alert", "ok", "No urgent alert", "")

# 4b. Studio sign-in secrets (horusict-site functions/api/studio: signin-health; answers only ok/bad, cached 10 min)
code, body, _ = http(SITE + "/api/studio/signin-health")
try:
    s = json.loads(body) if code == 200 else None
except Exception:
    s = None
SECRET_FIX = ("Make a new client secret (GitHub: Settings > Developer settings > OAuth Apps > Horus Studio; "
              "Microsoft: Azure > App registrations > Certificates & secrets), paste it in Cloudflare > horusict-site > "
              "Settings > Variables and secrets, then redeploy.")
if s is None:
    add("studio", "warn", "Could not check Studio sign-in", f"signin-health answered {code or 'nothing'}.",
        "If this stays, check the latest horusict-site deployment in Cloudflare.")
elif s.get("ok"):
    add("studio", "ok", "Studio sign-in works", f"GitHub: {s.get('github')}, Microsoft: {s.get('entra')}.")
elif s.get("github") in ("bad-secret", "expired-secret") or s.get("entra") in ("bad-secret", "expired-secret"):
    add("studio", "bad", "Studio sign-in is broken", f"GitHub: {s.get('github')}, Microsoft: {s.get('entra')}.", SECRET_FIX)
else:
    # an odd or missing answer from GitHub or Microsoft (rate limit, outage) is not proof the secret is wrong;
    # it opened a false red issue (#34) on 2026-12-03 and cleared itself on the next run
    add("studio", "warn", "Could not confirm Studio sign-in", f"GitHub: {s.get('github')}, Microsoft: {s.get('entra')}.",
        "Usually a passing hiccup at GitHub or Microsoft. If it stays for hours, sign in to Studio to check.")

# 5. change requests waiting on a failed test
if TOKEN:
    try:
        bad_prs = []
        for p in api(f"/repos/{REPO}/pulls?state=open&per_page=30"):
            rs = api(f"/repos/{REPO}/actions/runs?head_sha={p['head']['sha']}&per_page=3")["workflow_runs"]
            if rs and rs[0]["status"] == "completed" and rs[0]["conclusion"] == "failure":
                bad_prs.append(f"#{p['number']} {p['title'][:40]}")
        if bad_prs:
            add("changes", "warn", "Change requests with a failed test", " · ".join(bad_prs), "Open Changes: reject them or ask Claude to fix them.")
    except Exception:
        pass

# 6. the OneDrive backup (written by .github/workflows/backup.yml)
if TOKEN:
    try:
        rel = api(f"/repos/{REPO}/releases/tags/backup-status")
        a = next((x for x in rel["assets"] if x["name"] == "backup.json"), None)
        b = None
        if a:
            req = urllib.request.Request(a["url"], headers={"Authorization": f"Bearer {TOKEN}", "Accept": "application/octet-stream", "User-Agent": UA})
            with urllib.request.urlopen(req, timeout=40) as r:
                b = json.load(r)
        if b:
            age_h = (datetime.now(timezone.utc) - datetime.fromisoformat(b["at"].replace("Z", "+00:00"))).total_seconds() / 3600
            if not b.get("ok"):
                add("backup", "bad", "The last backup failed", f"{int(age_h)} hours ago.", "Open Backup in Studio to see why.")
            elif age_h > 36:
                add("backup", "bad", "No backup for more than a day", f"Last good backup {int(age_h)} hours ago.", "Open Backup in Studio and run one now.")
            else:
                add("backup", "ok", "Backup is working", f"Last good copy {int(age_h)} hours ago; {len(b.get('files', []))} copies kept on OneDrive.")
    except urllib.error.HTTPError as e:
        if e.code == 404:
            add("backup", "warn", "No backup yet", "The first OneDrive backup has not run yet.")
    except Exception as e:
        add("backup", "warn", "Could not read the backup status", str(e)[:120])

# 7. the threat-intel pack, rebuilt daily by Horus-ICT/horus-intel
if TOKEN:
    try:
        rel = api("/repos/Horus-ICT/horus-intel/releases/tags/intel")
        pk = next((x for x in rel["assets"] if x["name"] == "horus-intel.json"), None)
        if not pk:
            add("intel", "bad", "Threat intel pack is missing", "The intel release has no horus-intel.json.", "Run \"Horus threat-intel pack\" in the horus-intel repository's Actions.")
        else:
            age_h = (datetime.now(timezone.utc) - datetime.fromisoformat(pk["updated_at"].replace("Z", "+00:00"))).total_seconds() / 3600

            def asset(name):
                x = next((x for x in rel["assets"] if x["name"] == name), None)
                if not x:
                    return b""
                req = urllib.request.Request(x["url"], headers={"Authorization": f"Bearer {TOKEN}", "Accept": "application/octet-stream", "User-Agent": UA})
                with urllib.request.urlopen(req, timeout=90) as r:
                    return r.read(60_000_000)
            log = asset("build.log").decode("utf-8", "replace")
            kept = [l.strip() for l in log.splitlines() if "keeping yesterday" in l or "skipped" in l or l.startswith("STALE:")]
            kept = [l.removeprefix("STALE:").strip() for l in kept]
            st = asset("intel-status.json")
            add("intel", *judge_intel(age_h, pk["size"] // 1024, json.loads(asset("horus-intel.json")).get("stats", {}), json.loads(st) if st else None, kept))
    except Exception as e:
        add("intel", "warn", "Could not read the threat intel status", str(e)[:120])

order = {"bad": 2, "warn": 1, "ok": 0}
overall = max((c["status"] for c in checks), key=lambda s: order[s], default="ok")
out = {"at": datetime.now(timezone.utc).isoformat(timespec="seconds"), "status": overall, "live": (live or {}).get("versionName"), "checks": checks}
json.dump(out, open("health.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(json.dumps(out, ensure_ascii=False, indent=1))
