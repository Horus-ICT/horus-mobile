"""The security headers horusict.com must send. Apart from health.py so it can be tested offline."""
import re

PAGES = ("/", "/get/", "/studio/")


def judge_headers(path, h):
    """What is wrong with a page's response headers (h.get is case-insensitive), as short texts; empty when all is well."""
    g = lambda k: (h.get(k) or "").lower()
    csp, bad = g("Content-Security-Policy"), []
    if "script-src 'self'" not in csp or re.search(r"script-src[^;]*'unsafe-(inline|eval)'", csp):
        bad.append("scripts from elsewhere are not refused")
    if "frame-ancestors 'none'" not in csp and g("X-Frame-Options") != "deny":
        bad.append("another site can show the page inside it")
    age = re.search(r"max-age=(\d+)", g("Strict-Transport-Security"))
    if not age or int(age[1]) < 15_552_000:
        bad.append("https is not enforced")
    if "nosniff" not in g("X-Content-Type-Options"):
        bad.append("file types can be guessed")
    if not g("Referrer-Policy"):
        bad.append("no referrer rule")
    if path == "/studio/" and "no-store" not in g("Cache-Control"):
        bad.append("Studio pages may be cached")
    return bad
