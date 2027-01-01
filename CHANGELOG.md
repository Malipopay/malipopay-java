# Changelog

## 1.2.0 (not released yet)

### Changed

- **A payment is now sent once.** Before, when Malipopay answered with an error or too late, the SDK sent the same payment up to three more times by itself. Each time could make another payment and put another prompt on the customer's phone. Now every call that creates, sends or changes something is sent once. Lists, searches and status checks are still repeated.
- `retries` no longer applies to payments; nothing to remove from your code. It sets how often a read is repeated, and nothing else. Our old examples showed it on clients that take payments, where every repeat could be a second payment.
- When a payment call gets no answer, the error now says that the payment may exist and that you should check its status by reference before trying again. It is still a `ConnectionException`.
- **A payment waits 65 seconds for an answer, and a read 30.** Our server gives up after 60 seconds, so 30 was too short to hear what happened to a payment. A timeout you set yourself still applies to every call.

### Fixed

- **Webhooks: the event's name is in `event`, and every field is at the top level.** The guide described a message that Malipopay never sent, with the details in `data` and names such as `payment.completed`. Code written from that guide never saw a payment. Read `event.get("event")`, `event.get("reference")`, `event.get("amount")` and `event.get("status")`. The names are `payment.confirmed`, `payment.failed`, `payment.refunded`, `payout.approved`, `payout.confirmed`, `payout.failed` and a few more in the [guide](docs/webhooks.md#event-types). An event this version does not know is handed to you too.
- **The signature check takes the header as it arrives.** Malipopay sends `X-Malipopay-Signature: sha256=<signature>`. The check knew only the part after `sha256=`, so it refused every real message. It now takes both forms. If your code takes `sha256=` off itself, it keeps working.
- **The SMS calls work.** They went to an address the server does not have, so every one of them failed.
- **Date filters work.** The server ignored the names we sent, so a list for one month held every month, and totals made from it were wrong. The SDK now sends `dateFrom` and `dateTo`. You can still write `from` and `to`, or the `startDate` and `endDate` of our old guide.
- **`page` works.** The server starts a list at a row number and does not look at `page`, so page 2 was page 1 again. The SDK now works out the row.

### Known

- If the connection closes before any answer arrives, Java's own HTTP client sends a GET once more. `payments().retry` is a GET, so the customer can then get two prompts for the same payment. Collections and payouts are not affected.

### Guides

- **Invoices: the guides and examples now use the names the server reads.** They said `unitPrice`, `dueDate`, `taxRate`, a customer id and `invoiceId`. The server does not read those, so it refuses an invoice made from the old guide. Use `unit_price`, `tax_code`, `due_date` and a `customer` with a phone number, and `invoice_no` to record a payment. Look for the old names in your code.
- **Calls that an API key cannot make yet are marked.** Sending money out, approvals, lists of customers and transactions, and a few more need a dashboard sign-in. The server answers a key with an error. They are listed in the [README](README.md#calls-that-need-a-dashboard-sign-in) and in each call's own comment.
- Fields that the server does not read are gone from the payment examples, such as `provider`, `currency` and `callbackUrl`. The network comes from the phone number, and the webhook address from your dashboard.
- **Check the status and the amount before you hand over anything.** `payment.confirmed` also comes when only part of the amount has arrived. Every example now does both checks, and compares with the price in your own records. Look for this in your code.
- The webhook guide says which header carries which signature while you change the webhook secret.
- **The payment statuses are the real ones.** A paid payment is `SUCCESSFUL` or `PAID`. The guides said `SUCCESS`, which no payment ever has, so a check for it never saw a paid payment. Look for it in your code.
- **The timeout is in milliseconds.** The guides said seconds. With `.timeout(30)` the SDK waits 30 milliseconds, so check your own setting.
- The configuration examples now use `new MalipopayConfig.Builder()`, which exists. They used `MalipopayConfig.builder()`, which does not.
- The advice to send a payment again after an error, and the example that collected in a loop, are gone. They are replaced by how to look a payment up first.
- The payer's number is `phoneNumber`. The guides said `phone`, which the server does not read. The SMS examples now use the fields the server reads too: `sender`, `phoneNumber`, `message` and `date`.
- The examples compile. They treated the answer as a map, but it is an `ApiResponse`: the map is in `getData()`. Classes and calls that the SDK does not have are gone.

## 1.1.0

- The brand is spelled Malipopay everywhere.

## 1.0.0

- First release.
