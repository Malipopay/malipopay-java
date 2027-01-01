package tz.co.malipopay.resources;

import java.util.LinkedHashMap;
import java.util.Map;

/** The filters of a list, in the names the server reads. */
final class Filters {

    private Filters() {
    }

    /**
     * Adds the row number that starts the page asked for. The lists start at
     * {@code skip} and do not look at {@code page}, so asking for page 2 used to
     * return page 1 again.
     */
    static Map<String, Object> paged(Map<String, Object> params) {
        if (params == null || params.get("page") == null || params.get("skip") != null) {
            return params;
        }
        int page = number(params.get("page"));
        if (page < 2) {
            return params;
        }
        Map<String, Object> sent = new LinkedHashMap<>(params);
        sent.put("skip", (page - 1) * (params.get("limit") == null ? 10 : number(params.get("limit"))));
        return sent;
    }

    /**
     * Sends the dates as {@code dateFrom} and {@code dateTo}. The server ignores
     * every other name, so a list for one month held every month. {@code from} and
     * {@code to} are still accepted, and so are the names our guide used,
     * {@code startDate} and {@code endDate}.
     */
    static Map<String, Object> dated(Map<String, Object> params) {
        if (params == null) {
            return null;
        }
        Map<String, Object> sent = new LinkedHashMap<>(params);
        rename(sent, "from", "dateFrom");
        rename(sent, "startDate", "dateFrom");
        rename(sent, "to", "dateTo");
        rename(sent, "endDate", "dateTo");
        return sent;
    }

    private static void rename(Map<String, Object> sent, String old, String name) {
        Object value = sent.remove(old);
        if (value != null) {
            sent.putIfAbsent(name, value);
        }
    }

    private static int number(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(value.toString().trim());
    }
}
