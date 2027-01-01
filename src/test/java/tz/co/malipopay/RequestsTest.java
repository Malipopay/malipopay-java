package tz.co.malipopay;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tz.co.malipopay.exceptions.ConnectionException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Where a call goes, which filters it sends, and how long it waits. */
class RequestsTest {

    /**
     * What the server answers on: /api/v(number)/(one of these). Anything else is
     * a 404. Taken from its own list on 1 January 2027, less what no SDK calls.
     */
    private static final String MOUNTED =
            "/api/v\\d+/(payment|customer|invoice|product|transactions|account|standard|sms)(/.*)?";

    static List<String> paths() throws IOException {
        List<String> paths = new ArrayList<>();
        try (Stream<Path> files = Files.list(Path.of("src/main/java/tz/co/malipopay/resources"))) {
            for (Path file : files.collect(Collectors.toList())) {
                Matcher path = Pattern.compile("\"(/[^\"]*)\"").matcher(Files.readString(file));
                while (path.find()) {
                    paths.add(path.group(1));
                }
            }
        }
        return paths;
    }

    @ParameterizedTest
    @MethodSource("paths")
    void theServerAnswersOnEveryPath(String path) {
        assertTrue(path.matches(MOUNTED), path);
    }

    @Test
    void thePathsWereFound() throws IOException {
        assertTrue(paths().size() > 30);
    }

    /** Sends one call into nothing, and returns the request it made. */
    private static HttpRequest sent(Integer timeout, Consumer<Malipopay> call) {
        MalipopayConfig.Builder config = new MalipopayConfig.Builder().retries(0);
        if (timeout != null) {
            config.timeout(timeout);
        }
        Malipopay client = new Malipopay("test-key", config.build());
        Nowhere nowhere = new Nowhere();
        try {
            Field http = Arrays.stream(Malipopay.class.getDeclaredFields())
                    .filter(field -> field.getType() == HttpClient.class).findFirst().orElseThrow();
            http.setAccessible(true);
            Field inner = HttpClient.class.getDeclaredField("client");
            inner.setAccessible(true);
            inner.set(http.get(client), nowhere);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        assertThrows(ConnectionException.class, () -> call.accept(client));
        return nowhere.request;
    }

    private static Map<String, String> filters(Consumer<Malipopay> call) {
        Map<String, String> filters = new TreeMap<>();
        String query = sent(null, call).uri().getQuery();
        for (String pair : query == null ? new String[0] : query.split("&")) {
            filters.put(pair.split("=")[0], pair.split("=")[1]);
        }
        return filters;
    }

    private static Map<String, BiConsumer<Malipopay, Map<String, Object>>> lists() {
        Map<String, BiConsumer<Malipopay, Map<String, Object>>> lists = new LinkedHashMap<>();
        lists.put("payments.list", (c, p) -> c.payments().list(p));
        lists.put("payments.search", (c, p) -> c.payments().search(p));
        lists.put("customers.list", (c, p) -> c.customers().list(p));
        lists.put("customers.search", (c, p) -> c.customers().search(p));
        lists.put("invoices.list", (c, p) -> c.invoices().list(p));
        lists.put("products.list", (c, p) -> c.products().list(p));
        lists.put("transactions.search", (c, p) -> c.transactions().search(p));
        return lists;
    }

    @ParameterizedTest
    @ValueSource(strings = {"payments.list", "payments.search", "customers.list", "customers.search"})
    void theDatesGoOutInTheNamesTheServerReads(String name) {
        BiConsumer<Malipopay, Map<String, Object>> call = lists().get(name);
        Map<String, String> wanted = Map.of("dateFrom", "2027-01-01", "dateTo", "2027-01-31", "status", "PAID");
        for (String[] mine : new String[][] {{"dateFrom", "dateTo"}, {"from", "to"}, {"startDate", "endDate"}}) {
            assertEquals(wanted, filters(c -> call.accept(c,
                    Map.of(mine[0], "2027-01-01", mine[1], "2027-01-31", "status", "PAID"))), mine[0]);
        }
        assertEquals(Map.of("dateFrom", "2027-01-01"), filters(c -> call.accept(c,
                Map.of("from", "2026-01-01", "dateFrom", "2027-01-01"))), "the new name wins");
    }

    @ParameterizedTest
    @ValueSource(strings = {"payments.list", "payments.search", "customers.list", "customers.search",
            "invoices.list", "products.list", "transactions.search"})
    void page2IsPage2(String name) {
        BiConsumer<Malipopay, Map<String, Object>> call = lists().get(name);
        assertEquals("50", filters(c -> call.accept(c, Map.of("page", 3, "limit", 25))).get("skip"));
        assertEquals("10", filters(c -> call.accept(c, Map.of("page", "2"))).get("skip"));
        assertNull(filters(c -> call.accept(c, Map.of("page", 1, "limit", 25))).get("skip"));
        assertEquals("7", filters(c -> call.accept(c, Map.of("page", 3, "skip", 7))).get("skip"));
        assertEquals(Map.of(), filters(c -> call.accept(c, null)));
    }

    private static long waits(Integer timeout, Consumer<Malipopay> call) {
        return sent(timeout, call).timeout().orElseThrow().toMillis();
    }

    @Test
    void aReadWaits30Seconds() {
        assertEquals(30_000, waits(null, c -> c.payments().verify("ML00001")));
    }

    @Test
    void theRestWaits65SecondsPastTheServersOwn60() {
        Map<String, Object> params = Map.of("amount", 1000);
        assertEquals(65_000, waits(null, c -> c.payments().collect(params)));
        assertEquals(65_000, waits(null, c -> c.payments().retry("ML00001")));
        assertEquals(65_000, waits(null, c -> c.invoices().recordPayment(params)));
        assertEquals(65_000, waits(null, c -> c.sms().send(params)));
    }

    @ParameterizedTest
    @ValueSource(ints = {9_000, 30_000})
    void yourOwnTimeoutAppliesToBoth(int timeout) {
        assertEquals(timeout, waits(timeout, c -> c.payments().verify("ML00001")));
        assertEquals(timeout, waits(timeout, c -> c.payments().collect(Map.of("amount", 1000))));
    }

    /** Remembers the request and answers nothing. */
    private static class Nowhere extends java.net.http.HttpClient {
        private HttpRequest request;

        @Override
        public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
            this.request = request;
            throw new IOException("nowhere");
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest r, HttpResponse.BodyHandler<T> h) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest r, HttpResponse.BodyHandler<T> h,
                                                                HttpResponse.PushPromiseHandler<T> p) {
            throw new UnsupportedOperationException();
        }

        @Override public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }
        @Override public Optional<Duration> connectTimeout() { return Optional.empty(); }
        @Override public Redirect followRedirects() { return Redirect.NEVER; }
        @Override public Optional<ProxySelector> proxy() { return Optional.empty(); }
        @Override public SSLContext sslContext() { return null; }
        @Override public SSLParameters sslParameters() { return null; }
        @Override public Optional<Authenticator> authenticator() { return Optional.empty(); }
        @Override public Version version() { return Version.HTTP_1_1; }
        @Override public Optional<Executor> executor() { return Optional.empty(); }
    }
}
