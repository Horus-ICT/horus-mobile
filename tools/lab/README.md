# Detection lab: the app's own APK rules, measured on real malware

`bash tools/lab/lab.sh` inside an isolated virtual machine. Real malware only there: never in this repository, never in CI, never on a normal computer.

1. Builds the app's `ApkCheck` and `ApkFile` for a computer (`stubs/` stands in for the Android classes; `cut.py` takes `IntelData` out of `Intel.kt`).
2. Downloads clean apps from F-Droid and samples from MalwareBazaar: the newest, and up to 40 per family from the last six months. Samples stay in their AES zip.
   The abuse.ch Auth-Key is typed in the VM and kept in memory only.
3. With the network cut, opens 20 files at a time in a private folder, reads them (`facts.py`, androguard), judges them (`Lab.kt`), deletes them. Nothing is run or installed.
4. `results/results.csv` and `summary.txt`: fingerprints and verdicts, with the malware list and without it. The list comes from MalwareBazaar too, so only "rules_only" says what happens with malware nobody has listed.

Limits: this measures the check of a file before installing. What the scan and Horus Guard say about an installed app needs a phone.
