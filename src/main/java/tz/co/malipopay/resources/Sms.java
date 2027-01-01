package tz.co.malipopay.resources;

import tz.co.malipopay.ApiResponse;
import tz.co.malipopay.HttpClient;

import java.util.Map;

/**
 * SMS resource — send single, bulk, and scheduled SMS messages.
 */
public class Sms {

    private final HttpClient client;

    public Sms(HttpClient client) {
        this.client = client;
    }

    /**
     * Send a single SMS.
     */
    public ApiResponse<Object> send(Map<String, Object> params) {
        return client.post("/api/v1/sms", params);
    }

    /**
     * Send bulk SMS.
     */
    public ApiResponse<Object> sendBulk(Map<String, Object> params) {
        return client.post("/api/v1/sms/bulk", params);
    }

    /**
     * Schedule an SMS for later delivery.
     */
    public ApiResponse<Object> schedule(Map<String, Object> params) {
        return client.post("/api/v1/sms/schedule", params);
    }
}
