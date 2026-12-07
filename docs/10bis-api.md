# 10bis private API — what we know

**Status (11.11.2026): the read calls are verified live. Login payloads, session refresh and purchase are still known from source code only.**

10bis has no public or official API. Each fact below is tagged:
- **live** — seen on my own account on 11.11.2026, in a signed-in browser session: either the site made the call itself, or the same read-only call was replayed with the session cookies.
- **site code** — read from the 10bis website's own JavaScript bundle on 11.11.2026: what the site is built to send, but the request or response itself was not seen.
- **source** — read from the code of the reference projects (bottom of this file), not confirmed.

Sanitized response samples for the live calls are in `tenbis-client/src/test/resources/fixtures/`.

## Hosts & conventions
- Two hosts: `https://www.10bis.co.il/NextApi/…` (older, cart-style) and `https://api.10bis.co.il/api/…` (newer REST). *live*
- Both sit behind Cloudflare (`server: cloudflare`, `cf-ray` on responses). *live*
- **A plain OkHttp client on the JVM gets through Cloudflare, login included.** *live*, 11.11.2026, `smokeTest`:
  - without login (home page, a public NextApi call, anonymous `GetUser`, the api host) — no challenge, with a browser-like `User-Agent` and with OkHttp's own;
  - the full flow with a browser-like `User-Agent`: request code → verify → `GetUser` → voucher list → voucher detail → monthly report, every call HTTP 200.
  - Also passes from the app on a real Android device (Galaxy S24+, Android 17): login and first sync finished on 12.11.2026.
- **The session is cookies only.** Every read call below returned 200 with the session cookies and nothing but an `Accept` header: no `user-token`, no `x-app-type`. The session cookies are HttpOnly (not visible to page scripts). *live*
- `user-token` is dead: `GetUser` still has a `Data.userToken` key, but it is empty. *live*
- The site's own NextApi calls send `Accept`, `Content-Type`, `x-app-type`, `x-correlation-id`, with credentials. *live*
- NextApi bodies carry `"culture": "he-IL", "uiCulture": "he"`. Responses are wrapped: `Errors[]`, `Success`, `Data`, `ShoppingCartGuid`. *live* (`GetOrderBarcode` uses a single `Error` instead of `Errors`.)
- `api.10bis.co.il` returns bare JSON. Errors are HTTP 400 with `{"description": "GetVoucherCardsError", "code": "INVALID_REQUEST", "traceId": …, "details": []}`. *live*

## Auth
| Step | Call | Status |
| --- | --- | --- |
| Request code | `POST www…/NextApi/GetUserAuthenticationDataAndSendAuthenticationCodeToUser_V2` with `email` → `Data.authenticationMethod` (`"Code"`), `Data.codeAuthenticationData.authenticationToken` (a GUID) | *live*: URL (note the `_V2`) and response. *site code*: body |
| Request code, old | the same name without `_V2` | *source*: all reference projects use it; may no longer work |
| Verify | `POST www…/NextApi/GetUserV2` with `email`, `authenticationToken`, `authenticationCode`, `shoppingCartGuid` → `Data` has the same keys as `GetUser` (`userId`, `email`, `sessionToken`, `userToken: null`, …); sets the session cookies below | *live* (JVM client) |
| Who am I | `POST www…/NextApi/GetUser` → `Data.userId`, `.email`, `.firstName`, `.lastName`, `.cellphone`, `.companyId`, `.userToken` (empty), `.sessionToken`, … | *live* |
| Refresh | `POST api…/api/v1/Authentication/RefreshToken` | *site code*: still the site's refresh call. *source*: empty body, cookies `Authorization` + `RefreshToken` in, new ones out |
| Sign out | `POST www…/NextApi/SignOut` | *site code* |

Cookies held after a successful verify (*live*, JVM client; names and lifetimes only):

| Cookie | Domain | Lifetime | Note |
| --- | --- | --- | --- |
| `Authorization` | `10bis.co.il` | 91 days | HttpOnly. Sent to both hosts; the only session cookie the api host can see, together with `RefreshToken` |
| `RefreshToken` | `10bis.co.il` | 91 days | HttpOnly |
| `UserData` | `www.10bis.co.il` | 91 days | HttpOnly |
| `tenBisWebApplication` | `www.10bis.co.il` | session | HttpOnly |
| `WebApplication.Context` | `www.10bis.co.il` | 3 hours | |
| `__cf_bm` | `10bis.co.il` | 30 minutes | Cloudflare's bot cookie; arrives on the first request |

