#!/usr/bin/env python3
"""Copy every Cloudflare Workers KV namespace of the account into JSON files, for the encrypted daily backup.

Usage: CF_API_TOKEN=... CF_ACCOUNT_ID=... python3 tools/kv_dump.py OUT_DIR
The token needs only "Account > Workers KV Storage > Read". One file per namespace (its title), each
{"namespace": ..., "id": ..., "keys": [{"name", "expiration", "metadata", "value" | "value_b64"}]}.
Restore: tools/kv_dump.py has no restore on purpose; put values back with `wrangler kv bulk put` (one
JSON array of {"key","value","expiration","metadata"} per namespace) if a namespace is ever lost.
"""
import base64, json, os, sys, time, urllib.parse, urllib.request

API = "https://api.cloudflare.com/client/v4"


def call(path, raw=False):
    # strip: a token pasted into the GitHub secret often ends with a newline, which no HTTP header may carry
    req = urllib.request.Request(API + path, headers={"Authorization": "Bearer " + os.environ["CF_API_TOKEN"].strip()})
    for attempt in range(5):
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                body = r.read()
                return body if raw else json.loads(body)
        except urllib.error.HTTPError as e:
            if e.code == 429 or e.code >= 500:
                time.sleep(2 ** attempt); continue
            raise
    raise RuntimeError("Cloudflare API kept failing: " + path)


def main(out):
    acc = os.environ["CF_ACCOUNT_ID"].strip()
    os.makedirs(out, exist_ok=True)
    spaces, page = [], 1
    while True:
        r = call(f"/accounts/{acc}/storage/kv/namespaces?per_page=100&page={page}")
        spaces += r["result"]
        if page >= (r.get("result_info") or {}).get("total_pages", 1): break
        page += 1
    total = 0
    for ns in spaces:
        keys, cursor = [], ""
        while True:
            q = "?limit=1000" + ("&cursor=" + urllib.parse.quote(cursor) if cursor else "")
            r = call(f"/accounts/{acc}/storage/kv/namespaces/{ns['id']}/keys{q}")
            keys += r["result"]
            cursor = (r.get("result_info") or {}).get("cursor") or ""
            if not cursor: break
        rows = []
        for k in keys:
            v = call(f"/accounts/{acc}/storage/kv/namespaces/{ns['id']}/values/{urllib.parse.quote(k['name'], safe='')}", raw=True)
            row = {"name": k["name"], "expiration": k.get("expiration"), "metadata": k.get("metadata")}
            try: row["value"] = v.decode("utf-8")
            except UnicodeDecodeError: row["value_b64"] = base64.b64encode(v).decode()
            rows.append(row)
        safe = "".join(c if c.isalnum() or c in "-_" else "_" for c in ns["title"])
        with open(os.path.join(out, safe + ".json"), "w") as f:
            json.dump({"namespace": ns["title"], "id": ns["id"], "keys": rows}, f, ensure_ascii=False, indent=1)
        print(f"{ns['title']}: {len(rows)} keys")
        total += len(rows)
    print(f"{len(spaces)} namespaces, {total} keys")


if __name__ == "__main__":
    main(sys.argv[1])
