# 10bis fixtures

Response shapes verified live against www.10bis.co.il on 11.11.2026. **Every value is fake.** These files were written by hand from the key names, types and formats seen in real responses; they are not edited captures, so no real barcode, order id, name, address, card or token is in them.

| File | Call |
| --- | --- |
| `request-code-v2.json` | `POST www.10bis.co.il/NextApi/GetUserAuthenticationDataAndSendAuthenticationCodeToUser_V2` |
| `user-transactions-report.json` | `POST www.10bis.co.il/NextApi/UserTransactionsReport` (`dateBias: 0`) |
| `get-user-vouchers.json` | `GET api.10bis.co.il/api/v1/VoucherCards/GetUserVouchers?restaurantId=26698` |
| `get-user-vouchers-missing-restaurant-400.json` | the same call without `restaurantId` (HTTP 400) |
| `api-unauthorized.json` | any `api.10bis.co.il` call without a valid session. Comes with **HTTP 200**. This one is the real body, captured with no one signed in |
| `order-detail-unused.json` | `GET api.10bis.co.il/api/v2/Orders/{orderId}` — voucher not used |
| `order-detail-used.json` | the same call — voucher used |
| `get-order-barcode.json` | `GET www.10bis.co.il/NextApi/GetOrderBarcode?…&orderId=…&resId=26698` |

What is real: key names, key order, value types, date formats, enum values (`websiteorder`, `terminal`, `Moneycard`, `Creditcard`, `InProcess`, `Voucher`, `SUPERSAL`, `SubTotal`, `TotalToCharge`), the Shufersal ids (restaurant `26698`, ₪15 dish `6552646`, category `278344`), barcode length (20 digits) and the barcode image URL pattern.

What is a guess: values of fields our client ignores (`review`, `privateAddressOrdersCount`, `restaurantPhone`, single-digit counters), and whether `/Date(ms)/` in the report is UTC — the fixtures assume it is. Prefer `orderDateStr` + `orderTimeStr`, or `orderPlacementDateTime` (epoch seconds, UTC, verified) from the order detail.

The three vouchers are consistent across files: orders `900000001` and `900000002` appear in the report and in the voucher list; `900000001` is the unused detail and the barcode call; `900000003` is a used voucher, so it is absent from the list.

Raw captures, if ever needed, go in `fixtures/raw/`, which is git-ignored.
