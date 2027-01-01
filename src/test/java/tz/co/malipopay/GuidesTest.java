package tz.co.malipopay;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The guides show only calls an API key may make, with fields the server reads.
 * The other calls say in their own comment that a key cannot use them.
 */
class GuidesTest {

    private static final Map<String, List<String>> CLOSED = Map.of(
            "payments", List.of("disburse", "approve"),
            "customers", List.of("create", "list", "search"),
            "invoices", List.of("approveDraft"),
            "products", List.of("create"),
            "transactions", List.of("list", "get", "search"),
            "account", List.of("transactions"));
    private static final Pattern NOT_READ = Pattern.compile("\\b(unitPrice|dueDate|taxRate|invoiceId|customerId|customerName|customer_name|callbackUrl|callback_url|redirectUrl|bankCode|MOBILE_MONEY|expiresIn|paymentUrl)\\b");

    @Test
    void theGuidesShowOnlyWhatAnApiKeyCanDo() throws IOException {
        List<Path> files = new ArrayList<>(List.of(Path.of("README.md")));
        for (String folder : List.of("docs", "examples")) {
            try (Stream<Path> found = Files.list(Path.of(folder))) {
                found.forEach(files::add);
            }
        }
        TreeSet<String> wrong = new TreeSet<>();
        for (Path file : files) {
            String text = Files.readString(file);
            List<String> blocks = new ArrayList<>();
            if (file.toString().endsWith(".md")) {
                Matcher block = Pattern.compile("```\\w+\n(.*?)```", Pattern.DOTALL).matcher(text);
                while (block.find()) {
                    blocks.add(block.group(1));
                }
            } else {
                blocks.add(text);
            }
            for (String block : blocks) {
                CLOSED.forEach((resource, methods) -> find(block, "\\." + resource + "\\(\\)\\.(" + String.join("|", methods) + ")\\(", file, wrong));
                find(block, NOT_READ.pattern(), file, wrong);
                if (block.contains(".collect(params")) {
                    find(block, "\\bprovider\\b", file, wrong);
                }
            }
        }
        assertEquals(new TreeSet<>(), wrong);
    }

    @Test
    void aClosedCallSaysSoInItsComment() throws IOException {
        TreeSet<String> silent = new TreeSet<>();
        for (Map.Entry<String, List<String>> entry : CLOSED.entrySet()) {
            String name = entry.getKey().substring(0, 1).toUpperCase() + entry.getKey().substring(1);
            String source = Files.readString(Path.of("src/main/java/tz/co/malipopay/resources/" + name + ".java"));
            for (String method : entry.getValue()) {
                // Every form of the call, with and without parameters
                Matcher form = Pattern.compile("> " + method + "\\(").matcher(source);
                while (form.find()) {
                    String before = source.substring(0, form.start());
                    if (!before.substring(before.lastIndexOf("\n\n")).contains("not open to API keys yet")) {
                        silent.add(name + "." + method);
                    }
                }
            }
        }
        assertEquals(new TreeSet<>(), silent);
    }

    private static void find(String block, String pattern, Path file, TreeSet<String> wrong) {
        Matcher found = Pattern.compile(pattern).matcher(block);
        while (found.find()) {
            wrong.add(file + ": " + found.group());
        }
    }
}
