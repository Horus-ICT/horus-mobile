# Horus Shield (Android) — working rules

## What this is
Android security app by Horus ICT. Package `com.horusict.shield`, Kotlin, minSdk 26,
targetSdk 35, compileSdk 37. Scans the phone on the phone; read-only by design (fix buttons
open system settings, the user decides). Arabic (MSA + Egyptian) and English.
Target market: Egypt only, free, Google Play release planned.

## Repos (all under github.com/Horus-ICT; moved from medhatsaif010, whose old URLs still redirect.
Never create a repo with these names under medhatsaif010: installed apps rely on that redirect)
- horus-mobile            this repo, the app (public)
- horus-intel             signed threat pack the app downloads (public)
- horus-mobile-releases   where CI publishes the APK users download
- horusict-site           website + Horus Studio admin console (private, Cloudflare Pages)

## Two builds (product flavours, dimension `dist`)
- `direct`  the APK on GitHub releases (what users have today). Self-update and the optional
            root tools. `BuildConfig.SELF_UPDATE = true`, `BuildConfig.ROOT_TOOLS = true`.
- `play`    the Google Play bundle. No self-update, no `REQUEST_INSTALL_PACKAGES`, no
            FileProvider, no root tools (su is never run). Both flags false.
- Code that only the direct build may contain lives in `app/src/direct/` (`Updater.kt`, `Su.kt`,
  and a manifest adding `REQUEST_INSTALL_PACKAGES` + the FileProvider). `app/src/play/` holds
  stubs with the same API. Shared code gates UI on the BuildConfig flags.
- `UpdateCheck`'s background worker exists in both builds: it also delivers Horus Studio alerts.
- `tools/check-flavours.sh` (run in CI) fails if the play merged manifest gains the install
  permission or the FileProvider, or if the direct one loses them.

## Where to look
- docs/app-architecture.md   the developer guide to this app (read first); system-wide docs are private in horusict-site/docs
- app/src/main/java/com/horusict/shield/   about 6,400 lines of Kotlin
  - Collector.kt, Analyzer.kt, DeepScan.kt, AutoScan.kt   scan engine and scoring
  - EgApps.kt, RepairCheck.kt                             Egyptian bank/wallet checks
  - Intel.kt, IntelWork.kt                                threat pack: download, RSA-SHA256 verify
  - UrlCheck.kt                                           link check (redirects, domain age, page text; local-target guard)
  - MsgCheck.kt                                           shared-message check (the words of an SMS/WhatsApp message, on the phone)
  - LinkEval.kt + tools/link_eval.py                      link-check benchmark against outside labels (debug only)
  - UpdateCheck.kt                                        background update + Studio alert worker
  - Mdr.kt, ui/Review.kt                                  Horus review (opt-in MDR): consent, sending, "what was sent"
  - Trackers.kt                                           Bluetooth tracker radar
  - ScamReports.kt, Studio.kt                             scam reporting, Studio integration
  - RootScan.kt                                           root detection (both) + root tools (direct only, via Su)
  - Actions.kt, History.kt, Model.kt, AppState.kt, MainActivity.kt
  - ui/  AskHorus, Components, Guard (safety plan, WhatsApp step), Legal, LinkScreen (link + message check),
        Radar, ResultScreens (scanning + report), Screens (home, services, history, about), Settings, Wording
- app/src/direct/java/.../Updater.kt, Su.kt   direct-only (see above)
- app/src/main/AndroidManifest.xml, app/src/direct/AndroidManifest.xml,
  app/src/main/res/xml/network_security_config.xml
- app/build.gradle.kts
- .github/workflows/  build.yml (build, emulator test, sign, publish), guard.yml (hourly
  health check), backup.yml, vault.yml, rekey.yml
- tools/smoke.sh (emulator journey on API 34, runs the direct debug APK), tools/health.py,
  tools/check-flavours.sh

## Build
- `.devcontainer/`: ready-made environment for GitHub Codespaces (JDK 17, Gradle 9.9.3, SDK 37), no keys.
- `gradle testDirectDebugUnitTest`: JUnit tests in app/src/test (CI runs them before every build).
- `gradle assembleDirectDebug` (what the emulator test runs), `bundlePlayDebug`,
  `assembleDirectRelease` / `bundlePlayRelease` (need the official key; CI only).
- CI renames the direct APKs to `app-debug.apk` / `app-release.apk`, so smoke and publish
  steps are unchanged. The play AAB is uploaded as the `play-aab` CI artifact, never published.

## Before any task: deeper, not bigger
Answer these four in two lines before writing code, and build the answers into the work:
1. What would a top professional do here that the request does not ask for (the real goal)?
2. What is the rawest material they would start from (real data, real APKs, real links)?
3. Which specific methods and tools would they use?
4. What outside the code and outside Claude proves the result is right (a labelled set, a source
   document, a device test)? A change to a detection must come with such a check; for the link
   check that is `.github/workflows/link-eval.yml`, which runs on PRs that touch it.
   For the message check it is `MsgCheckTest` (ASLC-448, an outside labelled set, plus real-format SMS that must
   never be flagged).
   A change to a security check (intel signature, update checks, the local-target guard, link signals)
   must also add or update a unit test in app/src/test, and the test must fail if the check is weakened.

## Hard rules
1. NEVER push to `main`. Every push to main is built, signed with the official key and
   published to real users. Work on a branch and open a pull request; PRs get a debug
   preview build and emulator screenshots in a `preview-pr-N` release.
2. Never read, print, move or ask for the release keystore, the intel signing key, or any
   GitHub Actions secret. Do not edit rekey.yml or vault.yml.
3. Do not weaken: update checks (HTTPS + GitHub host + SHA-256 + same signer), intel
   signature verification, the link-check local-target guard, or the CI signer-fingerprint
   check. Release signer SHA-256:
   3F:67:B5:BF:64:96:25:FC:2D:F6:84:BD:CD:B3:49:DE:E0:7F:33:2A:F8:14:C7:CC:1E:4F:DF:E2:DC:44:B0:42
4. Privacy promise: nothing about the user leaves the phone without their recorded consent, and they
   see exactly what was sent. Horus review (Mdr.kt) is the one consented channel: three separate
   switches, all off by default, enforced on the phone (Mdr.maysend) and by the server. A new kind of
   data needs the consent screen and the MDR doc's data table updated, and its own switch, before the
   code. One recorded exception: the chip's certificate sent once at joining (horusict-site decision 0002). Any new network call needs a line in the PR description saying what is sent, to whom, and why.
5. No new permission without stating the Play policy that allows it.
6. User-facing text: never claim "you are protected". Say "no signs found". Every new
   string in English, Arabic (MSA) and Egyptian Arabic.
7. Read a file fully before changing it. Run the build and tools/smoke.sh expectations
   before opening a PR. Small PRs, one topic each, English titles.
8. Anything that self-updates, installs packages or runs su belongs in `app/src/direct/` only.
9. Documentation is part of the change. A PR that changes behaviour, stored data, a permission, a network call,
   a pipeline or a key updates `docs/app-architecture.md` (and, for anything beyond the app, the private docs in
   `horusict-site/docs`) and adds a line to `horusict-site/docs/ledger.md`, in the same PR. If nothing documented
   changes, the PR description says `Docs: not needed (reason)`.
