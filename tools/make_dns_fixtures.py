"""Writes the DNS test packets for NetWatchTest from dnspython (an independent DNS implementation), so the app's
parser is checked against someone else's encoder, not against itself. Run: python tools/make_dns_fixtures.py
Each fixture is a full IPv4/UDP packet as Android's VPN interface delivers it, hex-encoded, plus the expected values."""
import json, struct, dns.message, dns.rrset, dns.version

def csum(b):
    if len(b) % 2: b += b"\0"
    s = sum(struct.unpack("!%dH" % (len(b) // 2), b))
    while s >> 16: s = (s & 0xFFFF) + (s >> 16)
    return ~s & 0xFFFF

def ipv4_udp(src, dst, sport, dport, payload, ident=0x1234):
    udp = struct.pack("!HHHH", sport, dport, 8 + len(payload), 0) + payload
    hdr = struct.pack("!BBHHHBBH4s4s", 0x45, 0, 20 + len(udp), ident, 0x4000, 64, 17, 0, bytes(src), bytes(dst))
    hdr = hdr[:10] + struct.pack("!H", csum(hdr)) + hdr[12:]
    return hdr + udp

out = []
for name, qtype, qid in [("c2.example-spy.com", "A", 0x1a2b), ("WWW.Google.COM", "AAAA", 7), ("a.b.c.d.e.f.g.h.example.org", "HTTPS", 65535), ("xn--nb-olc.com", "A", 1)]:
    q = dns.message.make_query(name, qtype, id=qid, use_edns=0)
    wire = q.to_wire()
    pkt = ipv4_udp([10, 111, 222, 1], [10, 111, 222, 2], 40000 + qid % 1000, 53, wire)
    r = dns.message.make_response(q)
    if qtype == "A":
        r.answer.append(dns.rrset.from_text(name + ".", 60, "IN", "A", "192.0.2.7"))
    out.append({"name": name.lower().rstrip("."), "qtype": qtype, "id": qid, "packet": pkt.hex(), "query": wire.hex(), "reply": r.to_wire().hex(),
                "src": "10.111.222.1", "sport": 40000 + qid % 1000})
# not DNS queries: must be ignored
out.append({"name": None, "packet": ipv4_udp([10, 111, 222, 1], [10, 111, 222, 2], 5000, 123, b"\x23" + b"\0" * 47).hex()})  # NTP
tcp = bytearray(bytes.fromhex(out[0]["packet"])); tcp[9] = 6
out.append({"name": None, "packet": bytes(tcp).hex()})  # TCP, not UDP
resp = dns.message.make_response(dns.message.make_query("x.com", "A", id=3)).to_wire()
out.append({"name": None, "packet": ipv4_udp([10, 111, 222, 1], [10, 111, 222, 2], 5001, 53, resp).hex()})  # a response, not a query
json.dump({"generator": f"dnspython {dns.version.version}", "cases": out}, open("app/src/test/resources/dns/cases.json", "w"), indent=1)
print(len(out), "cases")
