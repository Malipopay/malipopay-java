# Customers

A customer is saved by itself when you collect from a phone number or make an invoice for one. You do not have to add it first.

## Check a phone number

Gives the name the network has for the number. If you have no customer with this number yet, it is saved as one.

```java
import tz.co.malipopay.Malipopay;

import java.util.List;
import java.util.Map;

Malipopay malipopay = new Malipopay(System.getenv("MALIPOPAY_API_KEY"));

Map<String, Object> customer = (Map<String, Object>) malipopay.customers().verify(Map.of("phoneNumber", "255712345678")).getData();

System.out.println(customer.get("firstname"));
System.out.println(customer.get("lastname"));
System.out.println(customer.get("mno")); // the mobile network
```

When the network gives no name, the answer is a customer called `Malipo` `Pay`, with `business_name` set to `Malipopay`. That means "name not known", so do not show it as the customer's name.

## Get a customer

```java
// By the id Malipopay gave it
Map<String, Object> customer = (Map<String, Object>) malipopay.customers().get("64a1b2c3d4e5f6a7b8c9d0e1").getData();
```

You only get customers of your own business.

| Field | |
| --- | --- |
| `_id` | The customer's id |
| `customer_no` | The customer's number |
| `firstname`, `lastname` | The name |
| `business_name` | The business's name, if there is one |
| `phoneNumber` | Like `255712345678` |
| `mno` | The mobile network |
| `email` | If there is one |

## Calls that need a dashboard sign-in

These calls are in the SDK, but the server answers an API key with an error. They need a dashboard sign-in and are not open to API keys yet. Use the [dashboard](https://pay.malipopay.co.tz) for now.

| Call | What it does |
| --- | --- |
| `customers().create` | Add a customer |
| `customers().list` | List your customers |
| `customers().search` | Search your customers |

## Next

- [Payments](./payments.md): collect from a customer
- [Invoices](./invoices.md): bill a customer