- 91 days is the cookie's own expiry. How long the token inside stays valid without a refresh is unknown.
- Which of the `www` cookies NextApi really needs was not tested; store the whole jar (about 3 KB).
- The code is 5 digits.
- A second login does not end an existing session: the browser session from earlier the same day kept working after the JVM client logged in. *live*
- `authenticationMethod` can also be `"Password"`; the site then shows a password screen instead of the code screen. *site code*
- Every request-code call returns a fresh `authenticationToken`. It fired three times during one login here, each with a different token, so a client should call it once and keep the token for the verify step. *live*
- One code path of the site also reads `codeAuthenticationData.sendingMethod` (`"Phone"`) and `.lastFourPhoneDigits`; neither was in the live response. *site code*
- The site refreshes when a call comes back unauthorized, retries with a back-off, and on final failure sends the user to a "disconnected" screen. *site code*
- Right after login the site calls `GetUserAddresses`, `SetAddressInOrder`, `SetDeliveryMethodInOrder` on its own. *live*
- **No session does not come back as an HTTP error.** *live*, checked with no one signed in:
  - `api.10bis.co.il` answers **HTTP 200** with the body `{"unauthorized":401}`. Check for it before parsing, or an expired session reads as "no vouchers".
  - `NextApi/GetUser` answers HTTP 200 with `Success: false`, one error, and `Data.userId: 0`, `Data.email: null`.
- Reference projects also treat HTTP 401/403 as session expired. *source*

## Vouchers
| What | Call | Returns |
| --- | --- | --- |
| Unused vouchers of a vendor | `GET api…/api/v1/VoucherCards/GetUserVouchers?restaurantId={id}` | array of `{orderId, orderDate, amount, validTill}`; dates are `yyyy-MM-ddTHH:mm:ss` |
| Voucher detail | `GET api…/api/v2/Orders/{orderId}` | whole order; the voucher is in `barcode` (below). **This is the call the site itself uses** to show a voucher |
| Voucher detail, older | `GET www…/NextApi/GetOrderBarcode?culture=he-IL&uiCulture=he&orderId={id}&resId={restaurantId}` | `Data.Vouchers[0]` with the same fields in PascalCase |
| Orders of a month | `POST www…/NextApi/UserTransactionsReport` with `dateBias` (0 = this month, −1 = previous…) | `Data.orderList[]`; vouchers are the items with `isBarCodeOrder: true` |

All four *live*. The site's own code calls the first one `fetchUnusedVouchers`, and also has `GET api…/api/v2/VoucherCards?orderId={orderId}` (`fetchVoucherCardByOrderId`), which was not tried. *site code*

`barcode` object in the order detail:

| Field | Example | Note |
| --- | --- | --- |
| `barCodeNumber` | 20 digits | the number to render as Code 128 |
| `barCodeImgUrl` | `https://cdn.10bis.co.il/voucher-barcode-image/Vouchers_Supersal_{number}_{guid}.png` | 10bis's own image; we render locally instead |
| `vendor` | `"SUPERSAL"` | |
| `amount` | `"15.00"` | a string |
| `validDate` | `"02/11/2028"` | **expiry, `dd/MM/yyyy`**. The site shows it as "השובר ניתן למימוש עד לתאריך…" |
| `used` | `false` / `true` | 10bis's flag |
| `dateUsed` | `"01/01/0001 00:00:00"` when unused, else `dd/MM/yyyy HH:mm:ss` | |
| `voucherDateUsed` | `""` when unused, else `dd/MM/yyyy` | |
| `usedInBranchName` | `""` when unused, else the branch name | |

What the live data showed (19 listed vouchers, 55 voucher orders over six months):
- **`GetUserVouchers` returns only vouchers 10bis considers unused.** All 19 listed had `used: false`; all 12 sampled voucher orders missing from the list had `used: true`. A used voucher stays readable through the detail call, with date and branch.
- **Validity is two years** from purchase (`validTill` = `orderDate` + 2 years, to the minute; equals `validDate` in the detail).
- `restaurantId` is required (400 without it). Shufersal = `26698`; Victory `42962` returned an empty list (no Victory vouchers on this account, so the id is plausible but unconfirmed).
- One voucher per order. `orderId` is a good document id.
- Order status does not reflect use: `orderStatus` is `2` in the report and `"InProcess"` in the detail for used and unused vouchers alike.
- Other order-detail fields worth knowing: `orderDate` (`dd/MM/yyyy`), `orderTime` (`HH:mm`), `orderPlacementDateTime` (epoch seconds, UTC), `restaurant.restaurantId`, `restaurant.businessType: "Voucher"`, `dishes[0].dishId`, `orderPayments[]`.
- Report order fields: `orderId`, `orderDateStr` (`dd.MM.yy`), `orderTimeStr`, `orderDate` (`/Date(ms)/`), `total`, `restaurantId`, `restaurantName`, `isBarCodeOrder`, `orderType` (`websiteorder` / `terminal`), `payments[]` (`paymentMethod`, `total`, `cardSuffix`).

