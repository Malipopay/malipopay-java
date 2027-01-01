# Webhooks

Webhooks let Malipopay push real-time notifications to your server when events happen -- a payment is confirmed, a payout fails, an invoice is paid. Instead of polling the API, you set up an endpoint and Malipopay sends an HTTP POST request with the event data.

## Setting Up a Webhook Endpoint

1. Sign in to the Malipopay dashboard at [app.malipopay.co.tz](https://app.malipopay.co.tz).
2. Navigate to **Settings > Webhooks**.
3. Enter your endpoint URL (e.g., `https://yourapp.co.tz/webhooks/malipopay`).
4. Select the events you want to receive.
5. Copy the **webhook secret** -- you'll use this to verify incoming requests.

> **Important:** Your endpoint must be publicly accessible over HTTPS. Malipopay will not deliver webhooks to `http://` URLs in production.

## Spring Boot Example

### Controller

```java
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.webhooks.Webhooks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/webhooks")
public class MalipopayWebhookController {

    @Value("${malipopay.webhook-secret}")
    private String webhookSecret;

    @PostMapping("/malipopay")
    public ResponseEntity<Map<String, Object>> handleWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Malipopay-Signature", defaultValue = "") String signature) {

        // 1. Verify the signature
        Webhooks webhooks = new Webhooks(webhookSecret);

        Map<String, Object> event;
        try {
            event = webhooks.constructEvent(payload, signature);
        } catch (MalipopayException e) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "Invalid signature"));
        }

        // 2. Act on it. If the work is slow, see the example below.
        String name = (String) event.get("event");
        Object reference = event.get("reference");
        switch (name) {
            case "payment.confirmed":
                // Also comes for a part payment. Payments.paidInFull is further down in this guide.
                long amount = ((Number) event.get("amount")).longValue(); // numbers arrive as Double
                if (Payments.paidInFull(event)) {
                    System.out.println("Paid in full: " + reference + ", TZS " + amount);
                } else {
                    System.out.println("Not paid in full: " + reference + ", TZS " + amount + ", " + event.get("status"));
                }
                break;
            case "payment.failed":
                System.out.println("Not paid: " + reference + ". " + event.get("message"));
                break;
            case "payment.refunded":
                System.out.println("Refunded: " + reference + ", TZS " + ((Number) event.get("amount")).longValue());
                break;
            case "payout.confirmed":
                System.out.println("Payout arrived: " + reference);
                break;
            case "payout.failed":
                // Look at the payout before anyone sends it again.
                System.out.println("Payout failed: " + reference + ". " + event.get("message"));
                break;
            default:
                System.out.println("Nothing to do for " + name);
        }

        return ResponseEntity.ok(Map.of("received", true));
    }
}
```

### Application Configuration

In `application.yml`:

```yaml
malipopay:
  api-key: ${MALIPOPAY_API_KEY}
  webhook-secret: ${MALIPOPAY_WEBHOOK_SECRET}
```

### Async Processing with Spring Events

For better performance, dispatch to a Spring event listener so the controller returns immediately:

```java
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.webhooks.Webhooks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/webhooks")
public class MalipopayWebhookController {

    private final ApplicationEventPublisher eventPublisher;
    private final Webhooks webhooks;

    public MalipopayWebhookController(
            ApplicationEventPublisher eventPublisher,
            @Value("${malipopay.webhook-secret}") String webhookSecret) {
        this.eventPublisher = eventPublisher;
        this.webhooks = new Webhooks(webhookSecret);
    }

    @PostMapping("/malipopay")
    public ResponseEntity<Map<String, Object>> handleWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Malipopay-Signature", defaultValue = "") String signature) {

        Map<String, Object> event;
        try {
            event = webhooks.constructEvent(payload, signature);
        } catch (MalipopayException e) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid signature"));
        }

        // Publish the event -- listeners process it asynchronously
        eventPublisher.publishEvent(new MalipopayWebhookEvent(event));

        return ResponseEntity.ok(Map.of("received", true));
    }
}
```

```java
// Event class
import java.util.Map;

public class MalipopayWebhookEvent {
    private final Map<String, Object> message;

    public MalipopayWebhookEvent(Map<String, Object> message) {
        this.message = message;
    }

    public Map<String, Object> message() {
        return message;
    }
}
```

```java
// Async listener
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class MalipopayEventListener {

    @Async
    @EventListener
    public void onWebhookReceived(MalipopayWebhookEvent event) {
        Map<String, Object> message = event.message();
        String name = (String) message.get("event");

        switch (name) {
            case "payment.confirmed":
                // Also comes for a part payment. Payments.paidInFull is further down in this guide.
                if (Payments.paidInFull(message)) {
                    System.out.println("Paid in full: " + message.get("reference"));
                } else {
                    System.out.println("Not paid in full: " + message.get("reference"));
                }
                break;
            case "payment.failed":
                System.out.println("Not paid: " + message.get("reference"));
                break;
            default:
                System.out.println("Nothing to do for " + name);
        }
    }
}
```

## Raw Servlet Example

If you're not using Spring Boot:

```java
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.webhooks.Webhooks;

import javax.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class MalipopayWebhookServlet extends HttpServlet {

    private static final String WEBHOOK_SECRET = System.getenv("MALIPOPAY_WEBHOOK_SECRET");

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        // 1. Read the raw body
        String payload = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        String signature = req.getHeader("X-Malipopay-Signature");
        if (signature == null) {
            signature = "";
        }

        // 2. Verify the signature
        Webhooks webhooks = new Webhooks(WEBHOOK_SECRET);

        Map<String, Object> event;
        try {
            event = webhooks.constructEvent(payload, signature);
        } catch (MalipopayException e) {
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.getWriter().write("{\"error\": \"Invalid signature\"}");
            return;
        }

        // 3. Respond 200 immediately
        resp.setStatus(HttpServletResponse.SC_OK);
        resp.setContentType("application/json");
        resp.getWriter().write("{\"received\": true}");

        // 4. Act on it
        String name = (String) event.get("event");
        Object reference = event.get("reference");
        switch (name) {
            case "payment.confirmed":
                // Also comes for a part payment. Payments.paidInFull is further down in this guide.
                long amount = ((Number) event.get("amount")).longValue(); // numbers arrive as Double
                if (Payments.paidInFull(event)) {
                    System.out.println("Paid in full: " + reference + ", TZS " + amount);
                } else {
                    System.out.println("Not paid in full: " + reference + ", TZS " + amount + ", " + event.get("status"));
                }
                break;
            case "payment.failed":
                System.out.println("Not paid: " + reference + ". " + event.get("message"));
                break;
            case "payment.refunded":
                System.out.println("Refunded: " + reference + ", TZS " + ((Number) event.get("amount")).longValue());
                break;
            case "payout.confirmed":
                System.out.println("Payout arrived: " + reference);
                break;
            case "payout.failed":
                // Look at the payout before anyone sends it again.
                System.out.println("Payout failed: " + reference + ". " + event.get("message"));
                break;
            default:
                System.out.println("Nothing to do for " + name);
        }
    }
}
```

## Signature Verification

The `Webhooks` class checks that a request comes from Malipopay, using HMAC-SHA256. Give it the `X-Malipopay-Signature` header as it arrives: `sha256=` and then the signature.

**Use the body exactly as it arrived.** The signature is over those bytes. A body that was read into an object and written out again can differ in a space or in the order of the fields, and is then refused.

```java
Webhooks webhooks = new Webhooks("whsec_your_webhook_secret");

try {
    Map<String, Object> event = webhooks.constructEvent(rawBody, signatureHeader);
    System.out.println(event.get("event") + " for " + event.get("reference"));
} catch (MalipopayException e) {
    return 401; // The signature is wrong: refuse the request
}
```

Never skip verification, even during development.

### When you change the webhook secret

If the old and the new secret work side by side for a time, every message carries two signatures:

| Header | Made with |
| --- | --- |
| `X-Malipopay-Signature` | the old secret |
| `X-Malipopay-Signature-New` | the new secret |

After that time there is only `X-Malipopay-Signature`, made with the new secret. The SDK checks the one header you hand it. To change over without losing a message, check `X-Malipopay-Signature` with the secret you have now. If it does not fit and the second header is there, check that one with the same secret. Refuse the message when neither fits.

## Event Types

The name is in `event`:

| Event | When |
| --- | --- |
| `payment.confirmed` | Money arrived. `status` is `SUCCESSFUL` or `PAID`, or `PARTIAL` when only part of the amount has arrived |
| `payment.failed` | A collection failed, was rejected, was cancelled or expired |
| `payment.refunded` | A collection was refunded or reversed, in whole or in part. `amount` is what went back: compare it with what was paid |
| `payout.approved` | A payout was approved. The money has not arrived yet |
| `payout.confirmed` | A payout arrived |
| `payout.failed` | A payout failed |
| `deposit.received` | You added money to your own wallet at a bank. It belongs to no order |
| `invoice.created`, `invoice.updated`, `invoice.paid`, `invoice.cancelled` | An invoice changed. The details are in `invoice` |
| `sms.delivered`, `sms.failed` | An SMS was delivered, or was not |

Nothing is sent while a payment is still waiting or being processed.

### What a message looks like

All fields are at the top level. There is no `data` field.

```json
{
  "timestamp": "20270101091530",
  "reference": "ML00001",
  "customerReference": "ORDER-1001",
  "amount": 45000,
  "merchantAccountId": "DUKA LA ASHA",
  "status": "SUCCESSFUL",
  "type": "CHARGE",
  "customer": {
    "firstname": "Asha",
    "lastname": "Juma",
    "phoneNumber": "255700000001",
    "mno": "Vodacom"
  },
  "transactionId": "MP270101000001",
  "payloadSignature": "de2e4295896f7563046781e041bf8b7ecfd8bbc6808f4366d832f43100e77317",
  "event": "payment.confirmed",
  "service": "Collection",
  "message": "The payment was received.",
  "code": 91000,
  "channel": "MOBILE",
  "collections": [
    {
      "channel": "MOBILE",
      "amount": 45000,
      "provider": "Vodacom"
    }
  ]
}
```

| Field | What it is |
| --- | --- |
| `event` | What happened. Use this to decide what to do |
| `reference` | Malipopay's reference for the payment |
| `customerReference` | Your own reference, when you sent one |
| `status` | The payment's status |
| `amount` | What has been paid so far, or what was sent or refunded. `0` when nothing was paid |
| `type` | The kind of payment, such as `CHARGE` (money in) or `PAYOUT` (money out). It is not the event |
| `message` | One sentence you can show to a person |
| `code` | The outcome as a number, the same for every network. `91051` means that the customer cancelled |
| `channel`, `collections` | Money in only: how it was paid |

### Is the order paid in full?

`payment.confirmed` also comes when only part of the amount has arrived. So check two things before you hand over anything: `status` is `SUCCESSFUL` or `PAID`, and `amount` is at least what the order costs.

```java
import java.util.Map;

public class Payments {

    /** True when the whole order is paid. */
    public static boolean paidInFull(Map<String, Object> event) {
        Long total = Orders.total((String) event.get("customerReference")); // from your own records
        boolean paid = "SUCCESSFUL".equals(event.get("status")) || "PAID".equals(event.get("status"));
        return paid && total != null && ((Number) event.get("amount")).doubleValue() >= total;
    }
}
```

`Orders.total` is your own function: what the order costs in your own records. Do not take the price from the message. `amount` is everything that has come in through Malipopay so far, not only the last part. If you also took cash for the order, it is not in `amount`: look at that order yourself.

### If you used version 1.1.0 or older

The old guide told you to take the details from `event.get("data")`, and to look for names such as `payment.completed`. Malipopay never sent those, so that code never saw a payment. Read the name from `event.get("event")`, and take `reference`, `amount` and `status` from the event itself.

To read an inner field such as the phone number:

```java
Map<?, ?> customer = (Map<?, ?>) event.get("customer");
Object phone = customer == null ? null : customer.get("phoneNumber");
```

## Best Practices

### Respond 200 First

Malipopay waits 30 seconds for a `2xx` answer. Without one, it sends the same message again, up to 5 times in all: after 1 minute, 5 minutes, 15 minutes and 1 hour. Return `200` immediately, then process asynchronously. In Spring Boot, use `@Async` event listeners or submit work to a thread pool. In a servlet, respond before processing.

### Handle the Same Message Twice

The same message can arrive more than once. Look at what you already stored before you act. Use `reference`, `event` and `amount` together: one payment can be paid in parts, or confirmed and refunded later, and every message carries the same reference.

```java
String key = event.get("reference") + "|" + event.get("event") + "|" + event.get("amount");

if (webhookRepository.existsByKey(key)) {
    return; // Already handled
}

processPayment(event);
webhookRepository.save(new ProcessedWebhook(key));
```

**Two copies can arrive at the same moment.** Then both find nothing stored. Take a lock on the `reference` while you handle a message, or write a unique key of `reference`, `event` and `amount` in the same database transaction as the change to the order.

**An old message can arrive late.** When a message comes again, it keeps the `timestamp` it was first made with, and that can be more than an hour ago. Store the `timestamp` of the last message you handled for each `reference`, and do not change the order for an older one. Otherwise a late `payment.confirmed` makes a refunded payment look paid.

### Handle Events You Do Not Know

New events may be added. The SDK hands them to you with their name in `event`, also when this version does not know them. Keep a `default` branch.

### Always Verify Signatures

Never skip signature verification, even in development.

### Log Everything

```java
logger.info("Webhook received: event={}, reference={}", event.get("event"), event.get("reference"));
```

### Use HTTPS

Production webhooks are only delivered to HTTPS endpoints. During development, use [ngrok](https://ngrok.com):

```bash
ngrok http 8080
# Use the generated https://xxxx.ngrok.io/webhooks/malipopay URL
```
