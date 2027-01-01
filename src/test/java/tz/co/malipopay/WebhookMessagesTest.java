package tz.co.malipopay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tz.co.malipopay.exceptions.MalipopayException;
import tz.co.malipopay.webhooks.Webhooks;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The messages Malipopay really sends, and the guides' own code run on them. */
class WebhookMessagesTest {

    private static final String SECRET = "whsec_your_webhook_secret"; // the made-up one in the guides

    /** One body per line, exactly as the server builds it, with made-up values. */
    static List<String> messages() throws IOException {
        return Files.readAllLines(Path.of("src/test/resources/webhooks.jsonl"));
    }

    private static String name(String body) {
        return (String) new Gson().fromJson(body, Map.class).get("event");
    }

    /** The signature: what comes after sha256= in the header. */
    private static String hex(String body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            StringBuilder hex = new StringBuilder();
            for (byte b : mac.doFinal(body.getBytes(StandardCharsets.UTF_8))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (java.security.GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void theSixPaymentAndPayoutEventsAreCovered() throws IOException {
        assertEquals(List.of("payment.confirmed", "payment.failed", "payment.refunded",
                        "payout.approved", "payout.confirmed", "payout.failed"),
                messages().stream().map(WebhookMessagesTest::name).collect(Collectors.toList()));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void itArrivesWholeWithNoDataField(String body) {
        Map<String, Object> event = new Webhooks(SECRET).constructEvent(body, hex(body, SECRET));
        assertEquals(new Gson().fromJson(body, Map.class), event);
        assertFalse(event.containsKey("data"));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void aChangedBodyIsRefused(String body) {
        String changed = body.replaceFirst("\"amount\":\\d+", "\"amount\":9999999");
        assertNotEquals(body, changed);
        assertThrows(MalipopayException.class, () -> new Webhooks(SECRET).constructEvent(changed, hex(body, SECRET)));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void aWrongSecretIsRefused(String body) {
        assertThrows(MalipopayException.class,
                () -> new Webhooks(SECRET).constructEvent(body, hex(body, "whsec_other")));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void theHeaderIsTakenAsItArrives(String body) {
        Webhooks webhooks = new Webhooks(SECRET);
        String signature = hex(body, SECRET);
        assertTrue(webhooks.verify(body, "sha256=" + signature));
        assertTrue(webhooks.verify(body, signature)); // the signature alone keeps working
        assertEquals(name(body), webhooks.constructEvent(body, "sha256=" + signature).get("event"));
    }

    @ParameterizedTest
    @MethodSource("messages")
    void everyOtherHeaderIsRefused(String body) {
        Webhooks webhooks = new Webhooks(SECRET);
        String signature = hex(body, SECRET);
        String changed = body.replace("\"amount\":", "\"amount\":1");
        assertFalse(webhooks.verify(changed, "sha256=" + signature), "a changed body");
        assertFalse(webhooks.verify(body + " ", "sha256=" + signature), "one more space in the body");
        assertFalse(webhooks.verify(body, "sha256=" + hex(body, "whsec_other")), "a wrong secret");
        for (String header : Arrays.asList(null, "", "sha256=", "sha256=sha256=" + signature, "sha1=" + signature,
                "SHA256=" + signature, "=" + signature, " sha256=" + signature, signature + "sha256=",
                "sha256=" + signature.substring(1), "sha256=" + signature + "0")) {
            assertFalse(webhooks.verify(body, header), () -> "the header " + header);
            assertThrows(MalipopayException.class, () -> webhooks.constructEvent(body, header), () -> "the header " + header);
        }
    }

    @Test
    void anEventThisVersionDoesNotKnowIsHandedOver() throws IOException {
        String body = messages().get(0).replace("payment.confirmed", "payment.invented_later");
        assertEquals("payment.invented_later",
                new Webhooks(SECRET).constructEvent(body, hex(body, SECRET)).get("event"));
    }

    // ---- The guides ----

    private static List<String> blocks(Path file) throws IOException {
        List<String> blocks = new ArrayList<>();
        Matcher block = Pattern.compile("```java\n(.*?)```", Pattern.DOTALL).matcher(Files.readString(file));
        while (block.find()) {
            blocks.add(block.group(1));
        }
        return blocks;
    }

    static Map<String, List<String>> examples() throws IOException {
        Map<String, List<String>> examples = new LinkedHashMap<>();
        for (String file : List.of("README.md", "docs/webhooks.md")) {
            int number = 0;
            for (String code : blocks(Path.of(file))) {
                if (code.contains("constructEvent(") || code.contains("webhooks.verify(")) {
                    examples.put(file + " " + ++number, new ArrayList<>(List.of(code)));
                } else if (code.contains("MalipopayWebhookEvent")) {
                    // the parts of the example before it, shown in their own blocks
                    examples.get(file + " " + number).add(code);
                }
            }
        }
        return examples;
    }

    static List<String> exampleNames() throws IOException {
        return new ArrayList<>(examples().keySet());
    }

    @Test
    void theExamplesWereFound() throws IOException {
        assertEquals(5, examples().size());
    }

    /** The examples that act on a payment. */
    static List<String> acting() throws IOException {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, List<String>> example : examples().entrySet()) {
            if (String.join("\n", example.getValue()).contains("case \"payment.confirmed\"")) {
                names.add(example.getKey());
            }
        }
        return names;
    }

    @Test
    void theExamplesThatActOnAPaymentWereFound() throws IOException {
        assertEquals(3, acting().size());
    }

    private static String payment(Map<String, Object> fields) throws IOException {
        Map<String, Object> payment = new Gson().fromJson(messages().get(0), new TypeToken<LinkedHashMap<String, Object>>() {}.getType());
        payment.putAll(fields);
        return new GsonBuilder().serializeNulls().create().toJson(payment);
    }

    /** An order of 45,000 counts as paid only when the status says so and the amount covers it. */
    @ParameterizedTest
    @MethodSource("acting")
    void onlyAWholePaymentCountsAsPaid(String example) throws Exception {
        runExample(example, loader -> {
            for (Map<String, Object> whole : List.<Map<String, Object>>of(Map.of(), Map.of("status", "PAID"), Map.of("amount", 50000))) {
                String said = saidAbout(loader, payment(whole));
                assertTrue(said.contains("Paid in full: ML00001"), whole + ": " + said);
                assertFalse(said.contains("Not paid in full"), whole + ": " + said);
            }
            Map<String, Object> noOrder = new LinkedHashMap<>();
            noOrder.put("customerReference", null);
            for (Map<String, Object> less : List.of(Map.<String, Object>of("status", "PARTIAL", "amount", 20000),
                    Map.<String, Object>of("status", "PARTIAL"), Map.<String, Object>of("amount", 44999),
                    noOrder, Map.<String, Object>of("customerReference", "ORDER-9999"))) {
                String said = saidAbout(loader, payment(less));
                assertTrue(said.contains("Not paid in full: ML00001"), less + ": " + said);
                assertFalse(said.contains("Paid in full"), less + ": " + said);
            }
        });
    }

    private static String saidAbout(ClassLoader loader, String body) throws Exception {
        PrintStream out = System.out;
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(said, true));
            assertEquals(200, run(loader, body, "sha256=" + hex(body, SECRET)));
        } finally {
            System.setOut(out);
        }
        return said.toString();
    }

    @ParameterizedTest
    @MethodSource("exampleNames")
    void theGuidesExampleRunsOnARealMessage(String example) throws Exception {
        runExample(example, loader -> {
            for (String body : messages()) {
                String header = "sha256=" + hex(body, SECRET);
                assertEquals(401, run(loader, body.replace("\"amount\":", "\"amount\":1"), header), name(body));
                assertEquals(401, run(loader, body, "sha256=" + hex(body, "whsec_other")), name(body));
                saidAbout(loader, body);
            }
            assertTrue(saidAbout(loader, messages().get(0)).contains("ML00001"));
        });
    }

    private interface Check {
        void with(ClassLoader loader) throws Exception;
    }

    /** Compiles an example with the guide's own check beside it, and hands it over loaded. */
    private void runExample(String example, Check check) throws Exception {
        Path folder = Files.createTempDirectory("malipopay");
        Map<String, String> sources = new LinkedHashMap<>(FRAMEWORKS);
        // The merchant's own records: one order of 45,000.
        sources.put("Orders", "public class Orders { public static Long total(String reference) {"
                + " return \"ORDER-1001\".equals(reference) ? 45000L : null; } }");
        for (String code : blocks(Path.of("docs/webhooks.md"))) {
            if (code.contains("boolean paidInFull(")) {
                sources.put("Payments", code);
            }
        }
        for (String code : examples().get(example)) {
            Matcher type = Pattern.compile("^(?:public )?(?:final )?class (\\w+)", Pattern.MULTILINE).matcher(code);
            if (type.find()) {
                // The secret comes from the merchant's environment.
                sources.put(type.group(1), "import org.springframework.beans.factory.annotation.Value;\n"
                        + "import tz.co.malipopay.webhooks.Webhooks;\nimport tz.co.malipopay.exceptions.*;\nimport java.util.Map;\n"
                        + code.replace("System.getenv(\"MALIPOPAY_WEBHOOK_SECRET\")", "\"" + SECRET + "\""));
            } else {
                String imports = code.lines().filter(line -> line.startsWith("import ")).collect(Collectors.joining("\n"));
                String rest = code.lines().filter(line -> !line.startsWith("import ")).collect(Collectors.joining("\n"));
                sources.put("Snippet", "import tz.co.malipopay.*;\nimport tz.co.malipopay.webhooks.*;\n"
                        + "import tz.co.malipopay.exceptions.*;\nimport java.util.*;\n" + imports
                        + "\npublic class Snippet {\n static int status = 200;\n static void reject() { status = 401; }\n"
                        + " public static int run(String rawBody, String signatureHeader) {\n status = 200;\n"
                        + rest + "\n return status; }\n}");
            }
        }
        List<String> command = new ArrayList<>(List.of("-nowarn", "-proc:none", "-classpath", System.getProperty("java.class.path"),
                "-d", folder.toString()));
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = folder.resolve(source.getKey().replace('.', '/') + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, source.getValue());
            command.add(file.toString());
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        ByteArrayOutputStream problems = new ByteArrayOutputStream();
        assertEquals(0, compiler.run(null, null, problems, command.toArray(new String[0])), problems::toString);

        try (URLClassLoader loader = new URLClassLoader(new URL[] {folder.toUri().toURL()}, getClass().getClassLoader())) {
            check.with(loader);
        } finally {
            try (Stream<Path> files = Files.walk(folder)) {
                files.sorted((a, b) -> b.compareTo(a)).forEach(file -> file.toFile().delete());
            }
        }
    }

    /** Hands the message to whichever class the example has, as its framework would. */
    private static int run(ClassLoader loader, String body, String header) throws Exception {
        for (String type : List.of("Snippet", "MalipopayWebhookServlet", "MalipopayWebhookController")) {
            Class<?> found;
            try {
                found = loader.loadClass(type);
            } catch (ClassNotFoundException e) {
                continue;
            }
            if (type.equals("Snippet")) {
                return (int) found.getMethod("run", String.class, String.class).invoke(null, body, header);
            }
            Class<?> stage = loader.loadClass("stage.Stage");
            return (int) stage.getMethod("run", Class.class, String.class, String.class, String.class)
                    .invoke(null, found, body, header, SECRET);
        }
        throw new AssertionError("nothing to run");
    }

    /** The guides only name calls that exist. */
    @Test
    void theGuidesNameOnlyWhatExists() throws Exception {
        List<Path> files = new ArrayList<>(List.of(Path.of("README.md")));
        try (Stream<Path> docs = Files.list(Path.of("docs"))) {
            docs.forEach(files::add);
        }
        try (Stream<Path> examples = Files.list(Path.of("examples"))) {
            examples.forEach(files::add);
        }
        TreeSet<String> missing = new TreeSet<>();
        for (Path file : files) {
            String text = Files.readString(file);
            Matcher call = Pattern.compile("\\.(payments|customers|invoices|products|transactions|account|sms|references)\\(\\)\\.(\\w+)\\(").matcher(text);
            while (call.find()) {
                Class<?> resource = Malipopay.class.getMethod(call.group(1)).getReturnType();
                String method = call.group(2);
                if (Arrays.stream(resource.getMethods()).map(Method::getName).noneMatch(method::equals)) {
                    missing.add(file + ": " + call.group(1) + "." + method);
                }
            }
            Matcher used = Pattern.compile("^import (tz\\.co\\.malipopay\\.[\\w.]+);", Pattern.MULTILINE).matcher(text);
            while (used.find()) {
                try {
                    Class.forName(used.group(1));
                } catch (ClassNotFoundException e) {
                    missing.add(file + ": " + used.group(1));
                }
            }
        }
        assertEquals(new TreeSet<>(), missing);
    }

    /** As much of Spring and of the servlet API as the guides' examples use. */
    private static final Map<String, String> FRAMEWORKS = new LinkedHashMap<>();

    private static void stub(String name, String declaration) {
        int dot = name.lastIndexOf('.');
        FRAMEWORKS.put(name, "package " + name.substring(0, dot) + ";\n" + declaration.replace("$", name.substring(dot + 1)));
    }

    static {
        String annotation = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface $ "
                + "{ String value() default \"\"; String defaultValue() default \"\"; boolean required() default true; }";
        for (String name : List.of("beans.factory.annotation.Value", "web.bind.annotation.RestController",
                "web.bind.annotation.RequestMapping", "web.bind.annotation.PostMapping", "web.bind.annotation.RequestBody",
                "web.bind.annotation.RequestHeader", "context.event.EventListener", "scheduling.annotation.Async",
                "stereotype.Component")) {
            stub("org.springframework." + name, annotation);
        }
        stub("org.springframework.context.ApplicationEventPublisher", "public interface $ { void publishEvent(Object event); }");
        stub("org.springframework.http.ResponseEntity", "public class $<T> { public final int status; $(int s) { status = s; }"
                + " public static <T> $<T> ok(T body) { return new $<>(200); }"
                + " public static Builder status(int s) { return new Builder(s); }"
                + " public static class Builder { final int s; Builder(int s) { this.s = s; }"
                + " public <T> $<T> body(T body) { return new $<>(s); } } }");
        stub("javax.servlet.http.HttpServletRequest", "public class $ { public String body, header;"
                + " public java.io.BufferedReader getReader() { return new java.io.BufferedReader(new java.io.StringReader(body)); }"
                + " public java.io.InputStream getInputStream() { return new java.io.ByteArrayInputStream(body.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }"
                + " public String getHeader(String name) { return name.equals(\"X-Malipopay-Signature\") ? header : null; } }");
        stub("javax.servlet.http.HttpServletResponse", "public class $ { public static final int SC_OK = 200, SC_UNAUTHORIZED = 401;"
                + " public int status = 200; public void setStatus(int s) { status = s; } public void setContentType(String t) {}"
                + " public java.io.PrintWriter getWriter() { return new java.io.PrintWriter(new java.io.StringWriter()); } }");
        stub("javax.servlet.http.HttpServlet", "public class $ { protected void doPost(HttpServletRequest q, HttpServletResponse r)"
                + " throws java.io.IOException {} public void post(HttpServletRequest q, HttpServletResponse r)"
                + " throws java.io.IOException { doPost(q, r); } }");
        stub("stage.Stage", "import org.springframework.context.ApplicationEventPublisher; import org.springframework.http.ResponseEntity;"
                + " import org.springframework.beans.factory.annotation.Value; import javax.servlet.http.*; import java.lang.reflect.*;"
                + " public class $ { public static int run(Class<?> type, String body, String header, String secret) throws Exception {"
                + "  if (HttpServlet.class.isAssignableFrom(type)) { HttpServletRequest q = new HttpServletRequest(); q.body = body; q.header = header;"
                + "   HttpServletResponse r = new HttpServletResponse(); ((HttpServlet) type.getConstructor().newInstance()).post(q, r); return r.status; }"
                + "  Constructor<?> make = type.getConstructors()[0]; Object controller;"
                + "  if (make.getParameterCount() == 0) { controller = make.newInstance();"
                + "   for (Field f : type.getDeclaredFields()) if (f.isAnnotationPresent(Value.class)) { f.setAccessible(true); f.set(controller, secret); } }"
                + "  else { Class<?> listens = type.getClassLoader().loadClass(\"MalipopayEventListener\"); Object listener = listens.getConstructor().newInstance();"
                + "   ApplicationEventPublisher p = e -> { try { for (Method m : listens.getMethods()) if (m.getName().equals(\"onWebhookReceived\")) m.invoke(listener, e); }"
                + "    catch (ReflectiveOperationException x) { throw new RuntimeException(x); } }; controller = make.newInstance(p, secret); }"
                + "  return ((ResponseEntity<?>) type.getMethod(\"handleWebhook\", String.class, String.class).invoke(controller, body, header)).status; } }");
    }
}
