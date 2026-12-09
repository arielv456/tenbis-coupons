# Technical plan

## Goal & scope
Native Android app (Kotlin + Jetpack Compose) that pulls my 10bis supermarket vouchers (Shufersal / Victory), stores them on the phone, shows a barcode at the checkout and tracks used vs. unused. Add-on: daily reminder to use the remaining daily budget and buy one ₪15 voucher with one tap + biometric confirmation.

**In scope:** 10bis login (email + OTP) from the app · daily sync from the transactions report · active list, full-screen barcode checkout flow, "used" marking with undo · daily balance reminder + confirmed purchase · everything stored on the phone, so the cashier works offline.

**Out of scope (V1):** iOS, sharing with other users, coupon codes from external providers that arrive by email (possible later via Gmail parsing).

**Assumptions:** single user; the app talks to the private API of the 10bis website (there is no official API); 10bis "used" status lags 1–2 weeks, so my manual mark is the source of truth.

## Architecture

All 10bis communication happens on the phone, and the data stays there too: no backend, no cloud backup (Firebase was dropped on 07.12.2026). No server holds account credentials.

WorkManager triggers the client; the client writes new vouchers to the on-device store; screens read/write "used" marks — also with no signal.

**Stack:** Kotlin, Jetpack Compose, Hilt, Ktor/OkHttp, kotlinx.serialization, WorkManager, DataStore + Keystore, ZXing (Code 128). A separate pure-Kotlin module `tenbis-client` so it can later also run in a script.

Suggested modules:
```
app/                 Compose UI, navigation, DI, WorkManager workers
core/model/          Voucher, VoucherStatus, Purchase, Settings (pure Kotlin)
core/data/           voucher store (one JSON file), local session store (DataStore+Keystore)
tenbis-client/       pure Kotlin/JVM: auth, refresh, transactions, voucher details, balance, purchase
```

## Data model
One JSON file on the phone (`LocalStore`, `files/store.json`), rewritten atomically on every change. Voucher id = 10bis order id, so re-syncs don't create duplicates.

Vouchers (`orderId` → voucher)

| Field | Type | Note |
| --- | --- | --- |
| `barcode` | string | barcode number to scan |
| `vendor` | string | shufersal / victory / other |
| `amount` | number | value in ₪ (mostly 15) |
| `purchasedAt`, `expiresAt` | timestamp | sort by expiry; expiry may be missing |
| `tenbisUsed` | bool | what 10bis reports (lagging) |
| `tenbisUsedSeenAt` | timestamp | when sync first saw it used |
| `manualUsed`, `usedAt` | bool, timestamp | my mark — always wins |
| `checkedAt` | timestamp | when I answered "עדיין אצלי" on a voucher flagged as old; sync never touches it |
| `cancelled` | bool | 10bis order cancelled |
| `source` | string | tenbis / email / manual |
| `lastSeenAt` | timestamp | last time sync saw it |
| `note` | string | free text |

Derived status in the app:
- `cancelled` → **בוטל**
- `tenbisUsed` → **מומש · מאומת**, whether or not I marked it: 10bis "used" is the truth (changed 07.12.2026)
- `manualUsed` → **מומש · ממתין לתן ביס**; if `usedAt` > 21 days ago and no "keep used" → back to **פעיל** (changed 09.12.2026; was **לבדיקה**)
- `expiresAt` passed → **פג תוקף**
- else → **פעיל**
Sync never overwrites manual fields. "Keep used" sets `reviewResolvedAt`; "still mine" clears `manualUsed`.

Also in the file:
- settings — reminder time & days, last-call time (default 20:00), quiet hours, preferred vendor.
- sync runs — time, success/error, vouchers found; for spotting 10bis API changes quickly.
- balance checks — timestamp + daily balance; used to learn when the budget resets.
- purchases — purchases made by the app, idempotency key, amount, result.

The 10bis session is **not** stored in this file.

## Reminders & purchase (add-on)
Runs on the phone with WorkManager, not on a server, so the 10bis session never leaves the device.

1. Worker refreshes the session and checks the remaining daily budget.
2. If ≥ ₪15 and nothing bought today → notification "נשארו לך ₪X היום" with **לקנייה** / **לא היום**.
3. **לקנייה** opens the confirm sheet → biometric → buy → sync → result notification.
4. Last call at 20:00 (configurable) only if the first was ignored.

Purchase rule: preferred vendor, one ₪15 voucher. Safety: at most one purchase per day, idempotency key + check in `purchases`, stop if the 10bis response shape is unexpected. Purchases can't be cancelled at 10bis.

