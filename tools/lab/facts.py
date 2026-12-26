"""What an APK says about itself, read without running it, in the shape Lab.kt expects."""
import hashlib
from loguru import logger; logger.remove()
from androguard.core.apk import APK
NS = "{http://schemas.android.com/apk/res/android}"
B = "android.permission.BIND_"


def write(p, out):
    a = APK(p); m = a.get_android_manifest_xml(); pk = a.get_package(); app = m.find("application"); c = []; b = set()
    full = lambda x: pk + x if x.startswith(".") else (x if "." in x else pk + "." + x)
    if app.get(NS + "name"): c.append(full(app.get(NS + "name")))
    for t in ("activity", "service", "receiver", "provider"):
        for x in app.findall(t):
            if x.get(NS + "name") and not x.get(NS + "splitName"): c.append(full(x.get(NS + "name")))
            b.add((t, x.get(NS + "permission")))
    flags = "".join("1" if k in b else "0" for k in (("service", B + "ACCESSIBILITY_SERVICE"), ("service", B + "NOTIFICATION_LISTENER_SERVICE"), ("receiver", B + "DEVICE_ADMIN")))
    try: cert = [hashlib.sha1(d).hexdigest().upper() for d in (a.get_certificates_der_v3() or a.get_certificates_der_v2() or [x.dump() for x in a.get_certificates()])]
    except Exception: cert = []
    try: label = (a.get_app_name() or pk).replace("\n", " ").replace("\t", " ")[:100]
    except Exception: label = pk
    perms = sorted(set(a.get_permissions()))
    rows = [pk, label, "\t".join(perms), flags, "\t".join(cert), hashlib.sha256(open(p, "rb").read()).hexdigest(), "", "", p] + c
    open(out, "w", encoding="utf-8").write("\n".join(rows))
    return {"pkg": pk, "label": label, "perms": perms, "flags": flags}
