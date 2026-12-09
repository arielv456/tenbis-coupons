# AGENTS.md: working rules for this repo

Rules learned while building and reviewing this app. They apply to any coding agent. The product
rules and the stack are in `CLAUDE.md`, and `README.md` describes how the app behaves (the maintainer's
detailed spec, `docs/product-spec.md`, is git-ignored; if it exists in your checkout, it decides).
This file covers how to work on the code without breaking things.

## 1. Devices: the phone holds the only copy of the data

- There is no cloud backup (Firebase was dropped), so the user's phone holds the **only** copy of their vouchers and marks.
  The phone is often connected to adb over wireless debugging.
- **Never** run any of the following on the phone. They erase or replace the stored vouchers:
  - a demo launch (`--es demo …`)
  - `generateReleaseBaselineProfile`
  - `pm clear`
  - an uninstall
- Always target the emulator explicitly: `ANDROID_SERIAL=emulator-5554` (zsh does not word-split
  `$S` into adb arguments, so do not use `adb $S`).
- Emulator for checks: AVD `tenbis_test`, started headless:
  `~/Library/Android/sdk/emulator/emulator -avd tenbis_test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect`.
  The user's Play Store AVDs stay `unauthorized` when headless, so don't use them.
- Demo data, emulator only: `adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo full`
  (`empty` and `reset` also exist; add `--es open checkout|purchase|settings` to land on a screen).
- Stop the emulator when done: `adb -s emulator-5554 emu kill`.
- To update the phone, the user installs the release APK. It is signed with the debug key, so it installs
  over the existing app and keeps the data.

## 2. Build, test, verify

- Before calling a change done, format, then build and check everything:
  `./gradlew spotlessApply` then `./gradlew :app:assembleDebug :app:assembleRelease check`.
  `check` runs, and fails on, any one of:
  - unformatted code (`spotlessCheck`)
  - a file over the length limit (`checkFileLength`)
  - new detekt findings (with the Compose rules)
  - new Android Lint errors
  - a failing unit test
- Judge speed only on the release build (R8 and the baseline profile are on there).
- Regenerate the baseline profile (emulator only) after big UI changes **and** after changing the
  signature of a hot function (models, ViewModels), because profile rules for the old signatures stop matching:
  `ANDROID_SERIAL=emulator-5554 ./gradlew :app:generateReleaseBaselineProfile`. Commit it separately.
- Linters and the formatter (set up 07.12.2026):
  - **Formatter:** ktlint (`ktlint_official` style) through Spotless, configured in `.editorconfig`.
    Never format by hand and never argue with it: run `spotlessApply`. ktlint puts every argument
    on its own line once a call does not fit in 140 characters, which can push a function past 15
    lines: extract a piece (a colors function, a `Modifier.xxx()` extension, a small composable)
    rather than packing a line.
  - **detekt:** `config/detekt/detekt.yml`, which only lists what differs from the defaults. It runs
    with type resolution (`detektMain`/`detektTest`, and `:app:detektDebug`/`detektDebugUnitTest`),
    so `!!`, parameter counts and swallowed cancellation are checked too.
    detekt 2.0 alpha still prints "N compiler errors found during analysis" (its own classpath, not
    the code: `compileKotlin` is clean), so treat the type-resolved rules as a safety net, not proof.
  - **Android Lint:** configured in `app/build.gradle.kts`.
  - **Baselines:** detekt has none and `config/file-length-baseline.txt` is empty (since 07.12.2026):
    every file passes every rule. Keep it that way: never add a detekt baseline or a file-length entry
    to make `check` pass; fix the code. Only `app/lint-baseline.xml` still holds old Android Lint
    findings. When you fix one, run `updateLintBaseline` and check that the diff only removes lines.
    Lint baseline entries are tied to the file, so moving code to another file can bring an old
    finding back: fix it then.
  - Bidi control characters (the LTR isolates around "₪15" and dates) are written as escapes
    (`"\u2066…\u2069"`), never as raw invisible characters: Lint fails on raw ones (`BidiSpoofing`).
  - A suppression (`@Suppress("LongMethod")`) needs a comment saying why, and is a last resort.
- For a UI refactor that should not change what the user sees, take emulator screenshots before
  and after (home, history, settings, checkout, purchase, voucher details, empty state,
  onboarding) and compare them. Say which screens were not checked.
- Report honestly. Don't say "everything else is fine" after a review unless the whole codebase was
  checked against the conventions too: hardcoded strings were missed once that way.

