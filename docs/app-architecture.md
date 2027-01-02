# Horus Shield app: architecture and developer guide

> **بالعربي:** ده دليل كود التطبيق لأي مطوّر جديد: الأجزاء، وإزاي الفحص بيمشي، والشغل اللي بيحصل في الخلفية، والبيانات اللي بتتخزن على الموبايل، وكل اتصال بالإنترنت بيعمله التطبيق وبيبعت فيه إيه، والصلاحيات وسببها، والشاشات، والاختبارات، وخطوات إضافة ميزة. التصميم العام للنظام كله (السيرفر والاستوديو والحماية) في توثيق خاص في مستودع الموقع، وبيتدّي للمطوّر لما ينضم.

Scope: the Android app in this repository. The system-wide design (servers, Horus Studio, security, operations)
is in the private documentation in `Horus-ICT/horusict-site/docs`, given to developers who join the project.
Working rules for every change are in [CLAUDE.md](../CLAUDE.md); read them first.

## 1. At a glance

| | |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose (Material 3), single activity |
| Android | minSdk 26 (Android 8), target SDK 35, compile SDK 37.1 |
| Libraries | AndroidX (Compose, Activity, Core), Kotlin coroutines, WorkManager. **No third-party SDKs**: no analytics, no ads, no crash reporter |
| Design rules | Scans run on the phone; read-only (fix buttons open system settings); every string in English, Arabic (MSA) and Egyptian Arabic; never "you are protected", say "no signs found" |
| Builds | Flavour dimension `dist`: `direct` (GitHub APK, self-update, optional root tools) and `play` (Google Play, neither) |
| Versioning | `versionCode` = CI run number, `versionName` = `1.0.<run>` |

## 2. Runtime architecture

```mermaid
flowchart TB
  subgraph UI["UI (Compose, package ui)"]
    main["MainActivity: one screen at a time from App.screen"]
    screens["Screens, ResultScreens, LinkScreen, Guard, Radar, AskHorus, Settings, Review, Legal"]
  end
  subgraph State["State"]
    app["App (AppState.kt): screen, last scan, flags"]
    prefs[("Prefs: private SharedPreferences")]
  end
  subgraph Engine["Scan engine"]
    col["Collector: reads the phone"] --> deep["DeepScan: hashes, autostart, hidden apps"]
    deep --> an["Analyzer: findings and score"]
    attest["Attest + DeviceTruth: security chip, patch level"] --> an
    an --> ver["Verdict: compromised, suspicious, exposed, clear"]
  end
  subgraph Checks["On-demand checks"]
    url["UrlCheck: links"]
    msg["MsgCheck: shared messages"]
    trk["Trackers: Bluetooth radar"]
    rep["RepairCheck, ScamReports, Canary"]
  end
  subgraph Background["Background"]
    work["WorkManager: ScanWorker, IntelWorker, UpdateWorker"]
    svc["Services: GuardService, NetWatchService, GuardBoot"]
  end
  intel[("Intel: signed pack + Control file")]
  main --> screens --> app
  app --> Engine
  Engine --> intel
  Checks --> intel
  work --> Engine
  work --> intel
  svc --> app
  app --> prefs
```

## 3. Source map

All under `app/src/main/java/com/horusict/shield/` unless noted.