### Sync, as the API suggests it
1. Nightly: `GetUserVouchers` per vendor → for each `orderId` we don't have yet, one detail call for the barcode number.
2. A voucher we hold as active that is missing from the list → one detail call; `used: true` gives the confirmation, with `dateUsed` and branch for the timeline.
3. First sync / history: scan `UserTransactionsReport` month by month and fetch the detail of each `isBarCodeOrder` item (about ten a month here).

### Chains other than Shufersal and Victory (07.12.2026, *unverified*)
No voucher from another chain has been seen on this account yet. What the app assumes:
- The chain's identity is `restaurant.restaurantId` in the order detail, and its name is `restaurant.restaurantName` up to `" - "` ("שופרסל - כלל ארצי" → "שופרסל"). They are stored on the voucher as `chainId` / `chainName`.
- A new chain is found through step 3 (`isBarCodeOrder` in the monthly reports). From then on, step 1 also asks `GetUserVouchers?restaurantId=` for every chain id I hold a voucher of. If 10bis refuses that call, the sync does not fail: those vouchers get one detail call each, as in step 2.
- The barcode is drawn as Code 128, as for Shufersal.
- Vouchers stored before this change with vendor `OTHER` and no `chainId` get one detail call to learn their chain.

## Balance
`UserTransactionsReport` with `dateBias: 0` → `Data.moneycards[]`. *live*

| Field | Meaning |
| --- | --- |
| `limitation.daily` / `.monthly` / `.weekly` | size of the budget |
| `usage.daily` / `.monthly` / `.weekly` | spent so far |
| `balance.daily` / `.monthly` / `.weekly` | what is left |
| `tenbisCreditConversion.isEnabled`, `.availableAmount` | leftover that can move to 10bis Credit (disabled on this account) |
| `isTenbisCredit`, `cardDeleted`, `isPrepaid` | cards to skip |
| `moneycardId`, `encryptedMoneycardID`, `cardSuffix` | card identity |

On this account, constant over the last six months: **daily budget ₪14, monthly ₪322.** *live*

- Budget days: in six months the 10bis card was charged on Sunday–Thursday only, never on Friday or Saturday. *live* (usage, not a statement from 10bis)
- Reset hour: still unknown. `tenbis-credit` says midnight. *source*

## Purchase (add-on, Phase 3)
Buying a voucher is a food order through the cart API — nine calls. *source* (`tenbis-buy-coupons`, `10bot`); none of it was run.

1. `POST NextApi/GetUser` → `ShoppingCartGuid`, `Data.userId`
2. `POST NextApi/GetUserAddresses` → `Data[0]`
3. `POST NextApi/SetAddressInOrder` — cart guid + the address fields
4. `POST NextApi/SetDeliveryMethodInOrder` — `"deliveryMethod": "delivery"`
5. `POST NextApi/SetRestaurantInOrder` — `"restaurantId": "26698"`, `"isMobileDevice": true`
6. `POST NextApi/SetDishListInShoppingCart` — `dishList: [{dishId, shoppingCartDishId: 1, quantity: 1, assignedUserId, choices: [], dishNotes: null, categoryId: 278344}]`
7. `GET NextApi/GetPayments?shoppingCartGuid=…&culture=he-IL&uiCulture=he` → `cardId`, `userName`, `cardLastDigits`
8. `POST NextApi/SetPaymentsInOrder` — `payments: [{paymentMethod: "Moneycard", cardId, userId, userName, cardLastDigits, sum, assigned: true, …}]`
9. `POST NextApi/SubmitOrder` — money moves here

- Success = `Success: true`; failure = `Errors[0].ErrorDesc`. No order id is read back by either client.
- **No idempotency key exists in this API.** The once-a-day guard is ours alone: check the `purchases` log before sending, sync afterwards to resolve an unknown result.
- **Every one of my 55 voucher purchases was a split payment: ₪14 from the 10bis card and ₪1 from a credit card.** *live* The reference clients only ever send a single `Moneycard` payment, so step 8 needs two entries here and that shape is unknown.
- Confirmed from a real order: ₪15 Shufersal voucher = dish `6552646`, category `278344`, dish name "שובר בשווי 15 ש"ח באיסוף עצמי", delivery method `Delivery`. *live*

