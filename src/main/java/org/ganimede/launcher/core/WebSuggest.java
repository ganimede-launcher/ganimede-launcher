package org.ganimede.launcher.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Web suggestions from the Ganimede Suggestions plugin (issue 273, suggestions/CONTRACT.md): when to ask, what to send and
 * which of its rows to show. Ganimede itself never goes online.
 */
public final class WebSuggest {
    public static final int DELAY_MS = 300, MAX_ROWS = 8, MAX_TEXT = 100, MIN_TEXT = 2;
    /** What the search does with a new key: keep what is pending, cancel it, or cancel it and wait before asking. */
    public enum Next { KEEP, CANCEL, WAIT }

    /** The engine that receives the text: the chosen one, DuckDuckGo for Perplexity (no suggestion service) or an unknown name. */
    public static String source(String engine) { return "Perplexity".equals(engine) ? "DuckDuckGo" : Search.engine(engine)[0]; }

    /**
     * Whether picking engine {@code picked} over {@code was} (null: none saved, DuckDuckGo) asks the Suggestions consent
     * again (issue 278): only with the switch {@code on} and the text going to another service.
     */
    public static boolean asksAgain(boolean on, String was, String picked) { return on && !source(was).equals(source(picked)); }

    /** Whether the trimmed text {@code q} goes to the plugin: only with the switch {@code on} and 2 to 100 UTF-16 units. */
    public static boolean asks(boolean on, String q) { return on && q != null && q.length() >= MIN_TEXT && q.length() <= MAX_TEXT; }

    /** The cache key of a request (engine that receives the text, a newline, the text), or null when nothing is asked. */
    public static String key(boolean on, String engine, String q) { return asks(on, q) ? source(engine) + "\n" + q : null; }

    /** The provider's address for the text, as CONTRACT §2 writes it. */
    public static String request(String engine, String q) { return "content://" + SearchPlugin.PLUGIN + "/v1/suggest?engine=" + Search.encoded(source(engine)) + "&q=" + Search.encoded(q); }

    /** The plugin's rows as the search shows them: printable, at most 100 units, no empty row, no duplicate, not the text itself, at most 8. */
    public static List<String> rows(List<String> fromPlugin, String q) { List<String> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        seen.add(q.toLowerCase(Locale.ROOT));
        for (String raw : fromPlugin) {
            String s = Safe.printable(raw, MAX_TEXT);
            if (s.isEmpty() || !seen.add(s.toLowerCase(Locale.ROOT))) continue;
            rows.add(s);
            if (rows.size() == MAX_ROWS) break;
        }
        return rows; }

    /** The rows for {@code q}, asking the plugin only when {@code signatures} is SIGNATURE_MATCH; retries only an unreachable plugin. */
    public static List<String> fetch(int signatures, String q, Supplier<List<String>> ask) { if (SearchPlugin.state(signatures) != SearchPlugin.State.OK) return null;
        List<String> fromPlugin;
        try { fromPlugin = ask.get(); }
        catch (RuntimeException unavailable) { fromPlugin = attempt(ask); }
        return fromPlugin == null ? null : rows(fromPlugin, q); }

    /**
     * One try's outcome: the plugin's {@code rows}, or an unreachable plugin (thrown, so {@link #fetch} asks once more) when
     * its query never returned ({@code answered} false, a null cursor is an answer) and the try was not {@code cancelled}.
     */
    public static List<String> answer(List<String> rows, boolean answered, boolean cancelled) {
        if (rows == null && !answered && !cancelled) throw new IllegalStateException("plugin unreachable");
        return rows;
    }

    private static List<String> attempt(Supplier<List<String>> ask) {
        try { return ask.get(); } catch (RuntimeException unavailable) { return null; }
    }

    /** From the key asked {@code last} to {@code key} (null: nothing to ask), with {@code cached} saying whether its rows are known. */
    public static Next next(String last, String key, boolean cached) { return Objects.equals(last, key) ? Next.KEEP : key == null || cached ? Next.CANCEL : Next.WAIT; }

    private WebSuggest() {}
}
