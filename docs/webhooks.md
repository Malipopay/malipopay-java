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
            // The header is sha256=<signature>. Take the first part off.
            event = webhooks.constructEvent(payload, signature.replaceFirst("^sha256=", ""));
        } catch (MalipopayException e) {
            return ResponseEntity.status(401)
                    .body(Map.of("error", "Invalid signature"));
        }

        // 2. Act on it. If the work is slow, see the example below.
        String name = (String) event.get("event");
        Object reference = event.get("reference");
        switch (name) {
            case "payment.confirmed":
                // status is PARTIAL when only part of the amount has arrived.
                // Your own reference is in customerReference. Numbers arrive as Double.
                long amount = ((Number) event.get("amount")).longValue();
                System.out.println("Paid: " + reference + ", TZS " + amount + ", " + event.get("status"));
                break;
            case "payment.failed":
                System.out.println("Not paid: " + reference + ". " + event.get("message"));
                break;
            case "payment.refunded":
                System.out.println("Refunded: " + reference);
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
            // The header is sha256=<signature>. Take the first part off.
            event = webhooks.constructEvent(payload, signature.replaceFirst("^sha256=", ""));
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
                // Update the order, send a receipt, etc.
                System.out.println("Paid: " + message.get("reference"));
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
            // The header is sha256=<signature>. Take the first part off.
            event = webhooks.constructEvent(payload, signature.replaceFirst("^sha256=", ""));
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
                // status is PARTIAL when only part of the amount has arrived.
                // Your own reference is in customerReference. Numbers arrive as Double.
                long amount = ((Number) event.get("amount")).longValue();
                System.out.println("Paid: " + reference + ", TZS " + amount + ", " + event.get("status"));
                break;
            case "payment.failed":
                System.out.println("Not paid: " + reference + ". " + event.get("message"));
                break;
            case "payment.refunded":
                System.out.println("Refunded: " + reference);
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

The `Webhooks` class checks that a request comes from Malipopay, using HMAC-SHA256. The header is `sha256=` and then the signature. The check in this version takes the signature alone, so take the first part off, as the examples do.

```java
Webhooks webhooks = new Webhooks("whsec_your_webhook_secret");

// The header is sha256=<signature>. Take the first part off.
String signature = signatureHeader.replaceFirst("^sha256=", "");

try {
    Map<String, Object> event = webhooks.constructEvent(rawBody, signature);
    System.out.println(event.get("event") + " for " + event.get("reference"));
} catch (MalipopayException e) {
    return 401; // The signature is wrong: refuse the request
}
```

Never skip verification, even during development.

## Event Types

The name is in `event`:

| Event | When |
| --- | --- |
| `payment.confirmed` | Money arrived. `status` is `SUCCESSFUL` or `PAID`, or `PARTIAL` when only part of the amount has arrived |
| `payment.failed` | A collection failed, was rejected, was cancelled or expired |
| `payment.refunded` | A collection was refunded or reversed |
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
| `amount` | What was paid, sent or refunded. `0` when nothing was paid |
| `type` | The kind of payment, such as `CHARGE` (money in) or `PAYOUT` (money out). It is not the event |
| `message` | One sentence you can show to a person |
| `code` | The outcome as a number, the same for every network. `91051` means that the customer cancelled |
| `channel`, `collections` | Money in only: how it was paid |

Before you hand over goods, compare `amount` with what the order costs. A `PARTIAL` payment also sends `payment.confirmed`.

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
