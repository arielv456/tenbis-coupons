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

## How to use

1. **Install** the release build (`./gradlew :app:assembleRelease`, then `adb install` the APK) on an Android phone.
2. **Sign in** with your 10bis email and the one-time code 10bis sends by SMS. The keyboard offers the code from the
   message; the app does not ask for SMS permission. The session stays on the phone only.
3. **First sync** pulls the last six months of vouchers. A quick check then asks about each active voucher, "still
   have it" or "already used it", because 10bis reports use late. You can skip it.
4. **Allow notifications**, pick the daily reminder time, and exclude the app from battery saving so the nightly sync
   and reminders run. You can add the 2×1 home-screen widget.

### At the checkout

1. Tap **Checkout** on the home screen, the widget, or the long-press shortcut on the app icon.
2. Type the purchase amount (optional). The app suggests vouchers closest to expiry first, never more than the amount;
   change the count with − / +. Skip the amount to get the voucher that expires first.
3. Show one barcode at a time ("4 of 12"). After each scan tap **Scanned → next** or **Not scanned**.
4. The summary shows what was used, with undo. Unscanned vouchers stay active. Leaving midway marks nothing, and the
   app offers to resume (for up to an hour).

### Vouchers and "used" marks

- Home lists active vouchers by store and amount, closest to expiry first. "First at checkout", "New" and "Old · worth
  checking" tags help spot the right one. History shows used and expired vouchers by month.
- Your "used" mark counts until 10bis confirms it, and you can undo it until then (from the summary, the voucher
  screen, or history). Once 10bis says a voucher was used, it is used.
- If 10bis still shows a marked voucher as active after three weeks, it returns to active (the scan probably did not
  happen). The voucher screen offers **Keep used** or **Still mine**.
- You can add a voucher by hand by typing its barcode number.

### Daily reminder

On budget days the app checks your remaining 10bis balance at the reminder time and offers one ₪15 voucher, with a
last reminder at 20:00. **Not today** means silence until tomorrow. In-app buying is off by default (the purchase calls
are not verified), so **Buy** opens the 10bis app or site. If you turn it on in Settings, every purchase needs your
fingerprint or face, at most one a day, and the confirm screen states that 10bis purchases cannot be cancelled.

### When something breaks

- **Session expired:** a banner and one notification; sign in again with a new SMS code. Stored vouchers and checkout
  keep working.
- **10bis changed its API:** the app shows when the last sync succeeded; checkout still works.
- **No network:** everything is on the phone; only sync and buying need a connection.
- **New phone:** there is no cloud backup. Sign in and sync to get your vouchers back; marks, notes and settings stay on
  the old phone.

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

## Contributing

Pull requests are welcome. Read [`AGENTS.md`](AGENTS.md) (working rules: devices, sync, purchases, strings, Compose)
and [`CLAUDE.md`](CLAUDE.md) (product rules and stack) first; both apply to people and coding agents. Run
`./gradlew spotlessApply` and `./gradlew check` before opening a PR.

## Credits

The 10bis calls were worked out with help from these open-source projects:
[Dvirus89/tenbisbarcodes](https://github.com/Dvirus89/tenbisbarcodes),
[netanelbarel/tenbis-credit](https://github.com/netanelbarel/tenbis-credit),
[kfiry77/10bot](https://github.com/kfiry77/10bot) and
[Dvirus89/tenbis-buy-coupons](https://github.com/Dvirus89/tenbis-buy-coupons).

## License

MIT, see [`LICENSE`](LICENSE). Bundled fonts and trademarks: [`THIRD_PARTY.md`](THIRD_PARTY.md).
