# Payments

The Payments resource is at the heart of the Malipopay SDK. It lets you collect mobile money from customers, disburse funds to recipients, create payment links, verify transaction status, and more.

All payment methods are accessed via `malipopay.payments()`.

## Mobile Money Collection

Collection triggers a USSD push to the customer's phone. The customer confirms the payment on their handset, and Malipopay processes the transaction.

### Supported Providers

| Provider   | `provider` value | Network       |
|------------|------------------|---------------|
| M-Pesa     | `Vodacom`        | Vodacom       |
| Airtel Money | `Airtel`       | Airtel        |
| Mixx by Yas  | `Tigo`         | Tigo (MIC)    |
| Halopesa   | `Halotel`        | Halotel       |
| T-Pesa     | `TTCL`           | TTCL          |

### Basic Collection

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.exceptions.MalipopayException;

import java.util.HashMap;
import java.util.Map;

Malipopay malipopay = new Malipopay("your-api-key");

try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", 15000);
    params.put("phoneNumber", "255754123456");
    params.put("provider", "Vodacom");

    Map<String, Object> result = (Map<String, Object>) malipopay.payments().collect(params).getData();

    System.out.println("Reference: " + result.get("reference"));
    System.out.println("Status: " + result.get("status"));
} catch (MalipopayException e) {
    System.err.println("Payment failed: " + e.getMessage());
}
```

### Collection with Metadata

Attach additional data for your own record-keeping:

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 50000);
params.put("phoneNumber", "255678901234");
params.put("provider", "Airtel");
params.put("description", "Monthly subscription - Premium Plan");
params.put("reference", "SUB-2024-00123");

Map<String, Object> metadata = new HashMap<>();
metadata.put("customer_id", "cust_abc123");
metadata.put("plan", "premium");
params.put("metadata", metadata);

Map<String, Object> result = (Map<String, Object>) malipopay.payments().collect(params).getData();
```

### Collection for Each Provider

**M-Pesa (Vodacom)**

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 25000);
params.put("phoneNumber", "255712345678");
params.put("provider", "Vodacom");

malipopay.payments().collect(params);
```

**Airtel Money**

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 10000);
params.put("phoneNumber", "255784567890");
params.put("provider", "Airtel");

malipopay.payments().collect(params);
```

**Mixx by Yas (Tigo)**

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 7500);
params.put("phoneNumber", "255654321098");
params.put("provider", "Tigo");

malipopay.payments().collect(params);
```

**Halopesa (Halotel)**

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 3000);
params.put("phoneNumber", "255624567890");
params.put("provider", "Halotel");

malipopay.payments().collect(params);
```

**T-Pesa (TTCL)**

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 20000);
params.put("phoneNumber", "255412345678");
params.put("provider", "TTCL");

malipopay.payments().collect(params);
```

## Disbursement

Disbursement sends money from your Malipopay account to a mobile money wallet or bank account. Common use cases include salary payments, refunds, and agent commission payouts.

### Mobile Money Disbursement

```java
try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", 100000);
    params.put("phoneNumber", "255712345678");
    params.put("provider", "Vodacom");
    params.put("description", "Salary payment - March 2024");

    Map<String, Object> result = (Map<String, Object>) malipopay.payments().disburse(params).getData();

    System.out.println("Disbursement reference: " + result.get("reference"));
} catch (MalipopayException e) {
    System.err.println("Disbursement failed: " + e.getMessage());
}
```

### Bank Disbursement

Send money to a bank account (CRDB, NMB, etc.):

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 500000);
params.put("accountNumber", "0150123456789");
params.put("bankCode", "CRDB");
params.put("description", "Vendor payment - Invoice #4521");

Map<String, Object> result = (Map<String, Object>) malipopay.payments().disburse(params).getData();
```

## Payment Verification

After initiating a collection, always verify the final status rather than assuming success:

```java
// Store the reference when collecting
String reference = (String) result.get("reference");

// Later, verify the payment
Map<String, Object> status = (Map<String, Object>) malipopay.payments().verify(reference).getData();

String paymentStatus = (String) status.get("status");

switch (paymentStatus) {
    case "SUCCESSFUL":
    case "PAID":
        System.out.println("Payment completed! Amount: TZS " + status.get("amount"));
        // Activate the service, mark order as paid, etc.
        break;
    case "FAILED":
    case "REJECTED":
    case "CUSTOMER_REJECTED":
    case "CANCELLED":
    case "EXPIRED":
        System.out.println("Payment did not go through: " + paymentStatus);
        break;
    default:
        // Still open: the customer can still pay. Check again later, do not collect again.
        System.out.println("Waiting for customer to confirm...");
        break;
}
```

### Payment Statuses