## Security & privacy
- 10bis cookies stored only on device, encrypted in DataStore with an Android Keystore key. Not in the voucher store, logs or crash reports.
- Android auto-backup excludes that file (`dataExtractionRules`). New device = new OTP.
- Biometric prompt before any purchase.
- Private repo; real cookie/fixture files never committed.
- `FLAG_SECURE` on the checkout screen (optional).

## Phases
MVP = phases 0–1: see real vouchers and redeem them at the cashier. Purchase only after reads are stable.

1. **Phase 0 — verify the API (1–2 days)**
   - [ ] Run tenbisbarcodes against my account and confirm it works — not done; the browser capture below covered the same calls
   - [ ] Capture in a signed-in browser: login, transactions report, voucher details, daily balance, voucher purchase — reads done 11.11.2026; login bodies, refresh and purchase still missing (see `10bis-api.md`)
   - [x] Save sanitized sample responses as test fixtures (read calls)
   - [x] Test a non-browser HTTP client against Cloudflare — login and read calls pass from a JVM OkHttp client (11.11.2026, `./gradlew -q --console=plain :tenbis-client:smokeTest -Pmode=login`); and from the app on the phone itself (Galaxy S24+, Android 17) on 12.11.2026
2. **Phase 1 — MVP: view & redeem**
   - [x] Storage: everything on the phone (`LocalStore`). Firebase (Auth, Firestore, Remote Config, App Check, Crashlytics) was planned, then removed on 07.12.2026: not needed for now
   - [x] Kotlin 10bis client: OTP login, refresh, transactions report, voucher details (`tenbis-client`; refresh not yet tried live)
   - [x] Sync (6 months back the first time, then 2 months) — unit-tested against a pretend 10bis; login + first sync ran from the app on my phone on 12.11.2026 and finished. It stored 56 vouchers: 19 unused (₪285, the same count and sum the 10bis site showed the day before) and 37 already used, all with a 20-digit barcode and an expiry date. The shorter follow-up sync has not been observed yet
   - [x] Screens: onboarding, home, checkout (amount → barcode sequence → summary), mark used + undo, review, voucher details, history, settings — checked on an emulator with demo data
   - [x] WorkManager nightly sync — scheduled; not yet observed running overnight
3. **Phase 2 — reminders**
   - [x] Daily balance reminder, expiry reminder, session-expired alert, last call, balance-check log — written; no notification has been seen on a device yet
4. **Phase 3 — purchase**
   - [x] Confirm sheet with biometric confirmation, one purchase a day, `purchases` log
   - [ ] The purchase itself: the call sequence is implemented and unit-tested against a pretend 10bis, but never run against the real one, so it is **switched off by default** (Settings → "קנייה מתוך האפליקציה (לא מאומת)"). Needs one real purchase captured and compared first
5. **Phase 4 — extras**
   - [x] Home-screen widget (2×1), app shortcut "לקופה", manual add by typing the barcode
   - [ ] Manual add by scanning with the camera
   - [ ] Gmail import

**How it is built (as of 11.11.2026):** modules `core/model` (pure Kotlin rules: status, checkout picker, sync merge, reminder rules), `tenbis-client` (pure Kotlin HTTP client), `app` (Android: storage, sync, workers, notifications, UI). There is no separate `core/data` module; storage lives in `app/…/data`. The session is a DataStore file in `noBackupFilesDir`, encrypted with an Android Keystore key.

**Trying it without an account:** a debug build can be started with made-up vouchers:
`adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo full` (`empty` and `reset` also exist; see `app/src/debug/…/DebugHooks.kt`).

## Risks
| Risk | Mitigation |
| --- | --- |
| 10bis changes the API (already happened with RefreshToken) | URLs in one place (`TenbisEndpoints`, fixed by a rebuild), alert on failing sync, existing data stays available |
| Terms of use prohibit automated retrieval ([terms](http://www.10bis.co.il/g10/info.aspx?page=terms_of_use)) | personal use only, one sync a day, no distribution |
| "Used" status updates 1–2 weeks late | manual mark wins until 10bis says used; back to active if 10bis never confirms in 3 weeks |
| Duplicate or wrong purchase | biometric confirm for every purchase, one per day, log |
| Android kills the worker (battery saver) | ask for battery-optimization exemption, or move to a Cloud Function later |
| Shufersal/Victory leave 10bis (has happened) | flexible `vendor` field; already-bought vouchers stay listed |