## 3. Vouchers and sync: my mark until 10bis says "used"

- The sync writes **only the fields 10bis owns** (`TenbisOwnedFields`, `AppStore.saveSynced`,
  `Voucher.withTenbisFieldsOf`). Never write a whole voucher built from a snapshot read earlier: a
  mark made while the sync ran (it takes minutes) would be erased.
- An undo puts the voucher back exactly as it was: `withMarksOf(previous)`. `markActive` is an
  answer, not an undo; it clears `reviewResolvedAt` (the "keep used" time, set by `keepUsed`).
- `status()` order matters:
  1. cancelled
  2. 10bis says used → USED_CONFIRMED, whatever my marks, "keep used" answers or the expiry say
     (10bis is the source of truth for "used", changed 07.12.2026)
  3. my used mark → USED_PENDING, unless `returnedToActive` (21 days without 10bis and no "keep
     used"): then it falls through to 4–5 (changed 09.12.2026; there is no "for review" state)
  4. expired
  5. active

  This lives in `status()` only: the sync still writes only 10bis-owned fields. Only ACTIVE is
  usable. A 10bis-confirmed voucher has no "back to active" action (`markActive` cannot undo it).
  A returned voucher still has `manualUsed = true`: never read `manualUsed` as "used" — ask
  `status()` or `returnedToActive()` (the checkout's "already marked" and the sync's "settled" do).
- Cancelled orders: a 404 on the order details marks a voucher I hold as cancelled. This is
  UNVERIFIED. If every order checked returns 404 at once, treat it as an API change (`API_CHANGED`)
  and cancel nothing. If 10bis lists the voucher again, it is un-cancelled.
- Long-settled vouchers are not fetched again (expired more than 30 days ago, or marked used more
  than 90 days ago), so syncs don't get slower over time.
- Shared rules live once, in `core/model`: `List<Voucher>.available(now)`,
  `List<PurchaseRecord>.boughtOn(day)`, `ReminderRules.expiryWindow`, `withMarksOf`. Use them; don't
  recompute "available" or "bought today" in a screen or a worker.
- Expiry reminders go out every day outside quiet hours (not only on budget days), by window: WEEK
  (2–7 days) and LAST_DAY (0–1 days), each announced once. A missed day is made up.

## 4. Purchases: never risk paying twice

- After `SubmitOrder` was sent, any answer other than an explicit `Success:false` (HTTP 5xx, a
  Cloudflare page, unreadable JSON, a dropped connection) is **Unknown**, never Failed. Unknown keeps
  the day blocked.
- Resolve Unknown only from a sync that succeeded: look for a new voucher of the same vendor and
  amount, bought after the attempt (allow 10 minutes of slack). If the sync failed, say that nothing
  could be checked; don't guess.
- The budget / credit card split is computed once (`ReminderRules.split`) and passed to
  `TenbisPurchase.prepare(fromBudget = …)`, so the confirm screen and the charge can't differ.
- Every 10bis path and URL (purchase steps, the voucher shop page) lives in `TenbisEndpoints`,
  never inline in the calls.
- Cookies: one `CookieList` serves both the app and the client. Writes to the encrypted store go
  through one Mutex, in order. The session never reaches logs, the voucher store or crash reports.

## 5. UI text: everything in strings.xml

- No user-facing text in Kotlin. All of it goes in `app/src/main/res/values/strings.xml`. Hebrew in
  comments is fine. Vendor names (`Vendor.hebrewName`) are data in `core`, not UI text.
- Counts use `<plurals>` with all four Hebrew forms (`one`, `two`, `many`, `other`). Zero is not a
  Hebrew plural form: give it its own string where it is said ("לא מומש אף שובר").
- Use positional arguments (`%1$s`, `%2$d`) instead of joining pieces, so word order stays right.
  Escape `'` and `"` as `\'` and `\"`. Write bidi isolates as `⁦` / `⁩` so they stay visible.
- Where to get the words:
  - Composables: `stringResource` / `pluralStringResource`.
  - Composable code that needs words in a click handler or a plain function: `rememberStrings()`.
    Not `LocalContext.current.getString`: lint flags it (it isn't configuration-aware).
  - `semantics { }` lambdas are **not** composable. Read the string into a `val` before the modifier.
  - Models and ViewModels: take `tenbis.app.ui.text.Strings` (Hilt provides it) and call `text.get(...)`.
    This keeps them plain Kotlin.
  - Workers, notifications, the Glance widget: `context.getString` / `resources.getQuantityString`.
- JVM tests pass `XmlStrings`, which reads the real strings.xml, so tests check the words the user sees.
- Lint does not check the format arguments of `text.get(...)`. Double-check them by hand.

## 6. Compose performance

- Custom drawing (dashed borders, stubs, bars) uses `drawWithCache`, never allocating per frame.
- Lazy lists give every item a stable `key` and a `contentType`.
- Read fast-changing state as late as possible (pass a lambda such as `isExpanded = { … }` into the
  item), so one change doesn't recompose the whole list.
- A side effect that does not suspend is a keyed `SideEffect`, not a `LaunchedEffect`.
- Build screen state off the main thread (`flowOn(Dispatchers.Default)`) in the ViewModel.

Structure (the detekt Compose rules check most of it):
- A screen is `XScreen(nav, modifier: Modifier = Modifier, viewModel: XViewModel = hiltViewModel())`.
  It is `internal` when its ViewModel is. The ViewModel never goes deeper than the screen: the screen
  builds an actions data class of lambdas (`CheckoutActions`, `SettingsActions`, `OnboardingActions`)
  once with `remember`, and the parts get that, or single lambdas.
- Every public composable that emits UI takes `modifier: Modifier = Modifier` as its first optional
  parameter and applies it to its root only. A `Modifier` parameter is always named `modifier` and
  has that default.
- Event lambdas are named in the present tense (`onFinish`, `onDismiss`, `onMark`), not `onFinished`.
- A lambda used inside an effect goes through `rememberUpdatedState`.
- A part that uses `weight`/`align` or emits several children is a `ColumnScope`/`RowScope`/`BoxScope`
  extension. A long modifier chain is a private `Modifier.xxx()` extension. String helpers are
  `@Composable @ReadOnlyComposable`.
- Effects and remembered values that belong together live in a `@Stable` state holder with a
  `rememberXState()` (`SetupState`, `PhoneState`).
- Format numbers for the UI with `Locale.ROOT` (`String.format(Locale.ROOT, …)`).

## 7. Writing code

### Design principles (SOLID, applied here)

- **Single responsibility.** A class or file has one reason to change. Each screen is split the
  same way; keep that split:
  - `XScreen.kt`: Compose only.
  - `XViewModel.kt`: state and actions.
  - `XModel.kt`: plain functions that turn data into screen state. Unit-tested, no Android.
  - `SyncEngine` syncs, `PurchaseManager` buys, `AppStore` stores. Don't put one's work inside another.
- **Open/closed.** A new case is a new branch of a `sealed interface` (`TenbisResult`, `BuyResult`,
  `HomeBanner`, `CheckoutUiState`), handled in an exhaustive `when` with no `else`. The compiler then
  shows every place that must handle it.
- **Liskov.** Every implementation of an interface keeps its contract. The fake stores in tests
  behave like `LocalStore` for `AppStore`, and a fake `TenbisRemote` in tests answers the
  way the real one does. If a fake needs a special case the real one lacks, the contract is unclear:
  write it down in the interface's KDoc.
- **Interface segregation.** Small interfaces that say what the caller needs (`Strings`,
  `AppNavigator`, `TenbisRemote`). Don't pass a whole store or `Context` to code that needs one value
  or one action. Pass the value, or a lambda.
- **Dependency inversion.** Code depends on interfaces, and Hilt (`AppModule`) supplies the real
  ones. The direction never flips:
  - `core/model` depends on nothing.
  - `tenbis-client` depends only on `core`. No Android.
  - `app` depends on both.
  Remote calls and stores come in through the constructor. Rules and models take the time as a
  parameter (`now`, `nowMillis`) or a `clock: () -> Long` (as `SyncEngine` does), so tests can fix it.
  Read the clock only at the edge (ViewModel, worker, manager), never inside `core` or a `*Model.kt`.

### Other principles

- **DRY.** A rule used in two places moves to `core/model` (or the client), and both call it.
  Two screens that compute "available" or "bought today" differently are a bug waiting to happen.
- **KISS / YAGNI.** Build what the spec asks for now. No base classes, factories or settings "for later".
  A plain function beats a class; a class beats a framework.
- **Pure core, effects at the edge.** Decisions (which vouchers to suggest, status, reminder windows,
  the budget split) are pure functions of their inputs. IO (network, disk,
  notifications) happens around them, in the ViewModel, worker or engine.
- **Immutable data.** Models are `data class` with `val`s. Change them with `copy` or a named
  helper (`markUsed`, `withMarksOf`). No `var` fields in models, and expose state as `StateFlow`,
  not `MutableStateFlow`.
- **Make wrong states impossible.** Use a `sealed interface` instead of several nullable fields plus
  booleans that must agree. Use an enum or type instead of a magic string or `Int`.

### Kotlin style

- Name things for what they mean in the product (`expiresOn`, `fromBudget`, `available`), in English.
  Comments explain *why*. They may be in Hebrew when they quote the UI or the spec.
- Small functions with one level of detail each. Enforced limits (`check` fails past them):
  - **Function:** 15 lines, composables included (detekt `LongMethod`). Split a long composable into
    named private parts (header, list, row); split a long function into named steps.
  - **File:** 300 lines in `src/main` (`checkFileLength`). Split by responsibility: move a section's
    composables to their own file (`SettingsCards.kt`, `SettingsPhone.kt`, `BarcodeTicket.kt`,
    `HomeBanners.kt`), and keep logic in `*Model.kt`. Shared building blocks live in
    `ui/components` (`Buttons.kt`, `Tickets.kt`, `Barcode.kt`, `Hebrew.kt` for formatting).
  - **Class:** 300 lines.
  - **Parameters:** 5, default values included, for functions and constructors. Data class properties
    are not counted. Past 5, group related values into a data class (a state, or a set of callbacks).
  - **Nesting depth:** 2 blocks (`if`/`for`/`when`/`try`) inside a function. Use early returns
    and extract functions. detekt does not count Compose layout lambdas (`Column { Row { … } }`)
    as nesting, but the 15-line limit keeps them shallow anyway.
  - **Line:** 140 characters. ktlint wraps what it can, and detekt reports the rest.
  - **Cyclomatic complexity:** 15.
- Prefer expressions (`when`, `?:`, `let`, early `return`) to deep nesting. No `!!` (detekt fails on new ones): handle `null`
  or make the type non-null.
- Keep visibility as small as possible: `private` by default, `internal` for what tests need.
- Errors that can be expected are values (`TenbisResult`, `BuyResult`), not exceptions. Catch only
  what you mean to handle. Never let a non-IO exception from the network layer crash a screen:
  `TenbisApi.call` turns it into `Unexpected`. Never swallow `CancellationException`.
- Coroutines: run work in `viewModelScope` or a worker, never `GlobalScope`. Writes that must keep
  their order go through one `Mutex`.
- Don't give a parameter the same name as a function it calls (`change` vs `change()`).
- Around suspending work use `runSuspendCatching` (`Coroutines.kt`), never `runCatching`: it passes
  cancellation on. Inject `AppDispatchers` instead of naming `Dispatchers.IO`/`Default`, so tests can swap them.
- A ViewModel with many collaborators gets a `*Backend` class (`SettingsBackend`, `OnboardingBackend`)
  that groups what the screen reads and changes, so the constructor stays within 5 parameters.
- Remove dead code and unused imports when you touch a file. No commented-out code.

### Tests

- Every rule in `core` and every model (`HomeModel`, `ReviewModel`, `CheckoutLogic`…) gets a JVM
  unit test. Every `tenbis-client` call is tested against a sanitized fixture.
- A bug fix comes with a test that fails without the fix (see `SyncEngineTest`: "a mark made while
  the sync runs is kept").
- Name test functions with a sentence that states the behavior, in backticks.
- Use fakes of the project's interfaces (`FakeTenbis`, a temp-file `LocalStore`), not mocking
  libraries. Pass a fixed clock.

## 8. Docs and decisions

- `README.md` is the only public doc. When user-visible behavior changes, update its "How to use" section.
- The maintainer's private notes in `docs/*.md` are git-ignored; never commit them. If they exist in your
  checkout: behavior changes go in `docs/product-spec.md` (provisional decisions in its numbered list at the
  end, with the date), and API assumptions not seen in a real response go in `docs/10bis-api.md`, marked
  UNVERIFIED. Otherwise mark such assumptions UNVERIFIED in a code comment.
- Ask before changing behavior the README or the spec describes.

## 9. Git

- Commit and push only when asked. Each approval covers that one action, not the next one.
- Never commit `google-services.json`, cookie files or real fixtures with personal data.
- End commit messages with the `Co-Authored-By` line the session asks for.