| Status | Meaning |
| ------ | ------- |
| `SUCCESSFUL`, `PAID` | The money arrived |
| `PARTIAL` | Part of the amount arrived, the rest can still be paid |
| `PENDING`, `PROCESSING`, `PROCESSED`, `APPROVED` | Still open: the customer can still pay, or the payout is on its way |
| `AWAITING_APPROVAL` | Waiting for someone in your business to approve it |
| `SUSPENDED` | Paused by your business |
| `FAILED`, `REJECTED`, `CUSTOMER_REJECTED`, `CANCELLED`, `EXPIRED` | Closed without payment |

Treat a status you do not know as still open, and do not collect again because of it.

### Get Payment by Reference

Retrieve the full payment record:

```java
Map<String, Object> payment = (Map<String, Object>) malipopay.payments().get("PAY-2024-00123").getData();
```

## Payment Links

Create a hosted checkout page that you share with customers via SMS, email, or WhatsApp:

```java
Map<String, Object> params = new HashMap<>();
params.put("amount", 75000);
params.put("description", "Annual gym membership");
params.put("customerName", "Juma Hamisi");
params.put("customerPhone", "255712345678");

Map<String, Object> link = (Map<String, Object>) malipopay.payments().createLink(params).getData();

System.out.println("Send to customer: " + link.get("paymentUrl"));
```

## Retry Failed Collections

If a collection has failed, you can send the prompt again without creating a new payment. Check its status first: a payment that is still pending can still be paid, and another prompt could make the customer pay twice. A timeout on your side does not mean the payment failed.

```java
try {
    Map<String, Object> result = (Map<String, Object>) malipopay.payments().retry("PAY-2024-00456").getData();
    System.out.println("Retry initiated: " + result.get("status"));
} catch (MalipopayException e) {
    System.err.println("Retry failed: " + e.getMessage());
}
```

> **One case to know about.** If the connection closes before any answer arrives, Java's own HTTP client sends this call once more by itself. It does so for every GET, and `retry()` is a GET. The customer can then get two prompts for the same payment. Collections and payouts are not affected.

> **When to retry vs. create new:** Use `retry()` when the original payment is in the `FAILED` status. If the payment was `CANCELLED` by the customer, create a new collection so they get a fresh USSD prompt.

## Listing and Searching Payments

### List All Payments

```java
Map<String, Object> payments = (Map<String, Object>) malipopay.payments().list().getData();

List<Map<String, Object>> items = (List<Map<String, Object>>) payments.get("docs");
for (Map<String, Object> payment : items) {
    System.out.println(payment.get("reference") + " - TZS " + payment.get("amount") + " - " + payment.get("status"));
}
```

### List with Filters

```java
Map<String, Object> filters = new HashMap<>();
filters.put("page", 1);
filters.put("limit", 25);
filters.put("status", "SUCCESSFUL");
filters.put("dateFrom", "2024-01-01");
filters.put("dateTo", "2024-01-31");

Map<String, Object> payments = (Map<String, Object>) malipopay.payments().list(filters).getData();
```

### Search Payments

```java
Map<String, Object> query = new HashMap<>();
query.put("phone", "255712345678");

Map<String, Object> results = (Map<String, Object>) malipopay.payments().search(query).getData();

// Search by date range
Map<String, Object> dateQuery = new HashMap<>();
dateQuery.put("dateFrom", "2024-01-01");
dateQuery.put("dateTo", "2024-01-31");

Map<String, Object> dateResults = (Map<String, Object>) malipopay.payments().search(dateQuery).getData();
```

## Typical Collection Flow

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.MalipopayConfig;
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.exceptions.ValidationException;

import java.util.HashMap;
import java.util.Map;

Malipopay malipopay = new Malipopay("your-api-key");

// 1. Initiate the collection
String reference;
try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", 30000);
    params.put("phoneNumber", "255712345678");
    params.put("provider", "Vodacom");
    params.put("description", "Order #1234");

    Map<String, Object> result = (Map<String, Object>) malipopay.payments().collect(params).getData();
    reference = (String) result.get("reference");
    // Store reference in your database

} catch (ValidationException e) {
    System.err.println("Validation error: " + e.getMessage());
    return;
} catch (MalipopayException e) {
    System.err.println("Failed to initiate: " + e.getMessage());
    return;
}

// 2. Set up a webhook (see webhooks.md) OR poll for the status:

// 3. Verify the payment
Map<String, Object> status = (Map<String, Object>) malipopay.payments().verify(reference).getData();

if (List.of("SUCCESSFUL", "PAID").contains(status.get("status"))) {
    // Mark order as paid, send receipt, etc.
}
```

> **Best practice:** Don't poll in a loop. Use [webhooks](webhooks.md) to receive real-time notifications when a payment completes, fails, or times out.
