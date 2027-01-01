# SMS

The SMS resource lets you send transactional and promotional messages to Tanzanian phone numbers. Use it for payment confirmations, OTPs, appointment reminders, marketing campaigns, and more.

All SMS methods are accessed via `malipopay.sms()`.

## Sending a Single SMS

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.exceptions.MalipopayException;

import java.util.HashMap;
import java.util.Map;

Malipopay malipopay = new Malipopay("your-api-key");

try {
    Map<String, Object> params = new HashMap<>();
    params.put("sender", "MYSHOP");
    params.put("phoneNumber", "255712345678");
    params.put("message", "Your payment of TZS 25,000 has been received. Reference: PAY-2024-00123. Thank you!");

    malipopay.sms().send(params);
    System.out.println("SMS sent");
} catch (MalipopayException e) {
    System.err.println("SMS failed: " + e.getMessage());
}
```

The fields:

| Field | Meaning |
|-------|---------|
| `sender` | Your registered sender ID |
| `phoneNumber` | The number, as `255xxxxxxxxx` |
| `message` | The text |

## Bulk SMS

Send the same message to several people in one call. `phoneNumber` is a list here, and the message can have up to 255 characters:

```java
Map<String, Object> params = new HashMap<>();
params.put("sender", "MYSERVICE");
params.put("phoneNumber", List.of("255712345678", "255754987654", "255678901234"));
params.put("message", "Reminder: Your subscription renews tomorrow. Make sure your M-Pesa has sufficient balance.");

malipopay.sms().sendBulk(params);
```

To send each person their own text, call `send()` once for each of them.

## Scheduled SMS

Send a message later. `phoneNumber` is a list here too, and `date` is the time in ISO 8601 format:

```java
Map<String, Object> params = new HashMap<>();
params.put("sender", "CLINIC");
params.put("phoneNumber", List.of("255712345678"));
params.put("message", "Good morning! Your appointment at Muhimbili Clinic is today at 10:00 AM.");
params.put("date", "2027-04-15T07:00:00+03:00");

malipopay.sms().schedule(params);
```

## Sender ID Guidelines

A sender ID is the name that appears as the "from" field on the recipient's phone. In Tanzania, sender IDs must follow TCRA rules:

- **Maximum 11 characters** -- alphanumeric, no spaces or special characters.
- **Must be registered** -- contact Malipopay support to register your sender ID.
- **Approval takes 1-3 business days** -- plan ahead.

Good sender IDs: `MYSHOP`, `CLINICTZ`, `BARAKA`, `PAYALERT`

Bad sender IDs: `My Shop` (spaces), `A_VERY_LONG_NAME` (too long), `$CASH$` (special characters)

## Complete Example: Payment Receipt via SMS

A receipt goes out when the money has arrived, not when you ask for it. Send it from your [webhook handler](webhooks.md), when the whole order is paid. `Payments.paidInFull` is in that guide: `payment.confirmed` also comes for a part payment.

```java
static void sendReceipt(Malipopay malipopay, Map<String, Object> event) {
    Map<?, ?> customer = (Map<?, ?>) event.get("customer");
    if (!Payments.paidInFull(event) || customer == null || customer.get("phoneNumber") == null) {
        return;
    }
    long amount = ((Number) event.get("amount")).longValue();

    Map<String, Object> params = new HashMap<>();
    params.put("sender", "MYSHOP");
    params.put("phoneNumber", customer.get("phoneNumber"));
    params.put("message", "Payment confirmed! TZS " + amount + " received. Ref: " + event.get("reference"));

    malipopay.sms().send(params);
}
```

## SMS Pricing

SMS pricing depends on your Malipopay plan and volume. Messages to all Tanzanian networks are supported. Check your dashboard under **Settings > SMS** for current rates and balance.

> **Tip:** Use the UAT environment to test SMS integration without incurring charges. UAT messages are simulated and won't be delivered to the phone.
