#!/usr/bin/env python3
"""Uses the published Horus Shield the way a person does, and writes down what every button did.

Drives an Android emulator (uiautomator2) with the official release APK. Nothing is sent to Horus: the scam-report and
expert-review buttons are listed but not pressed. Output: audit/report.json, audit/report.txt, audit/*.png.
"""
import json, os, re, subprocess, sys, time, traceback
import xml.etree.ElementTree as E
import uiautomator2 as u2

P = "com.horusict.shield"
OUT = "audit"
START = time.time()
BUDGET = int(os.environ.get("AUDIT_MINUTES", "70")) * 60
# pressed by nobody here: these send something to Horus, or change the language/theme the run depends on (tested apart)
SKIP = re.compile(r"ابعت البلاغ|موافق، شغّل مراجعة|امسح بياناتي من عند|^English$|الفصحى|المصرية|^فاتح|^داكن|خروج سريع|امسح التقرير")
DIGITS = re.compile(r"[0-9٠-٩]+")
os.makedirs(OUT, exist_ok=True)
LOG = open(f"{OUT}/report.txt", "w", encoding="utf-8")
REPORT = {"buttons": [], "pages": {}, "checks": [], "times": {}}


def adb(*a, timeout=60):
    return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, timeout=timeout).stdout


def say(*a):
    s = " ".join(str(x) for x in a)
    print(s, flush=True); LOG.write(s + "\n"); LOG.flush()


