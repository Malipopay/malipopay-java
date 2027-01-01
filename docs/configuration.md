# Configuration

The Malipopay Java SDK is configured through the `MalipopayConfig` builder. This page covers every available option and how to tune the SDK for your environment.

## Basic Setup

At minimum, you need your API key:

```java
import tz.co.malipopay.Malipopay;

Malipopay malipopay = new Malipopay("your-api-key");
```

This connects to the **production** environment with default settings.

## Using the Config Builder

For full control, use `new MalipopayConfig.Builder()`:

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.MalipopayConfig;

MalipopayConfig config = new MalipopayConfig.Builder()
        .environment(MalipopayConfig.Environment.UAT)
        .timeout(90_000)  // milliseconds
        .webhookSecret("whsec_your_webhook_secret")
        .build();

Malipopay malipopay = new Malipopay("your-api-key", config);
```

## Configuration Options

| Option | Type | Default | Description |
|--------|------|---------|-------------|
| `environment` | `MalipopayConfig.Environment` | `PRODUCTION` | Which environment to connect to: `PRODUCTION` or `UAT`. |
| `baseUrl` | `String` | `null` | Override the base URL entirely. Takes precedence over `environment`. |
| `timeout` | `int` | `30000` for reads, `65000` for the rest | How long to wait for an answer, in **milliseconds**. See [Timeout](#timeout-configuration). |
| `retries` | `int` | `3` | How often a read is repeated. Payments are always sent once. See [Automatic Retries](#automatic-retries). |
| `webhookSecret` | `String` | `null` | Your webhook signing secret, used by the `Webhooks` class. |

## Environment Selection

Malipopay provides two separate environments:

| Environment | Base URL | Purpose |
|-------------|----------|---------|
| Production | `https://core-prod.malipopay.co.tz` | Live transactions with real money. |
| UAT | `https://core-uat.malipopay.co.tz` | Testing and development. No real money moves. |

### Using UAT for Development

Always develop and test against UAT first:

```java
// Development / testing
MalipopayConfig config = new MalipopayConfig.Builder()
        .environment(MalipopayConfig.Environment.UAT)
        .build();

// Production
MalipopayConfig config = new MalipopayConfig.Builder()
        .environment(MalipopayConfig.Environment.PRODUCTION)
        .build();
```

> **Important:** Each environment has its own API key. A UAT key won't work against production, and vice versa.

### Environment from System Properties

A common pattern is to read configuration from environment variables or system properties:

```java
MalipopayConfig config = new MalipopayConfig.Builder()
        .environment(MalipopayConfig.Environment.valueOf(
                        System.getenv().getOrDefault("MALIPOPAY_ENV", "PRODUCTION")))
        .timeout(Integer.parseInt(System.getenv().getOrDefault("MALIPOPAY_TIMEOUT", "90000")))
        .build();
```

## Spring Boot Integration

### Application Properties

```yaml
# application.yml
malipopay:
  api-key: ${MALIPOPAY_API_KEY}
  environment: ${MALIPOPAY_ENV:PRODUCTION}
  timeout: ${MALIPOPAY_TIMEOUT:90000}  # milliseconds
  webhook-secret: ${MALIPOPAY_WEBHOOK_SECRET:}
```

### Configuration Bean

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.MalipopayConfig;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "malipopay")
public class MalipopayConfiguration {

    private String apiKey;
    private String environment = "PRODUCTION";
    private int timeout = 90_000;  // milliseconds
    private String webhookSecret;

    @Bean
    public Malipopay malipopay() {
        MalipopayConfig config = new MalipopayConfig.Builder()
                .environment(MalipopayConfig.Environment.valueOf(environment))
                .timeout(timeout)
                .webhookSecret(webhookSecret)
                .build();

        return new Malipopay(apiKey, config);
    }

    // Setters required for @ConfigurationProperties binding
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public void setTimeout(int timeout) { this.timeout = timeout; }
    public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
}
```

Now inject `Malipopay` anywhere:

```java
@Service
public class PaymentService {
    private final Malipopay malipopay;

