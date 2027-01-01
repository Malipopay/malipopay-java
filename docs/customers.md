# Customers

The Customers resource lets you create, retrieve, search, and verify customer records in Malipopay. Storing customers centrally means you can associate payments and invoices with known identities, avoid asking for phone numbers repeatedly, and build a clearer picture of your transaction history.

All customer methods are accessed via `malipopay.customers()`.

## Creating a Customer

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.exceptions.ValidationException;
import tz.co.malipopay.exceptions.MalipopayException;

import java.util.HashMap;
import java.util.Map;

Malipopay malipopay = new Malipopay("your-api-key");

try {
    Map<String, Object> params = new HashMap<>();
    params.put("firstname", "Juma");
    params.put("lastname", "Hamisi");
    params.put("phoneNumber", "255712345678");
    params.put("email", "juma.hamisi@example.com");
    params.put("address", "Mikocheni, Dar es Salaam");

    Map<String, Object> customer = (Map<String, Object>) malipopay.customers().create(params).getData();

    System.out.println("Customer created: " + customer.get("customerNo"));
} catch (ValidationException e) {
    System.err.println("Validation error: " + e.getMessage());
    System.err.println(e.getDetails());
} catch (MalipopayException e) {
    System.err.println("Error: " + e.getMessage());
}
```

### Why Create Customers?

You can collect payments without creating a customer record first -- just pass the phone number to `payments().collect()`. However, creating customers is useful when:

- You need to track payment history per person.
- You send recurring invoices and want to pre-fill recipient details.
- You want to verify a customer's mobile money identity before charging them.
- Your business has a CRM and you want a single customer ID that ties your system to Malipopay.

## Retrieving a Customer

### By ID

```java
Map<String, Object> customer = (Map<String, Object>) malipopay.customers().get("64a1b2c3d4e5f6a7b8c9d0e1").getData();
System.out.println(customer.get("firstname") + " - " + customer.get("phoneNumber"));
```

### By Phone Number

```java
Map<String, Object> found = (Map<String, Object>) malipopay.customers()
        .search(Map.of("phoneNumber", "255712345678")).getData();
```

## Listing Customers

```java
// List all customers (paginated)
Map<String, Object> customers = (Map<String, Object>) malipopay.customers().list().getData();

List<Map<String, Object>> items = (List<Map<String, Object>>) customers.get("docs");
for (Map<String, Object> customer : items) {
    System.out.println(customer.get("customerNo") + " - " + customer.get("firstname"));
}

// With pagination
Map<String, Object> filters = new HashMap<>();
filters.put("page", 2);
filters.put("limit", 50);

Map<String, Object> page2 = (Map<String, Object>) malipopay.customers().list(filters).getData();
```

## Searching Customers

Search across customer name, phone number, email, or customer number:

```java
Map<String, Object> query = new HashMap<>();
query.put("query", "Juma");

Map<String, Object> results = (Map<String, Object>) malipopay.customers().search(query).getData();

for (Map<String, Object> customer : (List<Map<String, Object>>) results.get("docs")) {
    System.out.println(customer.get("firstname") + " (" + customer.get("phoneNumber") + ")");
}
```

## Verifying a Customer

Verification checks whether a phone number is registered on a mobile money network and returns the registered name. This helps you confirm legitimacy before charging:

```java
try {
    Map<String, Object> verification = (Map<String, Object>) malipopay.customers().verify(Map.of("phoneNumber", "255712345678")).getData();

    System.out.println("Registered name: " + verification.get("name"));
    System.out.println("Network: " + verification.get("provider"));
} catch (MalipopayException e) {
    System.err.println("Verification failed: " + e.getMessage());
}
```

### When to Verify

- **Before first payment:** Make sure the customer is reachable on mobile money.
- **During onboarding:** Show the registered name and ask for confirmation -- builds trust.
- **Fraud prevention:** If the registered name doesn't match, investigate before processing.

## Complete Example: Onboarding Flow

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.exceptions.MalipopayException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

Malipopay malipopay = new Malipopay("your-api-key");
String phone = "255712345678";

// 1. Check if the customer already exists
Map<String, Object> found = (Map<String, Object>) malipopay.customers()
        .search(Map.of("phoneNumber", phone)).getData();
List<Map<String, Object>> existing = (List<Map<String, Object>>) found.get("docs");

if (!existing.isEmpty()) {
    System.out.println("Welcome back, " + existing.get(0).get("firstname") + "!");
} else {
    // 2. New customer -- verify their phone first
    try {
        System.out.println(malipopay.customers().verify(Map.of("phoneNumber", phone)).getData());
    } catch (MalipopayException e) {
        System.out.println("Could not verify phone number.");
    }

    // 3. Create the customer record
    Map<String, Object> params = new HashMap<>();
    params.put("firstname", "Juma");
    params.put("lastname", "Hamisi");
    params.put("phoneNumber", phone);
    params.put("email", "juma@example.com");

    Map<String, Object> customer = (Map<String, Object>) malipopay.customers().create(params).getData();
    System.out.println("Customer created: " + customer.get("customerNo"));
}

// 4. Collect a payment
Map<String, Object> paymentParams = new HashMap<>();
paymentParams.put("amount", 10000);
paymentParams.put("phoneNumber", phone);
paymentParams.put("provider", "Vodacom");

Map<String, Object> payment = (Map<String, Object>) malipopay.payments().collect(paymentParams).getData();
System.out.println("Payment initiated: " + payment.get("reference"));
```