| Area | Files | Responsibility |
| --- | --- | --- |
| Entry and state | `MainActivity.kt`, `AppState.kt` (`App`, `Screen`), `Model.kt` (`L` strings, data classes), `History.kt` | Navigation, last scan, language, the last 10 scans |
| Scan engine | `Collector.kt`, `DeepScan.kt`, `Analyzer.kt`, `Verdict.kt`, `Timeline.kt` | Read the phone (no root), deep checks, findings and score, the one-line verdict, the story of what happened |
| Device truth | `Attest.kt`, `DeviceTruth.kt`, `RootScan.kt` | Key attestation from the security chip, exploited flaws not patched, root detection |
| Threat intel | `Intel.kt`, `IntelWork.kt`, `Control.kt`, `assets/intel-snapshot.json` | Download and verify the signed pack, Bloom filter lookups, the signed control file |
| Egyptian specifics | `EgApps.kt`, `RepairCheck.kt` | Fake bank and wallet apps; before and after a repair shop |
| Link and message checks | `UrlCheck.kt`, `LinkEval.kt` (debug), `MsgCheck.kt`, `QrCheck.kt` | Link check without opening the page; scam signs in a shared SMS or WhatsApp message, including a lure (prize, parcel, account stop) that sends you to a site that is not official or well known. Also the WhatsApp pairing trick (type this code into WhatsApp, link a device: `pairing`, danger) and its lure ("I found your photo" with a link: `photolure`). Also: a prize to collect by calling a mobile number (`callprize`), easy daily income from home or without experience (`easyjob`), a "relative with a new number" asking for money (`money`), "money was taken, if it was not you go here" and an unpaid fine with a link that is not official (`lurelink`). The message card is always shown for a shared message. A weak "hint" (never counted in the verdict, shown last) when a page that asks for a password, card or code on a site that is not well known sends none of HSTS, framing control and a Content-Security-Policy; read from the HEAD answer the check already makes |
| QR check | `QrCheck.kt`, `App.checkQr`, `QrCard` in `ui/LinkScreen.kt` | Reads a QR code from a picture on the phone (ZXing core, Apache-2.0). The person picks the picture with the system photo picker (no permission) or shares it to Horus Shield (`SEND` `image/*`). Only http(s) or a plain web address counts as a link; `javascript:`, `intent:`, `market:`, `upi:` and other schemes are shown, never opened. A picked picture runs the link check at once; a shared one only fills the field. Words go to the message check; Wi-Fi codes warn when the network is open |
| App check before installing | `ApkCheck.kt` (rules), `App.checkApk` (reading), `ui/ApkScreen.kt` | An APK file picked (system file picker), opened with or shared to Horus Shield (`VIEW`/`SEND` `application/vnd.android.package-archive`) is copied to the cache (at most 300 MB), read with `getPackageArchiveInfo` without installing, judged, and the copy deleted. Danger: file SHA-256 in the malware list, stalkerware package or certificate, an official Egyptian bank or wallet package with the wrong signer, a name imitating one, a known WhatsApp mod. Suspicious: Accessibility with SMS or overlay or installing apps, notification access with SMS, device admin, a non-official app named WhatsApp, Accessibility with screen capture (remote control). `ApkFile.kt` also reads how the file is built, without running any of it: hidden code (half or more of the manifest's classes are in no DEX file, which is what any packer leaves), a complete app carried inside, and archive headers altered so that tools fail. Hidden code or a carried app is only a note unless the app also asks for dangerous access; altered headers are always suspicious. What cannot be read is never a sign. Nothing is sent |
| Horus Guard | `Guard.kt` (service), `GuardRules.kt` (pure rules), `ui/Guard.kt` | Camera, microphone and risky-access alerts while the phone is not in use. The Live protection header counts only watches whose warnings can reach the person (`Live.kt`) |
| I was scammed | `Rescue.kt`, `ui/ScammedScreen.kt` (`SCAMMED`, from Home) | The person says what happened and gets only the steps that apply, in order, and can write a note for the bank and the report. The note is held in memory only (`ScamNote`): it survives a visit to the report or accounts page and goes when the app closes, on "Clear what I wrote" or on Quick exit. It is never stored and leaves only through the share sheet. The only number given is 108; the bank's is on the person's card |
| End of support | `Support.kt` | `android-eol` (HIGH, counts as "exposed", never as an attack): an Android version missing from Google's monthly bulletin and no patch in 120 days. Replaces the "update your phone" finding there. `OLDEST_SDK` must be checked when a new Android comes out |
| Account review | `Accounts.kt`, `ui/AccountsScreen.kt` (`ACCOUNTS`) | The person opens WhatsApp linked devices, Google devices, location sharing, connected apps, call forwarding, Telegram and Facebook sessions, and answers. Horus reads none of them and keeps only the date of each answer. `UpdateWorker` posts one reminder a month, only after a first review (`horus_reminders` channel) |
| Monitoring apps | `WatchRules.kt` | For apps on no list. `monitoring-tool:` the app carries Google Play's `isMonitoringTool` flag (HIGH; MED only when it says company management and came from a store, since any app can write that; a blank flag declares nothing). `watch-pattern:` five kinds of private access for an app with no icon, six for one from outside a store. `daily-upload:` 2 MB or more on six of the last seven days, under 50 MB in all, by a hidden or outside-store app that reaches private data (deep scan, Usage access). Store apps with an icon are never judged by the last two |
| Install tree | `InstallTree.kt` | `dropped-by:` an app whose install was started by another app the person installed (`initiatingPackageName`, which later changes cannot alter): HIGH when that app is itself from outside a store, MED from a store. Not flagged: stores, chosen installers (F-Droid, Aurora...), the phone's own installer, system transfer apps, adb (has its own finding) |
| Services and Home | `ToolsScreen`, `HelpMeScreen`, `HomeScreen` in `ui/Screens.kt`; `Sent.kt`; `ui/LinkScreen.kt` | Services has four rows: send something to Horus, I need help, trackers, before and after repair. "Send" is one field: `Sent.kind` tells a link from a message and checks one or both (a message is read on the phone; a link is looked up only after the person taps Check), with a QR picture and an app file under it. `Sent.quiet` decides when "no scam signs" may be said: only about a real message, never about a link, a bare number or a stray word. Without internet the link result says the check is incomplete (`reach = "offline"`) instead of blaming the site. "I need help" (`HELPME`) lists: someone is watching me, I was scammed, report a scam, ask Horus. Bank apps, WhatsApp, accounts, the map of eyes and earlier scans open from the report. Studio's home order has no effect from this version; its on/off switches still do |
| The report | `Questions.kt`, `ResultScreen` and `QuestionScreen` in `ui/ResultScreens.kt` | Verdict, the one step to start with, then three questions (`SPY`, `MONEY`, `DOORS`) with a short answer. Every finding belongs to one question; opening it shows those findings with their fixes and the facts behind them (exposure and map of eyes; bank apps, WhatsApp and accounts; doors and settings). "All steps in order" keeps the full list. Findings one step closes are one row and one door (`Questions.causes`). A step shows two lines, the rest under "Details"; signs of compromise open in full. The report is kept on the phone (`LastReport.kt`, one private file, in the language it was written in) until the next scan, "Delete the report" or Quick exit; after a day it says it is old. Nothing found is worded "no signs", never "safe" |
| Keys used for malware | `SignerId.kt`, `Analyzer.kt` (`malware-signer:`), `ApkCheck.kt` | The pack's `malware_certs`: keys that signed at least two files of one known Android malware family, written `serial\|from\|to`. An app from outside a store signed with one is HIGH, and "Check an app" says suspicious, although the file itself is on no list. Not more than that: the first real list held ready-made keys of two developer tools, so a key points at an app without proving it. Android's public keys and debug keys are left out in the pack and on the phone. Compared on the phone, nothing sent |
| Doors | `Doors.kt`, the question "Where could a stranger get in?" in the report | Inside the ordinary scan, no screen of its own. Apps that open what strangers send (SMS app, chats, mail, WebView, browser, and the system for pictures and sound). A version older than the pack's `app_floors` (by versionCode, or by the version's name with `minName`; WebView only when it is the one in use) is a finding (`app-flaw:`; `app-flaw-used:` when the flaw is used in attacks, which makes the verdict "exposed"). Three or more Play-updated apps with no update for 45 days is one finding, `updates-stalled`. One old app alone is a line, never a finding. Read on the phone, nothing sent |
| Map of eyes | `Eyes.kt`, `ui/EyesScreen.kt` (`EYES`) | For screen, typing, messages, notifications, photos, microphone, camera, location, contacts and the network: which installed apps can see it now, outside-store ones first. The only list of this kind: the report shows its counts and opens it. System apps are left out. An outside-store keyboard is a finding: `keyboard:` HIGH when it is the one in use, MED when only switched on. "Declares itself a disability tool" (`isAccessibilityTool`) is shown, never trusted to lower a finding |
| Loan apps | `LoanRules.kt` | Apps whose name or package says loan and that reach, or ask for, what Google Play's Financial Services policy bans loan apps from (contacts, photos, storage, exact location, phone numbers), plus messages and the call log: `loan-data:` HIGH from outside a store once allowed, MED from a store, LOW when only asked for. Also a warning in the app-file check. Never says an app is unlicensed: no public list to check against was found (2026-12-22) |
| Card relay (NFC) | `NfcRules.kt`, `Collector.paymentServices` | Outside-store apps with internet access that declare a contactless payment service (HCE, category "payment"): `nfc-relay:` (HIGH; CRIT when it is the phone's default payment app), or that only ask for NFC: `nfc-reader:` (MED, not a sign of attack by itself). Store apps are never judged by this |
| Repair witness | `RepairWatch.kt`, `WitnessSection` in `ui/Guard.kt` | On the "Before and after repair" screen: which apps were opened between saving the state and the time the person says they got the phone back, from Android's usage log (`UsageEvents`, Usage access). Apps holding private data come first. Read on request, never stored or sent. It says "opened", never "copied", and says so when the log has a gap (how long each maker keeps it is not measured yet) |
| Horus Pause | `ChainRules.kt` (pure rules), `GuardService.appWatch` | Part of Guard (`guardPause`, on by default, needs Usage access). Warns when an Egyptian bank or wallet app is opened during a call (normal or internet call, from `AudioManager.mode`), when a remote-control app is opened during a call, and when the bank app is opened within 30 minutes of an outside-store app getting Accessibility or notification access. While the screen is on it checks the call state every 5 seconds; it reads which app is in front only during a call or in that half hour. It never knows who is calling and never sends these events, Horus review included (`MdrTest`). "I know the caller" silences the call warnings until the call ends, not the third one. Its warnings are always worded, even with "Details in alerts" off |
| Notifications | `AlertRules.kt` (pure wording), `Guard.alert`, `AutoScan.notify`, `UpdateCheck.alertOnce` | Every alert is a phone notification with one short line; a tap on a Guard, network or bait alert opens that event at the top of `TIMELINE` (extra `horus_open_alert`, the event's time; it only opens a screen). "Details in alerts" off (`guardDetail`) makes all of them neutral. A scan that finds signs of someone watching the phone (`News.WATCHED`) is always neutral, so the notification does not warn whoever planted the spyware. The lock screen shows only "Horus Shield". The same kind of event from the same app replaces its older notification |
| Network watch | `NetWatch.kt`, `Dns.kt` | Local VPN carrying only DNS questions, matched against C2 domains. Optional blocking (`netBlock`, off by default): a matched name is answered NXDOMAIN on the phone (`Dns.blocked`) and the question is not forwarded; the alert still fires. Genuine bank and wallet apps (`EgApps.genuine`: official package, matching certificate, from a store or preinstalled) are left outside the VPN with `addDisallowedApplication`, because some payment apps refuse to work while a VPN is on; fakes and copies from outside a store stay watched. The list is fixed when the VPN opens, so it is reopened when such an app is installed. An app that looks for a VPN on the whole phone can still see it |
| Bait file | `Canary.kt` | Optional file with a random link token; tells the person if someone opened it |
| Trackers | `Trackers.kt`, `MyTrackers.kt`, `ui/Radar.kt` | Find AirTag, SmartTag, Tile and other trackers nearby (listen only). `MyTrackers.kt` tells the person's own from an unfamiliar one: what they say they carry, "this one is mine" for one device, and where it was heard (`WITH_YOU`, `STAYED`). Being with the person all the time never makes a tracker trusted by itself, because a planted one does the same; only the person's answer does. The answer holds for the present Bluetooth address: a day, or until removed for a Tile. `OwnCheck.kt` helps the person be sure: hold one thing to the phone, leave it, walk away, and see whether the signal stays behind. `TrackerWatch.kt` is the optional automatic watch |
| Reports | `ScamReports.kt` | Kept on the phone; sent only when the person taps Send |
| Horus review | `Mdr.kt`, `ui/Review.kt` | Opt-in managed monitoring: consent, sending, "what was sent", advice. The consent screen opens with every switch off (`Mdr.START`); joining needs no invite code |
| Studio content | `Studio.kt`, `assets/studio/*.json`, `assets/askhorus.json` | Texts, features, helplines, Ask Horus edited from Horus Studio |
| Updates | `UpdateCheck.kt`, `app/src/direct/.../Updater.kt` | Version check and Studio alerts (both builds); install (direct only) |
| Root tools | `app/src/direct/.../Su.kt` | Optional, direct build only; the Play build has stubs that never run `su` |
| UI | `ui/Components.kt`, `ui/Wording.kt`, `ui/Screens.kt`, `ui/ResultScreens.kt`, `ui/LinkScreen.kt`, `ui/Settings.kt`, `ui/AskHorus.kt`, `ui/Cleanup.kt`, `ui/Legal.kt`, `ui/Welcome.kt` | Screens and shared building blocks |

## 4. The scan

1. `App.startScan()` (button) or `ScanWorker` (automatic) calls `Collector` on `Dispatchers.IO`.
2. `Collector` reads settings, installed apps with their install source, permissions, accessibility services,
   device admins, notification listeners, and the security patch level. Nothing is changed.
3. `DeepScan` hashes the APK of every app from outside a store (and hidden apps) and compares with known-malware
   hashes in the signed intel; finds apps that start themselves.
4. `Attest` asks the security chip for a key attestation; `DeviceTruth` turns it, plus the exploited-flaw list in
   the pack, into findings.
5. `Analyzer.analyze(data, intel)` produces findings (each with a severity, a reason and a fix) and a score;
   `Verdict` decides the headline from evidence only.
6. The result is shown, stored in `History`, and, only if the person joined Horus review and allowed the scan
   summary, `Mdr.afterScan` sends the summary.

## 5. Background work

| What | Kind | When | Notes |
| --- | --- | --- | --- |
| `ScanWorker` (`AutoScan.kt`) | WorkManager periodic | Every N hours if the person switched it on | Notifies only when something new and important appears |
| `IntelWorker` (`IntelWork.kt`) | WorkManager periodic | Every 24 hours (Wi-Fi), every 3 days on mobile data | Downloads only the signed pack |
| `UpdateWorker` (`UpdateCheck.kt`) | WorkManager periodic | About every 12 hours | Version check, urgent alert, control file, bait-link check, Horus review sync |
| `GuardService` | Foreground service (`specialUse`) | While Horus Guard is on | Quiet persistent notification; restarted after boot by `GuardBoot` |
| `TrackerWatchService` (`TrackerWatch.kt`) | Foreground service (`location`) | While the automatic tracker watch is on (off by default) | Listens 30 s every 10 min on the move, 20 min otherwise (alarm). Started only with the app on screen, so no background-location permission; after a reboot a notification says it waits until the app is opened. Warns after 3 hearings, 30 min and 400 m |
| `NetWatchService` | `VpnService` | While network watch is on | Only a fake DNS server's address is routed into it |

## 6. Data on the phone

Everything is in the app's private storage (`Prefs`, SharedPreferences). Main keys:

| Group | Keys |
| --- | --- |
| Settings | `welcomed` (the first-start screen was passed), `lang`, `theme`, `autoHours`, `guardOn`, `netWatch`, `netBlock`, `rootMode`, `rootUndo` |
| Scans | `snapshot`, `lastScanAt`, `lastScore`, `lastVerdict`, `lastAutoScan`, `history`; the last report itself is the file `last-report.json` (`LastReport.kt`), deleted on request or on Quick exit |
| Intel and control | `intelChecked`, `controlChecked`, `controlJson`, `controlSig`, `rolloutBucket`, `egPins` |
| Guard | `guardLog`, `guardDetail`, `guardPause` |
| Account review | `acctDone` (the date of each answer), `acctRemind`, `acctReminded` |
| Bait file | `canaryToken`, `canaryUri`, `canaryChecked`, `canaryOpened`, `canaryCountry` |
| Updates and alerts | `updateChecked`, `notifiedUpdate`, `alertCache`, `alertChecked`, `alertDismissed`, `alertNotified`, `openToken` |
| Horus review | `mdrId`, `mdrToken`, `mdrConsent`, `mdrLog` (last 50 sends, joining included), `mdrQueue`, `mdrInbox`, `mdrAudit`, `mdrSeenMsg`, `mdrTester` |
| Trackers | `trackerPlaces`, `trackerSearches` (rough places, about 100 m, of each tracker heard and each search; 24 hours), `trackerDays` (days on which each type moved with the person; 14 days), `trackerAlerts` (2 days), `trackerWatch`, `myTrackers` (what the person says they carry), `myTrackerMarks` (Bluetooth addresses they said are theirs) |
| Other | `waDone` |

## 7. Every network call

The privacy rule: nothing about the person leaves the phone without their recorded consent. A new call needs a
line in its pull request: what is sent, to whom, why.

| Call | When | Sends | Code |
| --- | --- | --- | --- |
| `github.com/Horus-ICT/horus-intel/releases/download/intel/...` | `IntelWorker`, `Control` | Nothing about the person | `Intel.kt`, `Control.kt` |
| `github.com/Horus-ICT/horus-mobile-releases/.../version.json`, `HorusShield.apk` | `UpdateWorker` (APK: direct build, person's choice) | Nothing about the person | `UpdateCheck.kt`, `Updater.kt` |
| `horusict.com/alert.json` | `UpdateWorker` | Nothing | `UpdateCheck.kt` |
| `horusict.com/api/canary/<token>` | If the bait file is on | The random token | `Canary.kt` |
| `horusict.com/api/report` | Only when the person taps Send | The reported link or number, channel, app version, language | `ScamReports.kt` |
| The checked link's own server, `rdap.org/domain/...` | When the person checks a link | Header-only requests to the link; the domain name to RDAP | `UrlCheck.kt` |
| `horusict.com/api/mdr/*` | Only after joining Horus review, only the types switched on | See `Mdr.kt` and the consent screen. Joining (once): `challenge`, then `enroll` with the chip's certificate chain for that challenge (key attestation, no ID attestation; decision 0002) | `Mdr.kt`, `Attest.chainFor` |

## 8. Permissions and why

| Permission | Why | Play policy note |
| --- | --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Intel, updates, link check, Wi-Fi vs mobile data | Normal |
| `QUERY_ALL_PACKAGES` | A security scanner must see every installed app | Allowed for antivirus / device security apps; declared in Play Console |
| `PACKAGE_USAGE_STATS` | Which apps started background services (Guard), data used at night, which app is in front during a call (Horus Pause) | Special access the person grants in Settings |
| (none for the QR and app checks) | Pictures come from the system photo picker or a share, which grant access to that one picture | No camera or storage permission |
| `REQUEST_DELETE_PACKAGES` | "Uninstall" fix opens the system uninstall dialog | Person confirms each time |
| `POST_NOTIFICATIONS` | Alerts | Runtime permission, offered on the first start with its reason and again when Guard or the automatic scan is switched on |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Horus Guard service | `specialUse` needs a Play declaration (open item) |
| `FOREGROUND_SERVICE_LOCATION`, `WAKE_LOCK` | Automatic tracker watch | Type `location` needs a Play declaration with a video (open item): user-initiated, shown in a notification, switched off at any time. `ACCESS_BACKGROUND_LOCATION` is not requested |
| `RECEIVE_BOOT_COMPLETED` | Restart Guard after a reboot | Normal |
| `BLUETOOTH_SCAN` (+ legacy `BLUETOOTH`, `BLUETOOTH_ADMIN` up to Android 11), `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Tracker radar; Android requires location for Bluetooth scans on older versions | Location is never sent; a rough place (about 100 m) of each tracker and search stays on the phone for 24 hours |
| `REQUEST_INSTALL_PACKAGES` + FileProvider | Self-update | **Direct build only** (`app/src/direct/AndroidManifest.xml`); `tools/check-flavours.sh` fails CI if the Play build gains them |
| VPN (`BIND_VPN_SERVICE` on the service) | Network watch, and its optional blocking of known control servers | VpnService declaration needed for Play (open item); blocking malicious domains on the device is a security use the policy names |

## 9. Screens and navigation

`App.screen` (enum `Screen`) decides what `MainActivity` shows; back goes to a fixed parent. Bottom tabs
(`Tab`): Security, Tools, Settings.

`HOME`, `SCANNING`, `RESULT`, `QUESTION` (one question of the report), `TIMELINE`, `LINK` (link and message check), `TOOLS`, `REPORTS`, `SCAMREPORT`,
`BANKAPPS`, `REPAIR`, `WHATSAPP`, `TRACKERS`, `HELP` (someone is watching me: safety plan), `ASK` (Ask Horus),
`SETTINGS`, `REVIEW` (Horus review), `ABOUT`, `LEGAL`, `APK` (check an app before installing), `EYES` (map of eyes), `ACCOUNTS` (monthly account review), `SCAMMED` (first hour after a scam), `HELPME` (I need help).

First start (`ui/Welcome.kt`): until `welcomed` is saved, `HOME` shows the welcome screen instead. It offers the
three languages (Egyptian Arabic is chosen first when the phone's language is Arabic) and says in three lines what the
app does, that nothing leaves the phone without consent and that it changes nothing on its own. Next opens the
permissions (`Perms.kt`): everything Horus Shield can ask Android for, each with its reason, none ticked. The person ticks
what he agrees to (or "Select all") and taps Agree; Android then confirms them one after the other, its dialogs first
(notifications, nearby devices and location, VPN, default browser) and its settings pages last (usage access, installing
updates in the direct build). Android does not let any app approve itself, so these confirmations cannot be skipped.
"Not now" opens the app, and each service still asks for its own when opened. Network watch is not offered while the
person's own VPN is on. Sharing with Horus review is not a permission and is not on this screen. If something is watching
(Guard, network watch or the automatic scan) and notifications are blocked, Home shows a card to allow them. People who used
the app before (a saved language or a past scan) skip it. The smoke test takes `1-welcome` and `1b-permissions`, allows notifications and checks
`welcome shown` / `welcome done` in the log.

## 10. Texts and languages

`L.t(msa, eg, en)` returns the text for the chosen language (`L.lang`: `en`, `ar` for MSA, `eg` for Egyptian).
Horus Studio can override any text by its English key through `assets/studio/texts.json`. Every new string needs
all three languages.

## 11. Remote content and control

- `assets/studio/features.json`: services on or off, home tile order. `Studio.on(x)` is on unless switched off.
  Horus review is shipped with `"review": false`, so it stays hidden until that is changed.
- `assets/studio/texts.json`, `helplines.json`, `askhorus.json`: edited in Studio, shipped with the next update.
- Signed `control.json` (read every 30 minutes at most): switch a feature off, set a minimum version, staged
  rollout. Ignored unless the signature is good.

## 12. Tests

| Kind | Where | Run |
| --- | --- | --- |
| Unit tests | `app/src/test` (and `app/src/testDirect` for `UpdaterTest`) | `gradle testDirectDebugUnitTest` |
| Emulator journey | `tools/smoke.sh` (API 34): the direct debug APK, then the release APK is opened, given a message and 600 random touches before it can be published | CI on every pull request and push |
| Code security scan | `tools/code_scan.py` + `tools/code-scan-known.json`, `.github/workflows/code-scan.yml`: mobsfscan (LGPL-3.0, a tool we run, not code we ship) over `app/src`; a finding that is not in the known list with a reason fails | PRs touching `app/src`, and weekly |
| Covered touches | `OverlayGuardTest`: `OverlayGuard` refuses a touch through another app's window on the screens that send data (Horus review, scam report); the other screens keep working under a blue-light filter | Unit tests |
| Link check accuracy | `tools/link_eval.py`, `.github/workflows/link-eval.yml` | Daily and on PRs touching the link check |
| QR check | `QrCheckTest`: codes drawn and read back (also inverted), real payload formats; other schemes must never count as links. Smoke: `qr checks=4/4`, a PNG read end to end (`qr LINK`, shot `44-qr-eg`) | Unit tests, CI |
| App check | `ApkFileTest` (hidden code, app inside app, altered headers; hostile files never crash or accuse), `ApkCheckTest` (danger and suspicious cases must stay so; an ordinary app has no signs). Smoke: the test apps' own APKs are read end to end (`apk danger com.example.fakepay brand=InstaPay`, `apk danger com.gbwhatsapp`, a harmless app built like a dropper, shots `45-apk-eg` and `47-apk-packed-eg`) | Unit tests, CI |
| Own trackers | `MyTrackersTest`: a device that moves with the person is never trusted without their answer, even when they own that kind; the "away from its owner" bits follow the IETF DULT and Google Find Hub specifications | Unit tests, smoke |
| Tracker watch and own-device check | `TrackerWatchTest` (warning thresholds from AirGuard, arXiv 2202.11813; never for a tracker beside its owner or one the person confirmed), `OwnCheckTest`. Smoke starts and stops the service. Real trackers need a test by hand | Unit tests, smoke |
| Doors | `DoorsTest`: the Google Messages build broken in the December 2026 write-up is found and the fixed ones are not; a phone that updates itself gets no finding | Unit tests |
| First-start permissions | `PermsTest`: only what was ticked is asked for, the Play build never offers installing updates, the person's own VPN is left alone. Smoke: the release build is opened, everything is ticked, and Android's own records are read to confirm each one | Unit tests, smoke |
| Keys malware is signed with | `SignerIdTest` (Android's real public test key must be written exactly as the pack writes it; a new file with such a key is suspicious; store apps, debug keys and broken lines never match), `DoorsTest` for floors by version name | Unit tests |
| Bank apps outside network watch | `NetWatchBanksTest`: only a genuine bank or wallet app goes around the VPN; a copy from a file, over USB, by a dropper or with another certificate never does. Smoke: a fake InstaPay stays inside, and Android's own VPN record shows the app left out when it is treated as genuine | Unit tests, smoke |
| Send something to Horus | `SentTest`: a link alone, a message alone, and a message with a link are told apart | Unit tests, smoke |
| "A well-known site" | `TrustedLinkTest`: never said about a site on a phishing list, a copied brand name (roblox.ly) or a page anyone can publish | Unit tests, `link-eval` |
| Honest wording | `SentTest` (a link, a number or a stray word never gets "no scam signs"), `LiveTest` (a watch whose warnings are blocked is not counted as working), `OfflineLinkTest`, `CodesTest` (dial codes read left to right in Arabic) | Unit tests |
| Ask Horus | `AskSearchTest`: real questions in Egyptian, Arabic and English find their topic, unrelated ones find nothing, and the guide never says "protected" | Unit tests |
| Kept report | `LastReportTest`: comes back exactly as it was or not at all | Unit tests |
| Robot user | `tools/user_audit.py`, `.github/workflows/user-audit.yml`: drives the published release APK in Egyptian Arabic, presses every button of every page and writes what each did, and checks what a person would notice (false comfort, a lost note, a lost report). It never presses what sends or deletes. Results: pre-release `user-audit-N` | By hand, and on PRs touching the tool |
| Report questions | `QuestionsTest`: reads every finding key from the source and fails when one has no question, so no finding can drop out of the report. Smoke opens all three | Unit tests, smoke |
| Message check accuracy | `MsgCheckTest` against the outside ASLC-448 set, plus real-format SMS (`sms_formats.tsv`: real bank, wallet, telecom and shop messages must never be flagged) | Unit tests |
| Flavour guard | `tools/check-flavours.sh`, `tools/check-urls.sh` | CI |
| Health check | `tools/health.py`, `.github/workflows/guard.yml`: website up, `horusict.com/download` goes to the download page `/get/` on horusict.com (or straight to the APK) and that page opens, the published APK exists, users have the approved version, Studio alert and sign-in, and the threat pack judged on its own counters (`tools/judge_intel.py`: a pack that lost a source is red even when its build was green). The site's security headers are checked as visitors get them (`tools/judge_headers.py`). Red opens an issue assigned to the owner. Reads public pages and the repo's own API only; nothing about users | Hourly and after every build |

Unit test files: `AttestTest`, `CanaryTest`, `CleartextGuardTest`, `ControlTest`, `DeviceTruthTest`, `DnsTest`,
`GuardRulesTest`, `IntelSignatureTest`, `MdrTest`, `MsgCheckTest`, `MyTrackersTest`, `OwnCheckTest`, `TrackerWatchTest`, `PhonePackTest`, `QrCheckTest`, `ApkCheckTest`, `ApkFileTest`, `PopularFileTest`,
`TimelineTest`, `UpdatePolicyTest`, `UrlCheckTest`, `VerdictTest`, `UpdaterTest`, plus `ui/` tests.
A change to a security check must add or update a test that fails if the check is weakened.

## 13. Build and release

- Pull request: build both flavours, unit tests, emulator smoke test, screenshots in release `preview-pr-N`.
- Dependabot opens at most one grouped pull request a week for the build actions and one for the libraries. Kotlin,
  Gradle and the Android plugin are left out because they only work in matching versions: raise them together by hand.
  Actions are pinned to a commit. The Gradle action uses `cache-provider: basic` (open source); its default cache is closed code.
- Merge to `main` (owner only): sign with the official key, check the signer SHA-256, publish the APK and
  `version.json` to `horus-mobile-releases`; the Play bundle is kept as the `play-aab` artifact.
- A change to documentation only (`docs/**`, any `*.md`) or to the dev environment (`.devcontainer/**`) does not build
  or publish: `build.yml` ignores those paths.
- Ready-made environment: open the repository in GitHub Codespaces (Code > Codespaces > Create) or in VS Code Dev
  Containers. `.devcontainer/` installs JDK 17, Gradle 9.6.0 and Android SDK 37.1 (pinned download, SHA-256 checked),
  then `gradle testDirectDebugUnitTest` and `gradle assembleDirectDebug` work as in CI. It holds no keys: release
  builds happen only in CI. The emulator test still runs in CI (Codespaces has no hardware acceleration).
- Never push to `main`. Never touch the release keystore, the intel key or Actions secrets.

## 14. Adding a feature: checklist

1. Answer the four questions in `CLAUDE.md` ("deeper, not bigger") before writing code.
2. Pure logic in a function with no Android calls, so a unit test can cover every branch (like `GuardRules`,
   `Verdict`, `DeviceTruth`, `Mdr.summary`).
3. Every string in three languages; no "you are protected".
4. A new permission: state the Play policy that allows it. A new network call: what, to whom, why.
5. Anything that self-updates, installs or runs `su` goes in `app/src/direct` only.
6. Hide it behind `features.json` if it should be switched on from Studio.
7. Update this guide and add a line to the ledger in the private documentation, in the same pull request.
