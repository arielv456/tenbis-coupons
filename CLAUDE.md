# CLAUDE.md — Tenbis Coupons (השוברים שלי)

Personal Android app for viewing my active 10bis (תן ביס) supermarket vouchers and paying with them quickly at the store checkout. Single user (me). Open source under the MIT license (see `LICENSE`, `README.md`); not affiliated with 10bis.

## Read first
1. `README.md` — what the app does and how to use it. **The public description of behavior.**
2. `AGENTS.md` — working rules learned on this codebase (devices, sync, purchases, strings, Compose). **Follow them.**
3. The rules below ("Key product rules", "UI conventions").

The maintainer also keeps detailed notes in `docs/*.md` (product spec in Hebrew, technical plan, 10bis API notes, design system). They are git-ignored and not in the public repo. If they exist in your checkout, read them too; `docs/product-spec.md` then decides behavior.

## Core purpose (do not drift)
**Main goal: see which vouchers are active, and pay with them conveniently in the store.**
- Priority 1: checkout — from app open to a barcode on screen in ≤ 2 taps; each next barcode = 1 tap.
- Priority 2: an accurate list of active vouchers (balance always right, nothing expires unused).
- Priority 3 (add-on, later phase): daily reminder + buying one ₪15 voucher with explicit confirmation.
When features conflict, priorities 1–2 win.

## Key product rules
- Most vouchers are **₪15**. A ₪180 purchase = 12 barcodes. Lists are grouped by vendor + amount ("שופרסל ₪15 × 14").
- **Never suggest a voucher larger than the remaining purchase amount.** Combination ≤ purchase; the rest is paid by card.
- Checkout picks vouchers closest to expiry first.
- **10bis "used" is the truth; until then, my "used" mark is.** 10bis's used-status lags 1–2 weeks, so my mark counts until 10bis catches up. Once 10bis says a voucher was used, it is used (confirmed), even if I never marked it or once answered "still mine". Sync never overwrites manual marks; the rule lives in the derived status.
- Voucher states: active → used·pending-10bis → used·confirmed; active → used·confirmed (10bis says used); active → expired; marked used but 10bis silent for 3 weeks → back to active by itself (a mistaken tap; the voucher screen offers "keep used", changed 09.12.2026). Also "cancelled" if the 10bis order was cancelled.
- Every "used" mark of mine is undoable until 10bis confirms it.
- **No purchase without my biometric confirmation.** No auto-buy, ever. Purchases cannot be cancelled at 10bis → confirm screen states that, idempotency key + one purchase per day max.
- I buy one voucher at a time, at most once a day, not every day. "Not today" = silence until tomorrow.
- Daily budget resets at night (exact time unknown). Last reminder default 20:00. Log every balance check with timestamp to learn the reset time.
- Works offline at the cashier: everything is stored on the phone; only the 10bis sync needs a network.
- When 10bis breaks (session expired / API changed): show last successful sync time; stored vouchers and checkout keep working.

## Stack
- Kotlin, Jetpack Compose (Material 3, custom theme), **Android only** (no KMP/iOS).
- Hilt, Ktor or OkHttp + kotlinx.serialization, WorkManager, DataStore + Android Keystore, ZXing (Code 128) for barcodes.
- No backend and no Firebase (removed 07.12.2026): vouchers, marks and settings live in one JSON file on the phone (`LocalStore`).
- Separate pure-Kotlin module `tenbis-client` (no Android deps) so it can be tested on JVM and later reused.

## Architecture in one paragraph
All 10bis traffic goes from the phone. The 10bis session (cookies) is stored **only on device**, encrypted (DataStore + Keystore), excluded from backup — never in the voucher store, logs or crash reports. Vouchers, my marks, settings, sync runs and the purchase log are in one JSON file on the phone (`LocalStore`, behind the `AppStore` interface); the phone holds the only copy. WorkManager runs nightly sync + the daily reminder.

## UI conventions
- Hebrew UI, RTL everywhere. Font: Rubik (Hebrew + Latin). Numbers like "₪15" and barcodes are LTR inside RTL.
- All UI text lives in `app/src/main/res/values/strings.xml` (plurals for counts: one/two/many/other; zero gets its own string). Composables use `stringResource`; models and ViewModels take `tenbis.app.ui.text.Strings` (injected by Hilt), and JVM tests pass `XmlStrings`, which reads the real strings.xml.
- Dark theme by default; **the barcode card is always white** with black bars (scanners need it). Max brightness + keep-screen-on on checkout screens.
- Accessibility is a requirement: contrast ≥ 4.5:1, touch targets ≥ 48dp, state never by color alone (always words), TalkBack labels on icon-only buttons, layouts survive 200% font scale.
- Bottom nav: שוברים · היסטוריה · הגדרות. Checkout is a full-screen flow.

## Current state (12.11.2026)
All phases are built. The first real login + sync from the app ran on my phone on 12.11.2026 (data is stored on the phone only; Firebase was dropped on 07.12.2026). Still open: seeing the nightly sync and the notifications fire, the purchase call sequence (off by default until one real purchase is captured), session refresh, Gmail import. Modules: `core/model`, `tenbis-client`, `app`. Build with `./gradlew :app:assembleDebug`. Format with `./gradlew spotlessApply`. `./gradlew check` runs the unit tests and every check (ktlint, detekt with the Compose rules, Android Lint, file length; see AGENTS.md §2). For the phone, install the release build (`./gradlew :app:assembleRelease`: R8 on, baseline profile in, signed with the debug key so it installs over the debug build and keeps the data). Judge speed only on release. Regenerate the baseline profile after big UI changes, on an emulator only (it loads demo vouchers, which erases the stored ones): `ANDROID_SERIAL=emulator-5554 ./gradlew :app:generateReleaseBaselineProfile`.

## Working rules for Claude Code
- Ask before changing product behavior described in the README or the spec; update them when a decision changes.
- Never commit secrets: `google-services.json`, cookie files, real fixtures with personal data.
- Keep every 10bis endpoint URL in `TenbisEndpoints`, never inline in the calls.
- Prefer small, testable units; the `tenbis-client` module must have unit tests against fixtures.
