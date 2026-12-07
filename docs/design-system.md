# Design system — "Stub"

Dark, plain, made for the moment at the cashier. Hebrew, RTL. Decided on 07.12.2026 after an audit against
[avoid-ai-design](https://github.com/funboy322/avoid-ai-design): the earlier look (electric lime on a purple-tinted
near-black, lime for every job) was a stock "tasteful AI" default. Screenshots of the current app are in
`docs/screenshots/`. Values in dp; tokens live in `app/.../ui/theme/Theme.kt`.

## The one idea
A ₪180 purchase is 12 vouchers handed over one at a time, so **every voucher is a tear-off ticket**: a body and a
stub, split by a dashed tear line with a notch punched at each end. It is the only decoration in the app:
- home: the checkout tag and every voucher group are tickets; the stub holds "×10" over "₪150";
- checkout: the progress is a row of stubs, one per barcode (scanned ones torn off, the current one yellow); past 24 it falls back to a bar;
- the barcode card has a tear line under the chain and expiry stamp;
- summary: the stubs again, a dashed one for "not scanned";
- empty state: an empty, dashed ticket.

## Colours — every colour has one job
| Token | Hex | Job |
| --- | --- | --- |
| `Background` | `#181817` | the ground (neutral graphite: no purple or navy tint) |
| `Surface` | `#242422` | tickets, cards with buttons |
| `SurfaceNav` | `#121211` | bottom nav |
| `Divider` / `DividerStrong` | `#2E2E2B` / `#33332F` | separators |
| `Outline` / `OutlineStrong` | `#3B3B38` / `#5A5A55` | secondary button borders, tear lines |
| `TextPrimary` | `#F4F4F0` | main text, and neutral attention (review, not scanned, sync trouble) with words + an icon |
| `TextSecondary` | `#B3B3AC` | quiet text (≈ 7:1 on surface) |
| `TextTertiary` / `TextBody` | `#D6D6D0` / `#E2E2DC` | labels, body on dark |
| `Accent` (white) | `#FFFFFF` | **anything you act on**: primary buttons, switches, focus, the "needs your decision" row, review card header. Text on it `OnAccent #111110` |
| `Money` (price-tag yellow) | `#FFD21A` | **only money you can spend now, and the days it arrives**: home checkout tag, "בשוברים" total, current stub, the voucher being bought, the widget, chosen budget days in settings |
| `Live` (status green) | `#6DDB7A` | **on / working / done**: switch tracks when on, "מחובר", sync progress, first-sync check mark, permission granted, new code sent. Text, dots, stamps and tracks on the dark ground, never ticket paper. Hue 127°, 44° from Shufersal turquoise |
| `Expiry` (stamp red) | `#FF6A5C` | expiry ("פגים בעוד 6 ימים", "פג תוקף") **and** a broken session — both mean "act soon" |
| `BarcodeCard` | `#FFFFFF` | barcode card — always white, bars `#000000` |
| `TicketShufersal` / `TicketVictory` / `TicketOther` | `#5FD3C3` / `#8EC3FF` / `#D8D5CC` | **which store**, wherever a store's vouchers appear (turquoise, sky, plain warm-grey paper). Every chain other than Shufersal and Victory uses `TicketOther`; its name, always shown on the ticket, tells them apart. Away from yellow, red, white and green; no purple or pink |
| `OnTicket` / `OnTicketQuiet` / `ExpiryOnTicket` | `#111110` / `#2C2C29` / `#8C1D18` | text on ticket paper (≥ 10:1, ≥ 7.6:1, ≥ 4.9:1 on all three papers) |

Not used any more: lime, purple "pending", mint "success", amber "warning", tinted banner backgrounds, vendor avatars.
Store colour and status green were added on 07.12.2026 because the app read as all grey. Where store paper goes:
- home: the whole ticket header;
- history and checkout summary: a paper stub at the row's end, holding the amount (spent money is the stub I kept, so the shape tells active from spent);
- checkout: the chosen chain in the store picker and the top of the barcode card, above the tear line (the barcode itself stays on white);
- first-sync check: each found group is a ticket on its store's paper.

