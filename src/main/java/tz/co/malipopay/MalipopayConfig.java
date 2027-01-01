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

    private static final int DEFAULT_READ_RETRIES = 3;

    private final Environment environment;
    private final String baseUrl;
    private final int timeout;
    private final Integer retries;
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

    public int getTimeout() {
        return timeout;
    }

    /**
     * How many times a call is repeated. Unless {@link #hasRetries()} is true,
     * this is for reads only, and everything else is sent once.
     */
    public int getRetries() {
        return retries != null ? retries : DEFAULT_READ_RETRIES;
    }

    /** Whether the merchant set the number of retries. */
    public boolean hasRetries() {
        return retries != null;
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
        private int timeout = 30000;
        private Integer retries = null;
        private String webhookSecret = null;

        public Builder environment(Environment environment) {
            this.environment = environment;
            return this;
        }

        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** @param timeout in milliseconds, for example 90000 for 90 seconds (default: 30000) */
        public Builder timeout(int timeout) {
            this.timeout = timeout;
            return this;
        }

        /**
         * Leave this out: reads are repeated up to 3 times, and a payment or any
         * other change is sent once. If you set it, it applies to every call, so a
         * payment whose first answer was lost can be made again.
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
