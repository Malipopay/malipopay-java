# Malipopay Java SDK

Official Java SDK for the [Malipopay](https://malipopay.co.tz) payment platform (Tanzania).

Requires **Java 11+**.

## Installation

### Maven

```xml
<dependency>
    <groupId>tz.co.malipopay</groupId>
    <artifactId>malipopay-java</artifactId>
    <version>1.2.0</version>
</dependency>
```

### Gradle

```groovy
implementation 'tz.co.malipopay:malipopay-java:1.2.0'
```

## Quick Start

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.ApiResponse;

import java.util.Map;

Malipopay client = new Malipopay("your-api-key");

// Collect mobile money
ApiResponse<Object> response = client.payments().collect(Map.of(
    "amount", 5000,
    "phoneNumber", "255712345678",
    "reference", "ORDER-001"
));

System.out.println(response.getData());
```

## Configuration

```java
import tz.co.malipopay.MalipopayConfig;

MalipopayConfig config = new MalipopayConfig.Builder()
    .environment(MalipopayConfig.Environment.UAT)  // or PRODUCTION (default)
    .timeout(90000)          // ms, for every call (default: 30000 for a read, 65000 for a payment)
    .webhookSecret("whsec_xxx")
    .build();

Malipopay client = new Malipopay("your-api-key", config);
```

Reads (lists, searches, status checks) are repeated up to 3 times by themselves after a 5xx or a timeout, and a payment is always sent once, whatever you set. `retries` changes the number for reads only. See [Configuration](docs/configuration.md#automatic-retries).

You can also override the base URL directly:

```java
MalipopayConfig config = new MalipopayConfig.Builder()
    .baseUrl("https://custom-api.example.com")
    .build();
```

## Resources

### Payments

```java
// Collect from a phone
Map<String, Object> payment = (Map<String, Object>) client.payments().collect(Map.of(
    "description", "Order #1234",
    "amount", 10000,
    "phoneNumber", "255712345678",
    "reference", "ORDER-1234"  // your own, so you can find the payment again
)).getData();

// What is the payment's status?
Map<String, Object> status = (Map<String, Object>) client.payments().verify("ML00001").getData();

// Find it by your own reference
Map<String, Object> found = (Map<String, Object>) client.payments().search(Map.of("customerReference", "ORDER-1234")).getData();

// A page where the customer pays
Map<String, Object> link = (Map<String, Object>) client.payments().createLink(Map.of("amount", 25000, "phoneNumber", "255712345678")).getData();
```

Amounts are whole shillings. Every field is in the [payments guide](docs/payments.md).

### Customers

```java
// The name the network has for a number
Map<String, Object> customer = (Map<String, Object>) client.customers().verify(Map.of("phoneNumber", "255712345678")).getData();

// A customer you have
Map<String, Object> known = (Map<String, Object>) client.customers().get("64a1b2c3d4e5f6a7b8c9d0e1").getData();
```

A customer is saved by itself when you collect from a number or make an invoice for one.

### Invoices

```java
Map<String, Object> invoice = (Map<String, Object>) client.invoices().create(Map.of(
    "type", "INVOICE",
    "customer", Map.of(
        "firstname", "John",
        "lastname", "Doe",
        "phoneNumber", "255712345678"
    ),
    "items", List.of(
        Map.of("name", "Web development", "description", "Web development", "quantity", 1, "unit_price", 500000, "tax_code", 1)),
    "due_date", "2027-05-01"
)).getData();

// Cash, or a transfer that did not come through Malipopay
client.invoices().recordPayment(Map.of(
    "invoice_no", "INV-0042",
    "amount", 500000,
    "channel", "CASH"
));
```

Every field is in the [invoice guide](docs/invoices.md).

### Products

```java
Map<String, Object> products = (Map<String, Object>) client.products().list().getData();
Map<String, Object> product = (Map<String, Object>) client.products().get("64a1b2c3d4e5f6a7b8c9d0e1").getData();
```

### Account

```java
client.account().reconciliation();
```

This call takes no filters: it returns the whole report.

### Calls that need a dashboard sign-in

These calls are in the SDK, but the server answers an API key with an error. They need a dashboard sign-in and are not open to API keys yet. Use the [dashboard](https://app.malipopay.co.tz) for now.

| Call | What it does |
| --- | --- |
| `payments().disburse` | Send money out |
| `payments().approve` | Approve a payout |
| `customers().create` | Add a customer |
| `customers().list` | List your customers |
| `customers().search` | Search your customers |
| `invoices().approveDraft` | Turn a draft into an invoice |
| `products().create` | Add a product |
| `transactions().list` | List transactions |
| `transactions().get` | One transaction |
| `transactions().search` | Search transactions |
| `account().transactions` | Account transactions |

### SMS

```java
client.sms().send(params);
client.sms().sendBulk(params);
client.sms().schedule(params);
```

### References

```java
client.references().banks();
client.references().currencies();
client.references().countries();
client.references().institutions();
```

## Webhooks

Verify and parse incoming webhook events:

```java
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.webhooks.Webhooks;

import java.util.Map;

Webhooks webhooks = new Webhooks("whsec_your_webhook_secret"); // or client.webhooks()

try {
    // The body exactly as it arrived, and the X-Malipopay-Signature header.
    Map<String, Object> event = webhooks.constructEvent(rawBody, signatureHeader);
    System.out.println(event.get("event") + " for " + event.get("reference"));
} catch (MalipopayException e) {
    return 401; // The signature is wrong: refuse the request
}
```

Before you hand over anything, check `status` and `amount`: `payment.confirmed` also comes when only part of the amount has arrived. The event names, the fields and a full example are in the [webhook guide](docs/webhooks.md).

## Error Handling

The SDK throws typed exceptions for different error scenarios:

```java
import tz.co.malipopay.exceptions.*;

try {
    client.payments().collect(params);
} catch (AuthenticationException e) {
    // 401 - Invalid API key
} catch (ValidationException e) {
    // 422 - Invalid parameters
} catch (NotFoundException e) {
    // 404 - Resource not found
} catch (RateLimitException e) {
    // 429 - Too many requests
} catch (ApiException e) {
    // 5xx - Server error. A payment may exist: check its status first
} catch (ConnectionException e) {
    // No answer. A payment may exist: check its status first
} catch (MalipopayException e) {
    // Any other Malipopay error
    System.err.println("Status: " + e.getStatusCode());
    System.err.println("Code: " + e.getCode());
    System.err.println("Details: " + e.getDetails());
}
```

## Environments

| Environment | Base URL |
|---|---|
| Production | `https://core-prod.malipopay.co.tz` |
| UAT | `https://core-uat.malipopay.co.tz` |

## License

MIT - Lockwood Technology Ltd


---

## See Also

| SDK | Install |
|-----|---------|
| [Node.js](https://github.com/Malipopay/malipopay-node) | `npm install malipopay` |
| [Python](https://github.com/Malipopay/malipopay-python) | `pip install malipopay` |
| [PHP](https://github.com/Malipopay/malipopay-php) | `composer require malipopay/malipopay-php` |
| [Java](https://github.com/Malipopay/malipopay-java) | Maven / Gradle |
| [.NET](https://github.com/Malipopay/malipopay-dotnet) | `dotnet add package Malipopay` |
| [Ruby](https://github.com/Malipopay/malipopay-ruby) | `gem install malipopay` |

[API Reference](https://developers.malipopay.co.tz) | [OpenAPI Spec](https://github.com/Malipopay/malipopay-openapi) | [Test Scenarios](https://github.com/Malipopay/malipopay-sdk-tests)

