package tz.co.malipopay;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tz.co.malipopay.exceptions.ApiException;
import tz.co.malipopay.exceptions.ConnectionException;
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.exceptions.RateLimitException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What reaches the server when an answer is an error or never comes. A real
 * local server counts the requests, because that is what a payer feels: each
 * extra request can be another payment prompt.
 */
class RetriesTest {

    private static final Map<String, Object> PARAMS = Map.of("amount", 1000, "phone", "255700000000");

    private final List<String> received = new CopyOnWriteArrayList<>();
    private final List<Socket> unanswered = new CopyOnWriteArrayList<>();
    private ServerSocket server;

    @AfterEach
    void stop() throws IOException {
        if (server != null) {
            server.close();
        }
        for (Socket socket : unanswered) {
            socket.close();
        }
    }

    /** @param answer a status code, "never" or "hang-up" */
    private void serve(String answer) throws IOException {
        stop();
        received.clear();
        ServerSocket current = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        server = current;
        Thread thread = new Thread(() -> {
            while (!current.isClosed()) {
                try {
                    answer(current.accept(), answer);
                } catch (IOException closed) {
                    // the client gave up, or the test is over
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private void answer(Socket socket, String answer) throws IOException {
        BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        String request = in.readLine();
        if (request == null) {
            socket.close();
            return;
        }
        received.add(request);
        int length = 0;
        for (String header = in.readLine(); header != null && !header.isEmpty(); header = in.readLine()) {
            if (header.toLowerCase().startsWith("content-length:")) {
                length = Integer.parseInt(header.substring(15).trim());
            }
        }
        for (int i = 0; i < length; i++) {
            in.read();
        }
        if (answer.equals("never")) {
            unanswered.add(socket);
            return;
        }
        if (!answer.equals("hang-up")) {
            String body = "{\"success\":false,\"message\":\"stub\"}";
            socket.getOutputStream().write(("HTTP/1.1 " + answer + " Stub\r\nContent-Type: application/json\r\n"
                    + "Content-Length: " + body.length() + "\r\nConnection: close\r\n\r\n" + body)
                    .getBytes(StandardCharsets.UTF_8));
        }
        socket.close();
    }

    /** @param retries null leaves the setting out, as most merchants do */
    private MalipopayException failure(Integer retries, Consumer<Malipopay> call) {
        MalipopayConfig.Builder config = new MalipopayConfig.Builder()
                .baseUrl("http://" + server.getInetAddress().getHostAddress() + ":" + server.getLocalPort())
                .timeout(400);
        if (retries != null) {
            config.retries(retries);
        }
        Malipopay client = new Malipopay("test-key", config.build());
        return assertThrows(MalipopayException.class, () -> call.accept(client));
    }

    /**
     * Everything that creates, sends or changes something. retry is a GET, and
     * still sends the payer a new prompt.
     */
    private static Map<String, Consumer<Malipopay>> sendsOnce() {
        Map<String, Consumer<Malipopay>> calls = new LinkedHashMap<>();
        calls.put("payments.initiate", c -> c.payments().initiate(PARAMS));
        calls.put("payments.collect", c -> c.payments().collect(PARAMS));
        calls.put("payments.disburse", c -> c.payments().disburse(PARAMS));
        calls.put("payments.payNow", c -> c.payments().payNow(PARAMS));
        calls.put("payments.approve", c -> c.payments().approve(PARAMS));
        calls.put("payments.createLink", c -> c.payments().createLink(PARAMS));
        calls.put("payments.retry", c -> c.payments().retry("X"));
        calls.put("invoices.recordPayment", c -> c.invoices().recordPayment(PARAMS));
        calls.put("sms.send", c -> c.sms().send(PARAMS));
        return calls;
    }

    @ParameterizedTest
    @ValueSource(strings = {"502", "429", "never", "hang-up"})
    void everythingThatIsNotAReadIsSentOnce(String answer) throws IOException {
        assertSentOnce(answer, null);
    }

    /** Our own guides once advised 2, 3 and 5 for payments. */
    @ParameterizedTest
    @ValueSource(strings = {"502", "429", "never", "hang-up"})
    void theRetriesSettingDoesNotChangeThat(String answer) throws IOException {
        assertSentOnce(answer, 2);
    }

    private void assertSentOnce(String answer, Integer retries) throws IOException {
        Map<String, Integer> expected = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<String, Consumer<Malipopay>> call : sendsOnce().entrySet()) {
            serve(answer);
            failure(retries, call.getValue());
            // Java's own HTTP client repeats a GET once when the connection closes
            // with no answer, and has no setting to stop it. Of these calls only
            // payments.retry is a GET.
            boolean repeatedByJava = answer.equals("hang-up") && call.getKey().equals("payments.retry");
            expected.put(call.getKey(), repeatedByJava ? 2 : 1);
            counts.put(call.getKey(), received.size());
        }
        assertEquals(expected, counts);
    }

    @Test
    void readsAreStillRepeatedThreeTimes() throws IOException {
        serve("502");
        failure(null, c -> c.payments().list());
        assertEquals(4, received.size());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void theRetriesSettingAppliesToReads(int retries) throws IOException {
        serve("502");
        failure(retries, c -> c.payments().list());
        assertEquals(1 + retries, received.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"never", "hang-up"})
    void anUnansweredPaymentSaysItMayExist(String answer) throws IOException {
        serve(answer);
        MalipopayException error = failure(0, c -> c.payments().collect(PARAMS));
        assertTrue(error instanceof ConnectionException);
        assertTrue(error.getMessage().contains("The payment may exist"), error.getMessage());
        assertTrue(error.getMessage().contains("check its status by reference before trying again"), error.getMessage());
    }

    @Test
    void anUnansweredSmsDoesNotSpeakOfAPayment() throws IOException {
        serve("never");
        MalipopayException error = failure(0, c -> c.sms().send(PARAMS));
        assertTrue(error.getMessage().contains("may have been carried out"), error.getMessage());
        assertFalse(error.getMessage().toLowerCase().contains("payment"), error.getMessage());
    }

    @Test
    void anUnansweredReadGetsNoWarning() throws IOException {
        serve("never");
        assertFalse(failure(0, c -> c.payments().list()).getMessage().contains(" may "));
    }

    @Test
    void answersThatArriveKeepTheirExceptionTypes() throws IOException {
        serve("502");
        assertTrue(failure(0, c -> c.payments().collect(PARAMS)) instanceof ApiException);
        serve("429");
        assertTrue(failure(0, c -> c.payments().collect(PARAMS)) instanceof RateLimitException);
    }

    @Test
    void theTimeoutIsInMilliseconds() {
        assertEquals(30_000, MalipopayConfig.defaults().getTimeout());
    }
}