## Constants
| Thing | Value | Status |
| --- | --- | --- |
| Shufersal restaurant id | `26698` ("שופרסל - כלל ארצי") | *live* |
| Shufersal ₪15 voucher dish / category | `6552646` / `278344` | *live* |
| Other Shufersal dish ids | ₪30 `2046839` · ₪40 `2046840` · ₪50 `2046841` · ₪100 `2046845` · ₪200 `6552647` | *source* |
| Victory restaurant id | `42962` | *source* |
| Victory dish ids | unknown | |

## Still open
1. Login is settled. Left over: which `www` cookies NextApi needs.
2. Cloudflare: settled for a JVM OkHttp client and for the app on a real Android device (12.11.2026).
3. Refresh: not tried yet (`smokeTest -Pmode=login -Prefresh=true`). Are old cookies revoked at once, and how long does a session live without it?
4. How late is the `used` flag? Not measurable from one snapshot; the app can measure it (my mark vs. `dateUsed` appearing).
5. What does a cancelled voucher order look like? The site has `…/api/v1/Orders/{orderId}/Cancel` (*site code*); whether it applies to vouchers is unknown, and it was not tried. **The app assumes** a cancelled order answers `api/v2/Orders/{id}` with HTTP 404 and marks the voucher cancelled (UNVERIFIED). Guards: when every fetched order is 404 at once the sync reports "API changed" and marks nothing; a voucher 10bis lists as unused again is un-cancelled.
6. At what hour does the daily budget reset? (log every balance check)
7. Purchase: the two-payment body, what `SubmitOrder` returns, whether an address is really needed.
8. Is `/Date(ms)/` in the report UTC?

## Reference projects
| Project | What it does | Last commit |
| --- | --- | --- |
| [Dvirus89/tenbisbarcodes](https://github.com/Dvirus89/tenbisbarcodes) | Lists Shufersal/Victory barcodes as an HTML report. Uses `GetUserVouchers`. Still sends `user-token`. Disables TLS certificate checks | Feb 2026 |
| [netanelbarel/tenbis-credit](https://github.com/netanelbarel/tenbis-credit) | Moves unused budget to 10bis Credit. Cleanest client: endpoints in `src/tenbis_credit/api.py`, cookie jar on disk, refresh every run | Sep 2026 |
| [kfiry77/10bot](https://github.com/kfiry77/10bot) | Daily bot: buys a ₪40 voucher, reports barcodes over WhatsApp. Cookie session + refresh, Cloudflare workaround (`cloudscraper`, July 2025) | Jan 2026 |
| [Dvirus89/tenbis-buy-coupons](https://github.com/Dvirus89/tenbis-buy-coupons) | Buys Shufersal vouchers for the whole balance. **Do not run as is:** stale, TLS checks disabled, a delivery address and phone number are hard-coded, dry-run is off by default | Oct 2023 |
| [Avigail-Ehrlich/TenBisAutoCredit-Template](https://github.com/Avigail-Ehrlich/TenBisAutoCredit-Template) | C# + Playwright (browser automation) | not read |
| [LeviEyal/Cibuson-app](https://github.com/LeviEyal/Cibuson-app) | Cibus/10bis vouchers via Gmail API email parsing | not read |

## Phase 0 checklist
- [x] Read the reference projects' source for current URLs and payloads (11.11.2026)
- [x] Capture the read calls live: month report, voucher list, voucher detail, barcode, balance (11.11.2026)
- [x] Voucher detail fields: expiry (`validDate`), used flag (`used`, `dateUsed`, `usedInBranchName`)
- [x] Headers/cookies required for reads: cookies only
- [x] Save sanitized responses to `tenbis-client/src/test/resources/fixtures/`
- [x] Request-code call (`_V2`): body and response (11.11.2026)
- [x] `GetUserV2` response and the cookies it sets (11.11.2026)
- [x] Non-browser client against Cloudflare, calls without login (11.11.2026)
- [x] Non-browser client: full login + read calls (`smokeTest -Pmode=login`, 11.11.2026)
- [x] Same check from the Android device — login + first sync from the app, 12.11.2026
- [ ] Capture refresh; token lifetime
- [ ] Capture a purchase (only when I buy one myself)
- [ ] `tenbisbarcodes` was not run — the browser capture covered what it would have shown

## Caveats
- Terms of use: "אין להפעיל או לאפשר להפעיל כל יישום מחשב או כל אמצעי אחר, לרבות תוכנות מסוג Crawlers, Robots וכדומה…" — personal, moderate use is a grey area.
- Fragility: auth changed in 2025 (Cloudflare, `RefreshToken`), the used flag changed in Dec 2025, voucher listing changed in Feb 2026, and the request-code call has since gained a `_V2`.
- A stored session is full access to the 10bis account.