    public PaymentService(Malipopay malipopay) {
        this.malipopay = malipopay;
    }
}
```

## Custom Base URL

Point the SDK at a custom URL -- a mock server, a local proxy, or a staging environment:

```java
MalipopayConfig config = new MalipopayConfig.Builder()
        .baseUrl("http://localhost:8080")
        .build();
```

When `baseUrl` is set, the `environment` option is ignored.

## Timeout Configuration

How long to wait for an answer, in **milliseconds**. `.timeout(30)` would wait 30 milliseconds, and almost every call would fail. After that time, the SDK throws a `ConnectionException`. Leave it out, and the SDK waits:

- **30 seconds for a read**, such as `list`, `get`, `search` and `verify`.
- **65 seconds for everything that is sent once**: a payment, a payout, a link, an invoice, an SMS. Our server itself gives up after 60 seconds and says so with a `504`. At 65 you still get that answer.

A value you set applies to every call. Do not go under 65 seconds on the client you use for payments:

```java
MalipopayConfig config = new MalipopayConfig.Builder()
        .timeout(90_000)  // 90 seconds
        .build();
```

**A timeout or a `504` on a payment means "not known".** It does not cancel the payment, and the customer may still get the prompt and pay. Read the payment by its reference, and never send it again: see [Error Handling](error-handling.md#when-a-payment-call-gets-no-clear-answer).

## Automatic Retries

How often a read is repeated by itself. The default is 3, and `0` repeats nothing. Reads are `list`, `get`, `search` and `verify`.

**This never applies to payments.** A payment, a payout, a link, `payments().retry`, an invoice, an SMS and every other call that creates, sends or changes something is sent once, whatever you set.

A repeat happens after a 5xx, a lost connection or a timeout, and waits 1s, 2s, 4s and so on. Client errors (401, 403, 404, 422, 429) are never repeated.

Do not repeat payment calls in your own code either. When an answer is lost, the payment may already exist. Each repeat can make another payment and put another prompt on your customer's phone. Your `reference` does not prevent this. What to do instead is in [Error Handling](error-handling.md#when-a-payment-call-gets-no-clear-answer).

To repeat reads more often:

```java
MalipopayConfig config = new MalipopayConfig.Builder()
        .retries(5)
        .build();

Malipopay client = new Malipopay("your-api-key", config);
```

Before version 1.2.0 the default of 3 applied to payments too. On an older version, set `.retries(0)` on the client you use for payments.

> **Note:** Java's own HTTP client sends a GET once more when the connection closes before any answer. This does not touch payments, which are POSTs. It does touch `payments().retry`, which is a GET: the customer can then get two prompts for the same payment.

## Full Configuration Example

```java
import tz.co.malipopay.Malipopay;
import tz.co.malipopay.MalipopayConfig;

public class App {
    public static void main(String[] args) {
        MalipopayConfig config = new MalipopayConfig.Builder()
                .environment(MalipopayConfig.Environment.valueOf(
                        System.getenv().getOrDefault("MALIPOPAY_ENV", "PRODUCTION")))
                .timeout(Integer.parseInt(System.getenv().getOrDefault("MALIPOPAY_TIMEOUT", "90000")))
                .webhookSecret(System.getenv("MALIPOPAY_WEBHOOK_SECRET"))
                .build();

        Malipopay malipopay = new Malipopay(System.getenv("MALIPOPAY_API_KEY"), config);

        // Ready to use
        System.out.println("Malipopay SDK initialized for " + config.getEnvironment());
    }
}
```

Set the environment variables:

```bash
export MALIPOPAY_API_KEY=mpk_live_abc123def456
export MALIPOPAY_ENV=PRODUCTION
export MALIPOPAY_TIMEOUT=90000
export MALIPOPAY_WEBHOOK_SECRET=whsec_abc123def456
```

## What's Next?

- [Getting Started](getting-started.md) -- Install the SDK and make your first payment.
- [Payments](payments.md) -- Collect money and share payment links.
- [Webhooks](webhooks.md) -- Receive real-time payment notifications.
- [Error Handling](error-handling.md) -- Understand and handle API errors.
