# Invoices

Bill a customer, and record what they pay you.

## Make an invoice

```java
import tz.co.malipopay.Malipopay;

import java.util.List;
import java.util.Map;

Malipopay malipopay = new Malipopay(System.getenv("MALIPOPAY_API_KEY"));

Map<String, Object> invoice = (Map<String, Object>) malipopay.invoices().create(Map.of(
    "type", "INVOICE",  // leave it out to make a draft
    "customer", Map.of(
        "firstname", "Juma",
        "lastname", "Bakari",
        "phoneNumber", "255712345678"
    ),
    "items", List.of(
        Map.of("name", "Website", "description", "Website development", "quantity", 1, "unit_price", 2000000, "tax_code", 1),
        Map.of("name", "Hosting", "description", "Hosting, per month", "quantity", 12, "unit_price", 50000, "tax_code", 1)),
    "due_date", "2027-02-15",
    "notes", "Thank you for your business"
)).getData();

System.out.println(invoice.get("invoice_no"));
System.out.println(invoice.get("total")); // worked out from the lines
System.out.println(invoice.get("amount_due"));
```

| Field | |
| --- | --- |
| `items` | Needed, at least one line |
| `customer` | `firstname`, `lastname`, `phoneNumber` and, if you like, `email` and `business_name`. Without a phone number it is a walk-in customer |
| `type` | `INVOICE`, or `DRAFT`, which is what you get without it |
| `due_date` | Like `2027-02-15`. Without it, an invoice follows your payment terms |
| `invoice_date`, `notes`, `footer`, `currency` | Optional. The currency is `TZS` unless you say otherwise |

Each line:

| Field | |
| --- | --- |
| `name` | Needed. The name of the product or service |
| `description` | Needed. This is the text on the invoice |
| `quantity` | Needed, more than zero |
| `unit_price` | Needed. It includes VAT, unless you add `price_includes_vat` with false |
| `tax_code` | Needed. The tax class: 1 to 5, for A to E |
| `item_code` | The number of a product in your catalogue (`product_no`). **Without it, the line is also saved as a new product in your catalogue**, with this name and price |
| `discount` | Optional, in shillings |

The names are written with `_`: `unit_price`, not `unitPrice`. The server works out the totals and the tax, so you do not send them.

An invoice above the limit your business has set waits for a second person. Its status is then `AWAITING_APPROVAL`.

## Record a payment

For money that did not come through Malipopay, such as cash or a bank transfer. **A payment on the invoice itself, through its own link or payment number, is recorded without you. Do not record it again.**

```java
malipopay.invoices().recordPayment(Map.of(
    "invoice_no", "INV-0042",  // or invoice_id
    "amount", 500000,
    "channel", "CASH",
    "reference", "RCPT-001"  // optional
));
```

A part of the amount is fine: the invoice then has `payment_status` `PARTIAL`, and it becomes `PAID` when nothing is left. An amount above what is owed is refused.

## Find invoices

```java
// By the id Malipopay gave it
Map<String, Object> invoice = (Map<String, Object>) malipopay.invoices().get("65b2c3d4e5f6a7b8c9d0e1f2").getData();

// The paid ones, page 2
Map<String, Object> paid = (Map<String, Object>) malipopay.invoices().list(Map.of(
    "payment_status", "PAID",
    "page", 2,
    "limit", 20
)).getData();
```

`list` also filters on `status`, `type` and `invoice_no`.

| Field | Values |
| --- | --- |
| `status` | `CREATED`, `DRAFT`, `AWAITING_APPROVAL`, `APPROVED`, `OPENED`, `VIEWED`, `OVERDUE`, `PAID`, `REJECTED`, `CUSTOMER_REJECTED`, `CANCELLED`, `FAILED` |
| `payment_status` | `UNPAID`, `PARTIAL`, `PAID` |

To hear it when an invoice is paid, use the `invoice.paid` [webhook](./webhooks.md).

## Calls that need a dashboard sign-in

These calls are in the SDK, but the server answers an API key with an error. They need a dashboard sign-in and are not open to API keys yet. Use the [dashboard](https://pay.malipopay.co.tz) for now.

| Call | What it does |
| --- | --- |
| `invoices().approveDraft` | Turn a draft into an invoice |

## Next

- [Payments](./payments.md): collect from a customer
- [Webhooks](./webhooks.md): hear it when an invoice is paid
