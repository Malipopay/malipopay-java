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
    "provider", "Vodacom",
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
// Initiate a payment
client.payments().initiate(params);

// Collect mobile money
client.payments().collect(params);

// Disburse funds
client.payments().disburse(params);

// Pay now
client.payments().payNow(params);

// Verify a payment
client.payments().verify("reference");

// Get payment by reference
client.payments().get("reference");

// List payments
client.payments().list();
client.payments().list(queryParams);

// Search payments
client.payments().search(queryParams);

// Approve a payment
client.payments().approve(params);

// Retry a failed payment
client.payments().retry("reference");

// Create a payment link
client.payments().createLink(params);
```

### Customers

```java
client.customers().create(params);
client.customers().list();
client.customers().get("customer-id");
client.customers().search(queryParams);
client.customers().verify(params);
```

### Invoices

```java
client.invoices().create(params);
client.invoices().list();
client.invoices().get("invoice-id");
client.invoices().recordPayment(params);
client.invoices().approveDraft(params);
```

### Products

```java
client.products().create(params);
client.products().list();
client.products().get("product-id");
```

### Transactions

```java
client.transactions().list();
client.transactions().get("transaction-id");
client.transactions().search(queryParams);
```

### Account

```java
client.account().transactions();
client.account().reconciliation();
```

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

