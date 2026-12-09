# Tenbis Coupons

An Android app for viewing your active [10bis](https://www.10bis.co.il) (תן ביס) supermarket vouchers and paying
with them at the checkout. Hebrew UI, built with Kotlin and Jetpack Compose.

<p>
  <img src="docs/screenshots/home.png" width="180" alt="Home: active vouchers grouped by store and amount">
  <img src="docs/screenshots/checkout-amount.png" width="180" alt="Checkout: enter the amount, get a voucher combination">
  <img src="docs/screenshots/checkout-barcode.png" width="180" alt="Checkout: one barcode at a time">
  <img src="docs/screenshots/history.png" width="180" alt="History">
  <img src="docs/screenshots/settings.png" width="180" alt="Settings">
</p>

> **Disclaimer:** this is an unofficial personal project, not affiliated with or endorsed by 10bis. It talks to
> 10bis's private, undocumented API, which may change or stop working at any time. Use it at your own risk and only
> with your own account. Buying vouchers from the app is off by default, and 10bis purchases cannot be cancelled.

## Features

- **Active vouchers at a glance**, grouped by store and amount ("Shufersal ₪15 × 13"), closest to expiry first.
- **Fast checkout:** enter the purchase amount and the app picks a combination that never exceeds it (the rest goes
  on your card), then shows one barcode after another at full brightness with the screen kept on.
- **"Used" marks you can undo** until 10bis confirms the voucher was used (its status lags by a week or two). A
  voucher you marked but 10bis still shows as active after three weeks comes back as active (the mark was likely a
  mistaken tap); you can keep it used from the voucher screen.
- **Nightly sync**, a daily reminder to spend the remaining budget, a home-screen widget and a checkout shortcut.
- **Works offline at the store.** Everything is stored on the phone only: no backend, no cloud, no analytics. The
  10bis session cookies are encrypted with the Android Keystore and excluded from backups.

## Build and run

You need the Android SDK and a JDK; Gradle downloads the toolchains it needs.

```bash
./gradlew :app:assembleDebug        # build
./gradlew check                     # unit tests, ktlint, detekt, Android Lint
```

Try it without a 10bis account, with made-up vouchers (debug build only; this **erases** the stored vouchers):

```bash
adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo full
```

Live check of the 10bis API from your computer (asks for your email and the SMS code, saves nothing):

```bash
./gradlew -q --console=plain :tenbis-client:smokeTest -Pmode=login
```

The release build is signed with the debug key so it installs over the debug build and keeps its data. It is not
meant for store distribution.

## Project layout

| Module | What it holds |
| --- | --- |
| `core/model` | Voucher model and rules (pure Kotlin) |
| `tenbis-client` | 10bis API client, no Android dependencies, tested against hand-written fake fixtures |
| `app` | The Android app (Jetpack Compose, Hilt, WorkManager) |

Docs:
- [`docs/product-spec.md`](docs/product-spec.md) — product spec (Hebrew)
- [`docs/technical-plan.md`](docs/technical-plan.md) — architecture, data model, phases, and what is verified
- [`docs/10bis-api.md`](docs/10bis-api.md) — what is known about the private 10bis API, with credit to prior work
- [`docs/design-system.md`](docs/design-system.md) — colours, type and components
- [`CLAUDE.md`](CLAUDE.md), [`AGENTS.md`](AGENTS.md) — working rules for coding agents

## License

MIT, see [`LICENSE`](LICENSE). Bundled fonts and trademarks: [`THIRD_PARTY.md`](THIRD_PARTY.md).
