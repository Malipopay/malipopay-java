package tz.co.malipopay;

/**
 * Configuration for the Malipopay SDK client.
 * Use the {@link Builder} for a fluent construction pattern.
 */
public class MalipopayConfig {

    public enum Environment {
        PRODUCTION("https://core-prod.malipopay.co.tz"),
        UAT("https://core-uat.malipopay.co.tz");

        private final String baseUrl;

        Environment(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getBaseUrl() {
            return baseUrl;
        }
    }

    private final Environment environment;
    private final String baseUrl;
    private static final int READ_TIMEOUT = 30_000;
    /**
     * The server gives up after 60 seconds and says so with a 504. Waiting a little
     * longer gets that answer, instead of both sides giving up at once.
     */
    private static final int SEND_TIMEOUT = 65_000;

    private final Integer timeout;
    private final int retries;
    private final String webhookSecret;

    private MalipopayConfig(Builder builder) {
        this.environment = builder.environment;
        this.baseUrl = builder.baseUrl != null ? builder.baseUrl : builder.environment.getBaseUrl();
        this.timeout = builder.timeout;
        this.retries = builder.retries;
        this.webhookSecret = builder.webhookSecret;
    }

    public Environment getEnvironment() {
        return environment;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * How long a read waits for an answer, in milliseconds. Unless you set your own
     * timeout, a call that is sent once waits longer: 65000.
     */
    public int getTimeout() {
        return timeoutFor(true);
    }

    int timeoutFor(boolean read) {
        if (timeout != null) {
            return timeout;
        }
        return read ? READ_TIMEOUT : SEND_TIMEOUT;
    }

    /**
     * How many times a read is repeated. Everything else is sent once.
     */
    public int getRetries() {
        return retries;
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    /**
     * Creates a default configuration pointing to production.
     */
    public static MalipopayConfig defaults() {
        return new Builder().build();
    }

    public static class Builder {
        private Environment environment = Environment.PRODUCTION;
        private String baseUrl = null;
        private Integer timeout = null;
        private int retries = 3;
        private String webhookSecret = null;

        public Builder environment(Environment environment) {
            this.environment = environment;
            return this;
        }

        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * How long to wait for an answer, for every call.
         *
         * @param timeout in milliseconds, for example 90000 for 90 seconds (default:
         *                30000 for a read, 65000 for everything that is sent once)
         */
        public Builder timeout(int timeout) {
            this.timeout = timeout;
            return this;
        }

        /**
         * How often a read is repeated. Default 3. For reads only: a payment, and
         * every other call that creates, sends or changes something, is sent once
         * whatever you set.
         */
        public Builder retries(int retries) {
            this.retries = retries;
            return this;
        }

        public Builder webhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
            return this;
        }

        public MalipopayConfig build() {
            return new MalipopayConfig(this);
        }
    }
}
