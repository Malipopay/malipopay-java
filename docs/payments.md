# Payments

Collect money from a customer's phone, share a payment link, and follow a payment until it is paid. Amounts are whole shillings: `15000` is TZS 15,000.

The SDK's calls that pay money out are not open to API keys yet. See [Calls that need a dashboard sign-in](#calls-that-need-a-dashboard-sign-in).

## Collect from a phone

Malipopay sends a prompt to the customer's phone, and the customer confirms it with their PIN. The network is worked out from the phone number, so you do not send it.

```java
import tz.co.malipopay.Malipopay;

import java.util.List;
import java.util.Map;

Malipopay malipopay = new Malipopay(System.getenv("MALIPOPAY_API_KEY"));

Map<String, Object> payment = (Map<String, Object>) malipopay.payments().collect(Map.of(
    "description", "Order #5678",
    "amount", 45000,
    "phoneNumber", "255712345678",
    "reference", "ORDER-5678"  // your own, so you can find the payment again
)).getData();

System.out.println(payment.get("reference")); // the payment's number at Malipopay
System.out.println(payment.get("status")); // still open: the customer has not confirmed yet
```

| Field | |
| --- | --- |
| `amount` | Needed. A number |
| `phoneNumber` | Needed. Like `255712345678`, without a `+` |
| `description` | What the payment is for |
| `reference` | Your own reference. It comes back as `customerReference` |
| `amountType` | `FULL`, `FIXED` or `FLEXIBLE` |

Your `reference` is a label. Two payments with the same one are two payments.

## Is it paid?

The payment is still open when the call returns. Wait for the [webhook](./webhooks.md): it arrives when the payment is paid or has failed. You can also ask:

```java
Map<String, Object> found = (Map<String, Object>) malipopay.payments().verify("ML00001").getData();
System.out.println(found.get("status"));
```

The statuses:

| Status | Meaning |
| ------ | ------- |
| `SUCCESSFUL`, `PAID` | The money arrived |
| `PARTIAL` | Part of the amount arrived, the rest can still be paid |
| `PENDING`, `PROCESSING`, `PROCESSED`, `APPROVED` | Still open: the customer can still pay, or the payout is on its way |
| `AWAITING_APPROVAL` | Waiting for someone in your business to approve it |
| `SUSPENDED` | Paused by your business |
| `FAILED`, `REJECTED`, `CUSTOMER_REJECTED`, `CANCELLED`, `EXPIRED` | Closed without payment |

Treat a status you do not know as still open, and do not collect again because of it.

### Wait for the answer in your own code

Useful in a script or a test. In your shop, use the webhook.

```java
static String waitForPayment(Malipopay malipopay, String reference, int seconds) throws InterruptedException {
    List<String> closed = List.of("FAILED", "REJECTED", "CUSTOMER_REJECTED", "CANCELLED", "EXPIRED");
    long deadline = System.currentTimeMillis() + seconds * 1000L;

    while (System.currentTimeMillis() < deadline) {
        Map<String, Object> found = (Map<String, Object>) malipopay.payments().verify(reference).getData();
        String status = (String) found.get("status");
        if (List.of("SUCCESSFUL", "PAID").contains(status)) {
            return "paid";
        }
        if (closed.contains(status)) {
            return "not paid";
        }
        Thread.sleep(5000);
    }

    return "still open"; // the customer can still pay: keep checking, do not collect again
}
```

**A payment that is still open is not a failed one.** The customer can still pay, so keep checking and do not collect again. The same goes for a timeout or a `504`: look for the payment by your own reference first. See [Error handling](./error-handling.md).

## Payment links

A link to a page where the customer pays. Send it by SMS, WhatsApp or email.

```java
Map<String, Object> link = (Map<String, Object>) malipopay.payments().createLink(Map.of(
    "amount", 50000,
    "phoneNumber", "255712345678",  // the customer's number, needed
    "description", "Annual membership",
    "reference", "MEMBER-0042"
)).getData();

System.out.println(link.get("link")); // the address to send
```

It takes the same fields as a collection.

## Send the prompt again

For a collection that has failed, for example because the customer was too late. **Check its status first:** a payment that is still open can still be paid, and a second prompt can make the customer pay twice.

```java
malipopay.payments().retry("ML00001");
```

> **One case to know about.** If the connection closes before any answer arrives, Java's own HTTP client sends this call once more by itself. It does so for every GET, and `retry()` is a GET. The customer can then get two prompts for the same payment. Collections and payouts are not affected.

## Find payments

```java
Map<String, Object> payment = (Map<String, Object>) malipopay.payments().get("ML00001").getData();
System.out.println(payment.get("status"));
```

```java
// By the reference you sent when you made the payment
Map<String, Object> found = (Map<String, Object>) malipopay.payments().search(Map.of("customerReference", "ORDER-5678")).getData();

// The paid ones of January, page 2
Map<String, Object> january = (Map<String, Object>) malipopay.payments().list(Map.of(
    "status", "SUCCESSFUL",
    "dateFrom", "2027-01-01",
    "dateTo", "2027-01-31",  // this day is included
    "page", 2,
    "limit", 50
)).getData();
for (Map<String, Object> payment : (List<Map<String, Object>>) january.get("docs")) {
    System.out.println(payment.get("reference") + " " + payment.get("status"));
}
```

`list` and `search` filter on `status`, `mode` (`CHARGE` or `PAYOUT`), `customerReference`, `reference`, `phone`, `fullName`, `network`, `dateFrom` and `dateTo`.

## Calls that need a dashboard sign-in

These calls are in the SDK, but the server answers an API key with an error. They need a dashboard sign-in and are not open to API keys yet. Use the [dashboard](https://pay.malipopay.co.tz) for now.

| Call | What it does |
| --- | --- |
| `payments().disburse` | Send money out |
| `payments().approve` | Approve a payout |

A payout you make in the dashboard does send its [webhook](./webhooks.md), so your system can follow it.

## Next

- [Webhooks](./webhooks.md): hear it the moment a payment is paid
- [Invoices](./invoices.md): bill a customer
- [Error handling](./error-handling.md): what to do when there is no clear answer
