"""How the health check judges the published threat pack. Apart from health.py so it can be tested offline."""

# The pack on the release, judged on its own numbers and not on what its builder says: on 2026-12-22 a source moved,
# the phishing list went from 394,010 domains to 1,332, the build stayed green and this check said "up to date".
INTEL_FLOOR = {"stalkerware": 80, "c2Domains": 2500, "phishingDomains": 150_000, "popularDomains": 500_000}
INTEL_NAMES = {"stalkerware": "known spy apps", "c2Domains": "malware servers", "phishingDomains": "phishing sites", "popularDomains": "well-known sites"}


def judge_intel(age_h, size_kb, stats, status, kept):
    """(status, title, detail, fix) for the threat pack. stats: the published pack's own counters; status: what the last
    build reported (intel-status.json), or None; kept: build log lines about sources that were down."""
    small = [f"{INTEL_NAMES[k]}: {int(stats.get(k) or 0):,}, expected {v:,} or more" for k, v in INTEL_FLOOR.items() if int(stats.get(k) or 0) < v]
    if small:
        return "bad", "Threat intel lost a source", " · ".join(small)[:300], "Phones protect with less than they should. Ask Claude to check the source in horus-intel."
    if status and not status.get("ok"):
        return "bad", "The last threat intel build was stopped", " · ".join(status.get("problems") or ["no reason given"])[:300], \
            "Phones keep the last good pack. Ask Claude to check the source in horus-intel."
    if age_h > 36:
        return "bad", "Threat intel is out of date", f"Last update {int(age_h)} hours ago.", "Open the horus-intel repository's Actions and check the failed \"Horus threat-intel pack\" run."
    kept = kept + [x for x in (status or {}).get("stale") or [] if x not in kept]
    if kept:
        return "warn", "Threat intel updated, but some sources were down", " · ".join(kept)[:300], "Phones keep yesterday's data for those sources. If it repeats for days, ask Claude to check the source."
    return "ok", "Threat intel is up to date", f"Updated {int(age_h)} hours ago ({size_kb} KB, {int(stats['phishingDomains']):,} phishing sites).", ""