Per screen the graphite ground stays dominant with at most two hues besides white (avoid-ai-design C4):
- home: yellow, store paper, red;
- history: store stubs, red;
- settings: green, yellow;
- onboarding: yellow, store paper, green;
- checkout: yellow, store paper, red.
Spent money (summary, history) is ink, not yellow. Pending vs confirmed is told by shape (dashed circle vs check) plus words.

## Typography
**Rubik** 400–900 (bundled: Regular, Medium, SemiBold, Bold, ExtraBold, Black; Hebrew + Latin subsets). Barcode digits:
**JetBrains Mono** Medium (digits/Latin only), the one place a monospace face is used.

| Style | Size / weight | Use |
| --- | --- | --- |
| Display | 64 / 900, tracking −1.5 | amount on the barcode card, summary total |
| DisplaySmall | 44 / 900 | the checkout tag amount (40) |
| Headline | 30 / 800 | screen titles, big totals |
| Title | 24 / 800 | stub counts, sub-screen titles |
| Section | 18 / 700 | section headers |
| Body large | 17 / 600 | ticket titles |
| Body | 15–16 / 400–500 | descriptions |
| Caption | 13–14 / 500–700 | secondary lines, stamps (minimum 13) |

No all-caps labels, no "A · B · C" strings in new copy: use a comma or a line break.

## Shape & spacing
- Radius: cards/tickets/buttons 12 · small 10 · stamps 6. No 20–28 radii.
- Ticket stub 84 wide (64 on the checkout tag, 44 on the widget); notches r 7 (11 on the barcode card).
- Screen padding 20; touch targets ≥ 48; primary button 60–64.
- No icon-in-a-rounded-square tiles, no coloured top/side stripes, no tinted banner fills.

## Components
- **Checkout tag** (home): yellow ticket, "לקופה" + "N שוברים", amount, barcode mark on the stub.
- **Voucher group**: ticket header on the store's paper (vendor + amount, expiry line, tags in ink) with "×N / ₪total" on the stub; the vouchers listed under it on the dark surface. Each voucher row: the date on its own line, tags on the next line, 8 apart.
- **Expiring ticket**: same paper with a red outline and a dark-red expiry line.
- **Review notice** (home): white row "N שוברים לבדיקה" — white because it waits for a decision.
- **Review card**: white header strip (voucher, who says it was used), the question, white primary + outlined secondary.
- **Barcode card**: white; chain + expiry stamp; tear line; ₪ display; Code 128 (140 high); mono digits; LTR.
- **Tags**: small stamps; outlined ink ("ראשון בקופה"), dashed ink (needs a look), red outline (expiry), white fill ("חדש").
- **Status** (history, voucher details): word + shape — check (confirmed), dashed circle (pending 10bis), "!" (review), red word (expired).
- **Banners**: only for session expired (red outline + red title) and sync broken (ink outline), on the surface colour, white action button.
- **Settings**: each section opens with a full-width `OutlineStrong` line and a white Section-style (18/700) heading; rows inside a section are split by shorter, quieter `DividerStrong` lines. Lists sit on the ground; only blocks with their own buttons (connection, cloud) get a surface. Switches: green track with a dark thumb when on, an outlined dark track when off. Chosen budget days are yellow.
- **Onboarding**: the welcome shows a yellow ₪180 ticket (illustration) and plain rows on the ground, no icon tiles or feature cards; cards 12 radius; permission states as stamps (outlined = done, dashed = missing).
- **Launcher icon**: yellow (Money) with ink barcode bars and a dashed tear line; a monochrome layer for themed icons.
- **Widget (2×1)**: yellow ticket "לקופה ₪260" with the stub when ≥ 150 wide; login needed adds a dark strip "החיבור פג, להתחבר" in red; no vouchers / login with nothing stored are dark.

## Accessibility rules
Contrast ≥ 4.5:1 (3:1 for ≥ 24 text); states always in words, never colour alone; content descriptions on icon-only
buttons (tear lines and stubs are decorative and hidden from TalkBack); layouts work at 200% font scale (the checkout tag's
amount and stub counts are single-line; the stub column keeps its width); RTL with LTR numbers and barcodes.