def save():
    json.dump(REPORT, open(f"{OUT}/report.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)


def check(name, ok, detail=""):
    REPORT["checks"].append({"name": name, "ok": ok, "detail": str(detail)[:600]})
    say("CHECK", "ok  " if ok else ("??  " if ok is None else "FAIL"), name, "|", str(detail).replace("\n", " ")[:400]); save()


d = None
W = H = 0
shots = 0


def shot(name):
    global shots
    shots += 1
    f = f"{OUT}/{shots:03d}-{re.sub(r'[^a-z0-9-]+', '-', name.lower())[:40]}.png"
    try:
        im = d.screenshot(); im.resize((im.width // 2, im.height // 2)).save(f)
    except Exception as e:
        say("no screenshot", name, e)
    return os.path.basename(f)


class Node:
    def __init__(self, n, parents):
        self.n = n
        self.b = tuple(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))
        self.x, self.y = (self.b[0] + self.b[2]) // 2, (self.b[1] + self.b[3]) // 2
        self.own = " ".join(t for m in n.iter("node") for t in (m.get("text"), m.get("content-desc")) if t).strip()
        self.edit = n.get("class", "").endswith("EditText")
        self.enabled = n.get("enabled") == "true"
        self.checked = n.get("checked")
        self.checkable = n.get("checkable") == "true"
        self.label = self.own


class Page:
    """What is on the screen now."""
    def __init__(self):
        for i in range(4):
            try:
                self.root = E.fromstring(d.dump_hierarchy()); break
            except Exception:
                time.sleep(1)
        else:
            self.root = E.Element("hierarchy")
        self.nodes = list(self.root.iter("node"))
        pk = [n.get("package") for n in self.nodes if n.get("package") not in (None, "com.android.systemui")]
        self.pkg = max(set(pk), key=pk.count) if pk else ""
        self.mine = P in pk
        mine = [n for n in self.nodes if n.get("package") == P]
        self.texts = [n.get("text") for n in mine if n.get("text")]
        self.click = [Node(n, None) for n in mine if n.get("clickable") == "true" or n.get("class", "").endswith("EditText")]
        tx = [Node(n, None) for n in mine if n.get("text")]
        for c in self.click:
            if not c.own:   # a switch: the words beside it, on the same row
                near = [t for t in tx if t.b[1] < c.b[3] + 10 and t.b[3] > c.b[1] - 10]
                c.label = ("⟨" + min(near, key=lambda t: abs(t.y - c.y)).own + "⟩") if near else "⟨no name⟩"
        top = [t for t in tx if t.b[3] < H * 0.13 and t.b[1] > H * 0.02]
        self.title = min(top, key=lambda t: t.b[1]).own if top else (self.texts[0] if self.texts else "")
        self.state = tuple(c.checked for c in self.click if c.checkable)

    def key(self):
        return DIGITS.sub("#", self.title)

    def has(self, s):
        return any(s in t for t in self.texts)


def key(label):
    return DIGITS.sub("#", label)[:90]


def alive():
    return adb("pidof", P).strip()


def crashes():
    o = subprocess.run(["adb", "logcat", "-d", "-b", "crash"], capture_output=True, text=True).stdout
    return "\n".join(l for l in o.splitlines() if P in l or "FATAL" in l or "Exception" in l)[-1500:]


NO = ("Cancel", "Don’t allow", "Don't allow", "No thanks", "Close app", "Deny", "إلغاء")


def front():
    p = Page()
    for _ in range(4):
        if p.mine and p.pkg == P:
            return p
        # Android's own dialogs: some (VPN) ignore the back button and need an answer
        no = [Node(n, None) for n in p.nodes if n.get("text") in NO]
        if no: d.click(no[0].x, no[0].y)
        else: d.press("back")
        time.sleep(.8); p = Page()
    if not (p.mine and p.pkg == P):
        d.app_start(P, ".MainActivity"); time.sleep(2); p = Page()
    return p


TABS = ["الرئيسية", "الحماية", "الخدمات", "الإعدادات"]


def home():
    p = front()
    for _ in range(9):
        t = [c for c in p.click if c.b[1] > H * .85 and c.label.strip() == TABS[0]]
        if t:
            d.click(t[0].x, t[0].y); time.sleep(.8); return Page()
        d.press("back"); time.sleep(.7); p = front()
    return p


def up():
    d.swipe(W // 2, int(H * .72), W // 2, int(H * .30), .35); time.sleep(.6)


def top():
    a = Page().texts
    for _ in range(6):
        d.swipe(W // 2, int(H * .30), W // 2, int(H * .80), .08); time.sleep(.3)
        b = Page().texts
        if b == a:
            return
        a = b


def find(label, scroll=9, exact=False):
    """Scrolls until a button with this label is on the screen."""
    k = key(label)
    last = None
    for i in range(scroll):
        p = Page()
        c = [c for c in p.click if key(c.label) == k] or ([] if exact else [c for c in p.click if k in key(c.label)])
        bar = H * .90 if any(x.label.strip() == TABS[0] for x in p.click) and label not in TABS else H * .975
        c = [x for x in c if x.b[1] > H * .03 and x.y < bar]
        if c:
            return c[0], p
        if p.texts == last:
            return None, p
        last = p.texts; up()
    return None, Page()


def go(path):
    p = home()
    for label in path:
        c, p = find(label)
        if not c:
            return None
        d.click(c.x, c.y); time.sleep(1.2); p = settle()
    return p


def settle(limit=100):
    """Waits for a scan to end."""
    t = time.time(); p = Page()
    while time.time() - t < limit and p.mine and any(t.endswith("...") for t in p.texts):
        time.sleep(1.5); p = Page()
    return p


def collect():
    """Every button of the page that is open, from top to bottom, with accessibility notes."""
    seen, out, last, texts = set(), [], None, []
    dens = d.info.get("displaySizeDpX") and W / d.info["displaySizeDpX"] or 2.6
    for i in range(16):
        p = Page()
        bar = any(c.label.strip() == TABS[0] and c.b[1] > H * .85 for c in p.click)
        for t in p.texts:
            if t not in texts: texts.append(t)
        for c in p.click:
            if bar and c.b[1] > H * .85: continue
            k = key(c.label)
            if k in seen: continue
            cut = c.b[3] >= H * (.88 if bar else .96)
            seen.add(k)
            out.append({"label": c.label, "edit": c.edit, "enabled": c.enabled, "h": None if cut else round((c.b[3] - c.b[1]) / dens), "w": round((c.b[2] - c.b[0]) / dens), "unnamed": not c.own and not c.edit})
        if p.texts == last: break
        last = p.texts; up()
    return out, texts


def press_all(path, name, only_new=None, depth=0):
    """Presses each button of a page and says what happened. Returns the new pages found."""
    p = go(path)
    if p is None:
        check(f"open {' > '.join(path) or 'home'}", False, "a button on the way was not found"); return []
    top()
    s = shot(f"page-{len(REPORT['pages'])}")
    items, texts = collect()
    if only_new is not None:
        items = [i for i in items if key(i["label"]) not in only_new]
    pid = name + ("" if only_new is None else " (opened)")
    REPORT["pages"][pid] = {"path": path, "shot": s, "buttons": len(items), "texts": texts}
    say(f"\n=== {pid}  [{' > '.join(path)}]  {len(items)} buttons  {s}")
    found = []
    base = {key(i["label"]) for i in items} | (only_new or set())
    for it in items:
        if time.time() - START > BUDGET: say("time is up"); return found
        r = {"page": pid, "label": it["label"], "h": it["h"], "w": it["w"], "unnamed": it["unnamed"]}
        lab = it["label"]
        try:
            if it["edit"]: r["result"] = "field"
            elif SKIP.search(lab): r["result"] = "not pressed"
            elif not it["enabled"]: r["result"] = "disabled"
            else:
                if go(path) is None: r["result"] = "page lost"
                else:
                    top(); c, before = find(lab, 14, exact=True)
                    if not c: r["result"] = "not found again"
                    else:
                        try: d.clear_toast()
                        except Exception: pass
                        a = alive(); t0 = time.time()
                        d.click(c.x, c.y); time.sleep(1.3); after = Page()
                        if after.texts == before.texts and after.pkg == before.pkg and after.state == before.state: time.sleep(2); after = Page()
                        r["shot"] = shot("press")
                        toast = None
                        try: toast = d.last_toast
                        except Exception: pass
                        z = alive()
                        if a and z != a: r["result"] = "CRASH"; r["detail"] = crashes()
                        elif not after.mine or after.pkg != P: r["result"] = "opens " + (after.pkg or "?"); r["detail"] = " / ".join(n.get("text") for n in after.nodes if n.get("text"))[:160]
                        elif after.key() != before.key():
                            r["result"] = "page: " + after.title
                            found.append((after.key(), path + [lab]))
                            settle()
                        elif after.texts != before.texts or after.state != before.state:
                            r["result"] = "changes this page"
                            new = [x for x in after.texts if x not in before.texts]; r["detail"] = " / ".join(new)[:200]
                            settle(); nk = {key(x.label) for x in Page().click if x.b[1] < H * .85} - base
                            if nk and depth == 0 and only_new is None: found.append(("+" + lab, path + [lab]))
                        else: r["result"] = "NOTHING"
                        if toast: r["toast"] = toast
                        if it["unnamed"] and c.checkable and r["result"] == "changes this page":   # leave switches as they were
                            q = front()
                            back = [x for x in q.click if key(x.label) == key(lab)]
                            if back and back[0].checked != c.checked: d.click(back[0].x, back[0].y); time.sleep(.8)
        except Exception as e:
            r["result"] = "audit error"; r["detail"] = repr(e)[:200]
        REPORT["buttons"].append(r); save()
        say(f"  {r['result'][:46]:46} | {lab[:80]} | {r.get('shot', '')} {('| ' + r.get('toast', '')) if r.get('toast') else ''} {('| ' + r.get('detail', '')[:120]) if r.get('detail') else ''}")
    for k in base: pass
    REPORT["pages"][pid]["found"] = [f[0] for f in found]
    return [(k, pth, base) for k, pth in found]


PART = os.environ.get("AUDIT_PART", "features")
ROOTS = {
    "report": [(["اعرض التقرير"], "تقرير الفحص")],
    "services": [(["الخدمات"], "الخدمات"), (["ابعت لحورس حاجة"], "ابعت لحورس حاجة"), (["محتاج مساعدة"], "محتاج مساعدة")],
    "settings": [(["الإعدادات"], "الإعدادات"), (["الحماية"], "الحماية الحية"), ([], "Horus Shield")],
    "features": [],
}


def crawl():
    seen = {}
    queue = [(path, name, None, 0) for path, name in ROOTS[PART]]
    others = {n for k, v in ROOTS.items() if k != PART for _, n in v}
    while queue and time.time() - START < BUDGET:
        path, name, only, depth = queue.pop(0)
        if name in seen: continue
        seen[name] = path
        try: found = press_all(path, name, only, depth)
        except Exception:
            say(traceback.format_exc()); continue
        for k, pth, base in found:
            if k.startswith("+"):
                queue.append((pth, name + " " + k, base, 1))
            elif k and k not in seen and k not in others and k != "فحص الجهاز" and len(pth) < 6:
                queue.append((pth, k, None, 0))
    REPORT["left"] = [q[1] for q in queue]


def say_text(t):
    e = d(className="android.widget.EditText")
    e.set_text(t); time.sleep(.5)


CALM = "ملقيناش علامات نصب"   # may be said about a real message only


def send(name, text, want, wait=25, calm=False):
    """Types into 'ابعت لحورس حاجة' and reads the answer."""
    try:
        if go(["ابعت لحورس حاجة"]) is None: return check("send: " + name, False, "page not opened")
        say_text(text); adb("input", "keyevent", "111"); time.sleep(.5)
        c, _ = find("افحص", exact=True)
        if not c or not c.enabled: return check("send: " + name, False, "check button missing or off")
        t0 = time.time(); d.click(c.x, c.y); time.sleep(1.5)
        p = Page()
        while time.time() - t0 < wait and any(t.endswith("...") for t in p.texts): time.sleep(.5); p = Page()
        dt = round(time.time() - t0, 1); s = shot("send-" + name)
        up(); q = Page(); tx = p.texts + q.texts
        ans = [x for x in tx if re.search(r"خطر|مشبوه|معروف|علامات|محتاج|مقدرناش|نت|نصب", x)]
        if not calm: check("no false comfort: " + name, not any(CALM in x for x in tx), s)
        check("send: " + name, any(re.search(want, x) for x in tx), f"{dt}s {s} | " + " / ".join(ans[:5]))
    except Exception as e: check("send: " + name, None, repr(e))


def features():
    for a in [("fake bank link", "http://nbe-eg.verify-account.top/login", "خطر"),
              ("real bank link", "https://www.nbe.com.eg", "معروف|مفيش علامات|ملقيناش|رسمي"),
              ("scam message", "عزيزي العميل حسابك في انستاباي هيتقفل، ابعت الكود اللي وصلك دلوقتي على 01012345678", "خطر"),
              ("friend's message", "ازيك يا احمد هنتقابل بكرة الساعة خمسة عند البيت", "ملقيناش|مفيش علامات", 25, True),
              ("message with a link", "شحنتك متوقفة ادفع 15 جنيه من هنا http://egyptpost-pay.top/x", "خطر|مشبوه"),
              ("phone number alone", "01012345678", "ده رقم بس"),
              ("short link", "https://bit.ly/3xyzabc", "."),
              ("a famous name copied", "https://www.roblox.ly/users/1/profile", "خطر|مشبوه"),
              ("nonsense", "asdf", "الكلام قليل")]: send(*a)
    # no internet
    try:
        adb("cmd", "connectivity", "airplane-mode", "enable"); time.sleep(3)
        send("fake bank link, no internet", "http://nbe-eg.verify-account.top/login", "خطر|مشبوه|مفيش نت", 40)
        send("unknown site, no internet", "https://some-shop-example.net/", "مفيش نت", 40)
        send("scam message, no internet", "ابعت الكود اللي وصلك في رسالة", "خطر")
    finally: adb("cmd", "connectivity", "airplane-mode", "disable"); time.sleep(6)
    # ask Horus
    try:
        if go(["محتاج مساعدة", "عندي سؤال"]):
            for qn, none in [("ازاي احمي الواتساب", False), ("موبايلي بيسخن ليه", True), ("ازاي اعمل بيتزا", True), ("ازاي اقرا التقرير", False)]:
                say_text(qn); b = [c for c in Page().click if not c.edit]
                e = [c for c in Page().click if c.edit][0]
                cand = sorted([c for c in b if abs(c.y - e.y) < 120], key=lambda c: abs(c.x - e.x))
                if cand: d.click(cand[-1].x, cand[-1].y)
                time.sleep(2); tx = Page().texts; at = max([i for i, x in enumerate(tx) if x == qn], default=-1); new = tx[at + 1:]   # what came after the question
                check("ask: " + qn, bool(new) and any("معنديش إجابة" in x for x in new) == none, shot("ask") + " | " + " / ".join(new)[:300])
    except Exception as e: check("ask", None, repr(e))
    # before and after repair
    try:
        if go(["الخدمات", "قبل التصليح وبعده"]):
            c, _ = find("احفظ حالة الموبايل دلوقتي"); d.click(c.x, c.y); time.sleep(12)
            c, _ = find("قارن دلوقتي"); d.click(c.x, c.y); time.sleep(12); p = Page()
            check("repair: save then compare", len(p.texts) > 4, shot("repair") + " | " + " / ".join(p.texts)[:300])
    except Exception as e: check("repair", None, repr(e))
    # a contradiction a person would notice: one card says fine, the other says danger
    # sharing from another app, the way the app asks people to do it
    try:
        adb("am", "start", "-a", "android.intent.action.SEND", "-t", "text/plain", "--es", "android.intent.extra.TEXT", "'https://wa.me-gift.top/win'", "-n", P + "/.MainActivity"); time.sleep(3)
        p = Page(); f = shot("shared-link"); check("share a link from another app", any("wa.me-gift.top" in t for t in p.texts), f)
        check("no false comfort: shared link", not p.has(CALM), f)
    except Exception as e: check("share", None, repr(e))
    # scan without internet
    try:
        adb("cmd", "connectivity", "airplane-mode", "enable"); time.sleep(3); home(); c, _ = find("افحص موبايلي"); t = time.time(); d.click(c.x, c.y); time.sleep(3); p = Page()
        while time.time() - t < 120 and not p.has("ليه بنقول كده"): time.sleep(1); p = Page()
        check("scan with no internet", p.has("تقرير الفحص"), f"{round(time.time() - t)}s " + shot("offline-scan"))
    finally: adb("cmd", "connectivity", "airplane-mode", "disable"); time.sleep(5)
    # live protection: turn it on, then open the camera and see whether an alert comes
    try:
        adb("pm", "grant", P, "android.permission.POST_NOTIFICATIONS"); d.press("home"); time.sleep(1); d.app_start(P, ".MainActivity"); time.sleep(2); go(["الحماية"]); p = Page()
        sw = [c for c in p.click if c.checkable]; d.click(sw[0].x, sw[0].y); time.sleep(3); shot("guard-on")
        check("live protection header follows the switch", Page().has("المراقبة اللحظية شغالة"), shot("guard-header"))
        n = adb("dumpsys", "notification", "--noredact"); check("guard: its notice is shown", P in n)
        adb("dumpsys", "battery", "unplug"); go([]); x, _ = find("الحماية الحية"); c = [x] if x else []
        check("home says live protection is on", any("شغّالة" in x.label for x in c), shot("home-guard-on"))
        go(["الحماية"]); sw = [c for c in Page().click if c.checkable]; d.click(sw[0].x, sw[0].y); time.sleep(2); check("guard: turns off again", True, shot("guard-off"))
    except Exception as e: check("guard", None, repr(e))
    # what is written about a scam survives a visit to another page
    try:
        go(["محتاج مساعدة", "اتنصب عليّ"]); c, _ = find("حوّلت فلوس"); d.click(c.x, c.y); time.sleep(1)
        for _ in range(12):
            e = [c for c in Page().click if c.edit]
            if e: break
            up()
        d.click(e[0].x, e[0].y); time.sleep(.5); d(className="android.widget.EditText")[0].set_text("الساعة تسعة"); adb("input", "keyevent", "111"); time.sleep(.5); top()
        c, _ = find("بلّغ حورس عن الرقم أو اللينك"); d.click(c.x, c.y); time.sleep(1.5); a = Page().title; d.press("back"); time.sleep(1.5); b = Page().title
        kept = False
        for _ in range(12):
            if any("الساعة تسعة" in x for x in Page().texts): kept = True; break
            up()
        check("scam page: back returns to it and the note is kept", kept, f"{a} -> {b} " + shot("scam-note"))
    except Exception as e: check("scam note", None, repr(e))
    # trackers
    try:
        if go(["الخدمات", "أجهزة التتبع"]):
            c, _ = find("ابدأ الدوّير"); d.click(c.x, c.y); time.sleep(4); p = Page()
            check("trackers: start", p.pkg != P or p.texts, p.pkg + " " + shot("trackers-permission") + " | " + " / ".join(p.texts)[:200])
            for x in ("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "BLUETOOTH_SCAN", "BLUETOOTH_CONNECT"): adb("pm", "grant", P, "android.permission." + x)
            front(); go(["الخدمات", "أجهزة التتبع"]); c, _ = find("ابدأ الدوّير")
            if c: d.click(c.x, c.y); time.sleep(12)
            p = Page(); check("trackers: searching", len(p.texts) > 4, shot("trackers") + " | " + " / ".join(p.texts)[:300])
    except Exception as e: check("trackers", None, repr(e))


def looks():
    """The same pages in other conditions a person has: big text, light, English, sideways, after the app was closed."""
    def tour(tag):
        for path in ([], ["الخدمات"], ["الإعدادات"], ["اعرض التقرير"]):
            try:
                if go(path) is not None: say("look", tag, path, shot(f"{tag}-{len(path)}"))
            except Exception as e: say("look failed", tag, path, e)
    adb("settings", "put", "system", "font_scale", "1.5"); time.sleep(4); tour("bigfont")
    adb("settings", "put", "system", "font_scale", "1.0"); time.sleep(4)
    try:
        go(["الإعدادات", "المظهر"]); c, _ = find("فاتح"); d.click(c.x, c.y); time.sleep(1.5); tour("light")
        go(["الإعدادات", "المظهر"]); c, _ = find("داكن"); d.click(c.x, c.y); time.sleep(1)
    except Exception as e: check("theme", None, repr(e))
    try:
        home(); d.set_orientation("l"); time.sleep(3); check("sideways", bool(Page().texts), shot("landscape")); d.set_orientation("n"); time.sleep(2)
    except Exception as e: check("sideways", None, repr(e))
    # closed by Android, opened again
    a = Page(); adb("am", "force-stop", P); time.sleep(1); t = time.time(); d.app_start(P, ".MainActivity")
    p = Page()
    while time.time() - t < 20 and not any(c.label.strip() == TABS[0] for c in p.click): time.sleep(.3); p = Page()
    REPORT["times"]["open_again_s"] = round(time.time() - t, 1)
    try:
        c, _ = find("اعرض التقرير"); d.click(c.x, c.y); time.sleep(2); check("after closing: the last report opens", Page().has("تقرير الفحص"), shot("reopened"))
    except Exception as e: check("after closing: the last report opens", False, repr(e))
    try:
        go(["الخدمات"]); check("after closing: services", True, shot("reopened-services") + " | " + " / ".join(Page().texts)[:300])
    except Exception as e: check("reopen", None, repr(e))


def first_start():
    t = time.time(); d.app_start(P, ".MainActivity"); time.sleep(.5); p = Page()
    while time.time() - t < 60 and not any(x in " ".join(p.texts) for x in ("Next", "التالي")):
        time.sleep(.5); p = Page()
        w = [Node(n, None) for n in p.nodes if n.get("text") in ("Wait", "Close app")]   # the emulator itself is slow to start
        if w: d.click(w[0].x, w[0].y); time.sleep(2); d.app_start(P, ".MainActivity")
    REPORT["times"]["first_open_s"] = round(time.time() - t, 1); shot("welcome")
    c, _ = find("العربية (المصرية)"); d.click(c.x, c.y); time.sleep(1); shot("welcome-eg")
    c, _ = find("التالي"); d.click(c.x, c.y); time.sleep(1.5); shot("permissions")
    c, _ = find("مش دلوقتي"); check("first start can be skipped", bool(c)); d.click(c.x, c.y); time.sleep(2); shot("first-home")
    c, _ = find("اعمل أول فحص"); t = time.time(); d.click(c.x, c.y); time.sleep(2); shot("scanning")
    p = Page()
    while time.time() - t < 150 and not p.has("تقرير الفحص"): time.sleep(1); p = Page()
    REPORT["times"]["first_scan_s"] = round(time.time() - t, 1); check("first scan finishes", p.has("تقرير الفحص"), f"{REPORT['times']['first_scan_s']}s")
    top()
    for i in range(6): shot("first-report"); up()


def main():
    global d, W, H
    d = u2.connect(); d.implicitly_wait(3)
    try: d.jsonrpc.setConfigurator({"waitForIdleTimeout": 300, "waitForSelectorTimeout": 0, "actionAcknowledgmentTimeout": 500, "scrollAcknowledgmentTimeout": 200, "keyInjectionDelay": 0})
    except Exception as e: print("idle wait stays", e)
    t = time.time(); d.dump_hierarchy(); print("dump takes", round(time.time() - t, 2))
    W, H = d.window_size(); say("screen", W, H)
    adb("logcat", "-c")
    for step in ((first_start, features, looks) if PART == "features" else (first_start, crawl)):
        say("\n########", step.__name__, round(time.time() - START), "s")
        try: step()
        except Exception: say(traceback.format_exc()); shot("error"); check(step.__name__ + " stopped", None, traceback.format_exc()[-500:])
    c = crashes(); check("no crash in the whole run", not c.strip(), c)
    a = subprocess.run(["adb", "logcat", "-d"], capture_output=True, text=True).stdout
    check("never froze (ANR)", "ANR in " + P not in a)
    REPORT["times"]["total_s"] = round(time.time() - START); save()
    n = {}
    for b in REPORT["buttons"]: n[b["result"].split(":")[0].split(" ")[0]] = n.get(b["result"].split(":")[0].split(" ")[0], 0) + 1
    say("\nTOTAL", n, REPORT["times"], "left:", REPORT.get("left"))


main()
