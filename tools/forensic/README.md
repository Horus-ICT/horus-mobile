# Horus forensic check (USB)

Answers "is this phone compromised?" from Android's own records, which an app inside the phone cannot read:
which apps used the **camera, microphone, location, SMS, contacts and call log, when, and whether they were on screen
or in the background** (`dumpsys appops`), which Accessibility services are bound, and every app's installer. It
checks them against the Horus threat pack (stalkerware and mercenary spyware, from MVT's and Echap's indicators).

Horus Shield on the phone raises the alarm; this check, from a computer, gives the evidence.

```
adb devices                      # the phone, with USB debugging on
python horus_forensic.py --out case-01 --intel horus-intel.json
```

`case-01/` then holds the raw files with their SHA-256 (`sha256.json`, so the evidence can be checked later),
`report.json` and `report.html` (English and Arabic). Nothing on the phone is changed and nothing is sent anywhere.
`--from-dir` re-analyses files collected earlier. Needs Python 3 and adb only, so Horus Sec (Windows) can call it.

Verdict: **compromised** (a known spyware package), **suspicious** (a non-system app used the camera or microphone
while not on screen, or an outside-store app holds Accessibility), **review**, or **clean** ("no signs found", never
"protected").

Test: `python test_forensic.py`. It fetches real dumpsys files from MVT's test data at a fixed commit (MVT's
licence does not allow copying them here) and checks the parser gives what MVT's own tests expect from them.
