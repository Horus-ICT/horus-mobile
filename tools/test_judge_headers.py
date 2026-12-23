"""Offline checks for judge_headers. Run: python3 tools/test_judge_headers.py"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from email.message import Message
from judge_headers import judge_headers

GOOD = {"content-security-policy": "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'",
        "strict-transport-security": "max-age=31536000; includeSubDomains", "x-content-type-options": "nosniff",
        "referrer-policy": "strict-origin-when-cross-origin", "cache-control": "no-store"}


def h(**change):
    m = Message()
    for k, v in {**GOOD, **{k.replace("_", "-"): v for k, v in change.items()}}.items():
        if v is not None:
            m[k] = v
    return m


assert judge_headers("/studio/", h()) == []
for k in ("content_security_policy", "strict_transport_security", "x_content_type_options", "referrer_policy", "cache_control"):
    assert judge_headers("/studio/", h(**{k: None})), k
assert judge_headers("/", h(cache_control=None)) == []
assert judge_headers("/", h(content_security_policy="script-src 'self' 'unsafe-inline'; frame-ancestors 'none'"))
assert judge_headers("/", h(strict_transport_security="max-age=60"))
print("ok - a missing or weakened security header is noticed")
