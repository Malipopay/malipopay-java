# Error Handling

The Malipopay Java SDK uses exceptions to signal errors. Every exception extends the base `MalipopayException` class, so you can catch all SDK errors in one place or handle specific types individually.

## Exception Hierarchy

```
MalipopayException (extends RuntimeException)
  |-- AuthenticationException    (HTTP 401)
  |-- PermissionException        (HTTP 403)
  |-- NotFoundException          (HTTP 404)
  |-- ValidationException        (HTTP 422)
  |-- RateLimitException         (HTTP 429)
  |-- ApiException               (HTTP 5xx)
  |-- ConnectionException        (network/timeout)
```

All exception classes live under `tz.co.malipopay.exceptions`.

## Catching All Errors

The simplest approach -- catch `MalipopayException` to handle any SDK error:

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.exceptions.MalipopayException;

Malipopay malipopay = new Malipopay("your-api-key");

try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", 15000);
    params.put("phone", "255712345678");
    params.put("provider", "Vodacom");

    Map<String, Object> result = malipopay.payments().collect(params);
} catch (MalipopayException e) {
    System.err.println("Error: " + e.getMessage());
    System.err.println("HTTP status: " + e.getStatusCode());
}
```

## Handling Specific Exceptions

### AuthenticationException (401)

Thrown when your API key is invalid, expired, or missing.

```java
import tz.co.malipopay.exceptions.AuthenticationException;

try {
    malipopay.payments().collect(params);
} catch (AuthenticationException e) {
    // API key is wrong -- don't retry, fix the key
    System.err.println("Auth failed: " + e.getMessage());
    // Alert your team -- key may have been rotated
}
```

**Common causes:**
- Using a UAT key against production (or vice versa).
- The API key was regenerated in the dashboard.
- The `apiToken` header is missing or malformed.

### PermissionException (403)

Thrown when your API key is valid but lacks permission for the action.

```java
import tz.co.malipopay.exceptions.PermissionException;

try {
    malipopay.payments().disburse(params);
} catch (PermissionException e) {
    System.err.println("Permission denied: " + e.getMessage());
    // Contact Malipopay to enable disbursement
}
```

### NotFoundException (404)

Thrown when the resource doesn't exist.

```java
import tz.co.malipopay.exceptions.NotFoundException;

try {
    malipopay.payments().get("PAY-DOES-NOT-EXIST");
} catch (NotFoundException e) {
    System.err.println("Not found: " + e.getMessage());
}
```

### ValidationException (422)

Thrown when request parameters are invalid. Provides access to field-level errors:

```java
import tz.co.malipopay.exceptions.ValidationException;

try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", -500);
    params.put("phone", "07123");
    params.put("provider", "InvalidNetwork");

    malipopay.payments().collect(params);
} catch (ValidationException e) {
    System.err.println("Validation failed: " + e.getMessage());

    Map<String, String> fields = e.getFields();
    if (fields != null) {
        fields.forEach((field, message) ->
            System.err.println("  " + field + ": " + message)
        );
    }
}
```

### RateLimitException (429)

Thrown when you've sent too many requests.

```java
import tz.co.malipopay.exceptions.RateLimitException;

try {
    malipopay.payments().collect(params);
} catch (RateLimitException e) {
    System.err.println("Rate limited: " + e.getMessage());
    // Put the order back in your queue and send it after 60 seconds
}
```

### ApiException (5xx)

Thrown when the Malipopay server encounters an internal error. The payment may still have been created, so [check before you send it again](#when-a-payment-call-gets-no-clear-answer).

```java
import tz.co.malipopay.exceptions.ApiException;

try {
    malipopay.payments().collect(params);
} catch (ApiException e) {
    System.err.println("Server error: " + e.getMessage());
    // The payment may exist: check before sending again
}
```

### ConnectionException

Thrown when the SDK gets no answer from the API: DNS failure, timeout, SSL error, etc. After a timeout the payment may exist, so [check before you send it again](#when-a-payment-call-gets-no-clear-answer).

```java
import tz.co.malipopay.exceptions.ConnectionException;

