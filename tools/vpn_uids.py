"""Reads `adb shell dumpsys connectivity` and says whether Android applies the open VPN to two apps.

usage: vpn_uids.py <dump> <bank uid> <other uid>   -> "vpn bank=outside other=inside"
Android prints the VPN's reach as uid ranges (Uids: <{0-10190, 10192-99999}>); an app left out is a gap in them.
"""
import re
import sys


def ranges(dump):
    """The uid ranges of the connected VPN network, or None when there is none."""
    for line in dump.splitlines():
        if "NetworkAgentInfo" in line and re.search(r"Transports: [A-Z_|]*VPN", line):
            m = re.search(r"Uids: <\{?([^>}]*)\}?>", line)
            if m:
                return [tuple(int(x) for x in (r.split("-") * 2)[:2]) for r in re.findall(r"\d+(?:-\d+)?", m.group(1))]
    return None


def where(found, uid):
    if found is None or not uid.isdigit():
        return "unknown"
    return "inside" if any(a <= int(uid) <= b for a, b in found) else "outside"


if __name__ == "__main__":
    text = open(sys.argv[1], encoding="utf-8", errors="replace").read()
    r = ranges(text)
    print(f"vpn bank={where(r, sys.argv[2])} other={where(r, sys.argv[3])}")
    print("vpn ranges:", r)
    if r is None:
        print("\n".join("vpn line: " + x.strip()[:600] for x in text.splitlines() if "VPN" in x)[:4000])
