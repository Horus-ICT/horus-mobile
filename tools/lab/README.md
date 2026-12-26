# Detection lab: the app's own APK rules, on a computer

Reads APK files without running them (androguard), then judges them with the app's `ApkCheck` and `ApkFile`, with and without the malware list.
Work in progress: `facts.py DIR OUT` writes what each file says about itself; `Lab.kt` judges it. `stubs/` stands in for the Android classes the rules import.
`IntelData` and `Bloom` are cut out of `Intel.kt` at build time. Real malware only in the isolated VM: never in this repository and never in CI.