try {
    malipopay.payments().collect(params);
} catch (ConnectionException e) {
    System.err.println("Network error: " + e.getMessage());
    // The payment may exist: check before sending again
}
```

## Comprehensive Try/Catch Pattern

For production code, handle from most specific to least specific:

```java
import tz.co.malipopay.exceptions.*;

try {
    Map<String, Object> params = new HashMap<>();
    params.put("amount", 30000);
    params.put("phone", "255712345678");
    params.put("provider", "Vodacom");

    Map<String, Object> result = malipopay.payments().collect(params);
    System.out.println("Payment initiated: " + result.get("reference"));

} catch (ValidationException e) {
    System.err.println("Invalid input: " + e.getMessage());
    if (e.getFields() != null) {
        e.getFields().forEach((f, m) -> System.err.println("  - " + f + ": " + m));
    }

} catch (AuthenticationException e) {
    System.err.println("Authentication failed. Check your API key.");

} catch (PermissionException e) {
    System.err.println("Permission denied: " + e.getMessage());

} catch (NotFoundException e) {
    System.err.println("Not found: " + e.getMessage());

} catch (RateLimitException e) {
    System.err.println("Rate limited. Wait 60 seconds.");

} catch (ApiException e) {
    System.err.println("Server error: " + e.getMessage());

} catch (ConnectionException e) {
    System.err.println("Network error: " + e.getMessage());

} catch (MalipopayException e) {
    System.err.println("Unexpected error: " + e.getMessage());
}
```

## When a Payment Call Gets No Clear Answer

A `ConnectionException` (timeout or lost connection) or an `ApiException` (5xx) does not mean the payment failed. Malipopay may have created it and sent the prompt. Sending it again can make a second payment, so look first:

```java
// Your own reference, saved before you call. It is how you find the payment again.
String reference = "ORDER-5678";

Map<String, Object> params = new HashMap<>();
params.put("reference", reference);
params.put("amount", 25000);
params.put("phone", "255712345678");
params.put("provider", "Vodacom");

try {
    malipopay.payments().collect(params);
} catch (ConnectionException | ApiException e) {
    // No clear answer. Look before sending again.
    ApiResponse<Object> found = malipopay.payments().search(Map.of("customerReference", reference));
    // A payment is there (docs in found.getData() is not empty): follow its status. Do not collect again.
    // Nothing is there: wait a minute, look once more, then send it again.
}
```

Two things make this work:

- **Send your own `reference` with every payment**, unique for each order, and save it before the call. Malipopay stores it as `customerReference`. It is a label for finding the payment; it does not stop a second one.
- **Check the status before you act.** A payment that is still pending can be paid at any moment.

For a payout, look at its status before you approve or send it again.

## What to Do After Each Exception

The SDK repeats reads by itself, up to 3 times. Calls that create, send or change something are always sent once. [`retries`](configuration.md#automatic-retries) changes the number for reads only.

| Exception | Send the payment again? |
|-----------|-------------------------|
| `AuthenticationException` | No. Fix your API key. |
| `NotFoundException` | No. Check the ID or reference. |
| `ValidationException` | After you fix the request parameters. |
| `RateLimitException` | After 60 seconds. The limit refuses a request before any payment is made. On `payments().retry`, it means a prompt is already on its way: wait for its result. |
| `ApiException` | Only after a check by reference shows no payment. |
| `ConnectionException` | Only after a check by reference shows no payment. |

## Common Errors and Solutions

| Error Message | Cause | Solution |
|---------------|-------|----------|
| `Invalid API key` | Wrong or expired key | Regenerate in the dashboard |
| `Phone number must start with 255` | Wrong format | Use `255712345678`, not `0712345678` |
| `Amount must be at least 1000` | Amount too low | Check provider minimum |
| `Invalid provider` | Typo in provider | Use: `Vodacom`, `Airtel`, `Tigo`, `Halotel`, `TTCL` |
| `Insufficient balance` | Low account balance | Top up in the dashboard |
| `Request timeout` | API didn't respond in time | For a payment, check its status by reference first. Then increase the timeout |
