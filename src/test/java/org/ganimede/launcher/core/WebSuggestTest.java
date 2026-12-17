package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Issue 273: when the search asks the Suggestions plugin, what it sends, and which of its rows it shows. */
public final class WebSuggestTest {
    /** The 16 rows the e2e test plugin (e2e/suggestions) answers for text q and engine m, repeated here: the core imports no module. */
    private static List<String> plugin(String q, String m) {
        List<String> rows = new ArrayList<>(List.of(q, q + " " + m + " 1", (q + " " + m + " 1").toUpperCase(java.util.Locale.ROOT), "",
                q + " " + m + " " + "x".repeat(150 - (q + " " + m + " ").length())));
        for (int i = 2; i <= 12; i++) rows.add(q + " " + m + " " + i);
        return rows;
    }

    public static void testEachEngineWithSuggestionsGivesItself() {
        for (String e : List.of("DuckDuckGo", "Brave Search", "Startpage", "Kagi", "Ecosia", "Qwant", "Bing", "Google"))
            eq(e, WebSuggest.source(e), e + " has its own suggestions");
    }

    public static void testPerplexityAndAnUnknownEngineGiveDuckDuckGo() {
        eq("DuckDuckGo", WebSuggest.source("Perplexity"), "Perplexity has no suggestion service: DuckDuckGo's");
        eq("DuckDuckGo", WebSuggest.source("Yahoo"), "an unknown engine name: DuckDuckGo's");
    }

    // Issue 278, point 5 (user 17/12). API asked of the dev: WebSuggest.asksAgain(on, was, picked), whether picking an engine
    // in Settings reopens the Suggestions consent: only with the switch on and when the text would go to another service.

    public static void testAnEngineSendingElsewhereAsksTheConsentAgain() {
        yes(WebSuggest.asksAgain(true, "DuckDuckGo", "Google"), "consent given for DuckDuckGo, Google picked: what is typed would go to Google unasked");
        yes(WebSuggest.asksAgain(true, "Perplexity", "Bing"), "Perplexity sends to DuckDuckGo, Bing to Bing: another service");
        yes(WebSuggest.asksAgain(true, null, "Kagi"), "no engine saved yet is DuckDuckGo: Kagi is another service");
    }

    public static void testAnEngineSendingToTheSameServiceAsksNothing() {
        yes(!WebSuggest.asksAgain(true, "DuckDuckGo", "Perplexity"), "Perplexity's suggestions come from DuckDuckGo: no dialog");
        yes(!WebSuggest.asksAgain(true, "Google", "Google"), "the same engine tapped again: no dialog");
        yes(!WebSuggest.asksAgain(true, null, "DuckDuckGo"), "no engine saved yet is DuckDuckGo: picking it asks nothing");
    }

    public static void testWithSuggestionsOffAnEngineAsksNothing() {
        yes(!WebSuggest.asksAgain(false, "DuckDuckGo", "Google"), "the switch off: nothing is sent, the switch's own dialog asks when it is turned on");
    }

    public static void testNothingIsAskedWithTheSwitchOff() {
        yes(!WebSuggest.asks(false, "meteo"), "switch off: the text never leaves");
    }

    public static void testOnlyTwoToAHundredCharactersAreAsked() {
        yes(!WebSuggest.asks(true, ""), "nothing typed");
        yes(!WebSuggest.asks(true, "m"), "one character");
        yes(WebSuggest.asks(true, "me"), "two characters");
        yes(WebSuggest.asks(true, "a".repeat(100)), "a hundred characters");
        yes(!WebSuggest.asks(true, "a".repeat(101)), "a hundred and one characters");
    }

    public static void testNumbersAndEmailsAreAskedToo() {
        yes(WebSuggest.asks(true, "333 1234567"), "a phone number goes to the engine (decision 4)");
        yes(WebSuggest.asks(true, "a@b.it"), "an email goes to the engine (decision 4)");
    }

    public static void testNoKeyWhenNothingIsAsked() {
        eq(null, WebSuggest.key(false, "Brave Search", "meteo"), "switch off");
        eq(null, WebSuggest.key(true, "Brave Search", "m"), "one character");
    }

    public static void testTheKeyIsTheReceivingEngineThenTheText() {
        eq("Brave Search\nmeteo", WebSuggest.key(true, "Brave Search", "meteo"), "Brave's own suggestions");
        eq("DuckDuckGo\nmeteo", WebSuggest.key(true, "Perplexity", "meteo"), "Perplexity's text goes to DuckDuckGo");
        yes(!WebSuggest.key(true, "Bing", "meteo").equals(WebSuggest.key(true, "Google", "meteo")), "another engine, another key");
    }

    public static void testTheRequestIsTheContractsAddress() {
        eq("content://org.ganimede.suggestions/v1/suggest?engine=Brave+Search&q=citt%C3%A0+pi%C3%B9",
                WebSuggest.request("Brave Search", "città più"), "CONTRACT §5, first vector");
        eq("content://org.ganimede.suggestions/v1/suggest?engine=DuckDuckGo&q=a%26b%3Dc",
                WebSuggest.request("DuckDuckGo", "a&b=c"), "CONTRACT §5, second vector");
        eq("content://org.ganimede.suggestions/v1/suggest?engine=DuckDuckGo&q=a",
                WebSuggest.request("DuckDuckGo", "a"), "CONTRACT §5, third vector");
    }

    public static void testTheTestPluginsSixteenRowsGiveTheEightExpected() {
        eq(List.of("meteo Brave Search 1", "meteo Brave Search " + "x".repeat(81), "meteo Brave Search 2", "meteo Brave Search 3",
                        "meteo Brave Search 4", "meteo Brave Search 5", "meteo Brave Search 6", "meteo Brave Search 7"),
                WebSuggest.rows(plugin("meteo", "Brave Search"), "meteo"),
                "the text itself, the upper-case double and the empty row go; the long row is cut at 100; then the first 8");
    }

    public static void testTheTypedTextIsNotARowWhateverItsCase() {
        eq(List.of("meteo oggi"), WebSuggest.rows(List.of("Meteo", "meteo oggi", "METEO"), "meteo"), "Meteo and METEO are what I typed");
    }

    public static void testDirectionMarksAndLineBreaksLeaveTheRows() {
        eq(List.of("meteo oggi", "meteo domani"), WebSuggest.rows(List.of("meteo‮ oggi", "meteo\ndomani", "‮", " meteo\n"), "meteo"),
                "U+202E goes, a line break becomes a space; a row left empty or equal to the text goes too");
    }

    public static void testNoRowsGiveNoRowsNeverNull() {
        eq(List.of(), WebSuggest.rows(List.of(), "meteo"), "the engine had nothing");
    }

    public static void testThePluginIsNotAskedUnlessSignedLikeGanimede() {
        for (int signatures : new int[]{-4, -3, 1}) {
            int[] asked = {0};
            eq(null, WebSuggest.fetch(signatures, "meteo", () -> { asked[0]++; return List.of("meteo oggi"); }),
                    "checkSignatures " + signatures + ": no answer");
            eq(0, asked[0], "checkSignatures " + signatures + ": the plugin is never asked");
        }
    }

    public static void testTheSignedPluginIsAskedOnce() {
        int[] asked = {0};
        eq(List.of("meteo oggi"), WebSuggest.fetch(0, "meteo", () -> { asked[0]++; return List.of("meteo", "meteo oggi"); }),
                "SIGNATURE_MATCH: its rows, cleaned");
        eq(1, asked[0], "asked once");
    }

    public static void testANullAnswerIsNotAskedAgain() {
        int[] asked = {0};
        eq(null, WebSuggest.fetch(0, "prova", () -> { asked[0]++; return null; }),
                "the plugin answered null: nothing to cache");
        eq(1, asked[0], "a null cursor is the plugin's answer, not an unreachable plugin");
    }

    /** Phone report 12/12: the first call after a pause throws (cold plugin, stale connection) and the same text never asks again. */
    public static void testAThrowingFirstCallIsAskedOnceMore() {
        int[] asked = {0};
        eq(List.of("prova sinonimo"), WebSuggest.fetch(0, "prova", () -> {
            if (asked[0]++ == 0) throw new IllegalStateException("plugin died");
            return List.of("prova", "prova sinonimo");
        }), "the first call threw: the second answers");
        eq(2, asked[0], "asked twice");
    }

    public static void testTwoThrowingCallsStopAfterTheSecond() {
        int[] asked = {0};
        Supplier<List<String>> throwing = () -> { asked[0]++; throw new IllegalStateException("plugin died"); };
        eq(null, WebSuggest.fetch(0, "prova", throwing), "both calls threw: no rows");
        eq(2, asked[0], "never a third call");
    }

    public static void testAnEmptyAnswerIsNotAskedAgain() {
        int[] asked = {0};
        WebSuggest.fetch(0, "prova", () -> { asked[0]++; return List.of(); });
        eq(1, asked[0], "an empty answer is an answer: not asked again");
    }

    public static void testAQueryThatNeverReturnedAndWasNotCancelledIsUnreachable() {
        try {
            WebSuggest.answer(null, false, false);
            yes(false, "a dead plugin, no answer and no cancel: fetch must be told to ask again");
        } catch (IllegalStateException unreachable) {
            eq("plugin unreachable", unreachable.getMessage(), "the reason");
        }
    }

    public static void testANullAnswerIsAnAnswer() {
        eq(null, WebSuggest.answer(null, true, false), "client.query returned a null cursor: the engine failed, not the plugin");
    }

    public static void testACancelledAttemptIsNotAskedAgain() {
        eq(null, WebSuggest.answer(null, false, true), "the 3 s cut or a newer text: no second try");
        eq(null, WebSuggest.answer(null, true, true), "answered, then cancelled: no second try");
    }

    public static void testRowsAreTheAnswer() {
        eq(List.of("meteo oggi"), WebSuggest.answer(List.of("meteo oggi"), true, false), "the plugin's rows go on");
        eq(List.of(), WebSuggest.answer(List.of(), true, false), "no rows is an answer too");
    }

    public static void testTheSameKeyKeepsWhatIsPending() {
        eq(WebSuggest.Next.KEEP, WebSuggest.next("Bing\nmeteo", "Bing\nmeteo", false), "same text, same engine");
        eq(WebSuggest.Next.KEEP, WebSuggest.next(null, null, false), "still nothing to ask");
    }

    public static void testANewKeyNotReadWaitsBeforeAsking() {
        eq(WebSuggest.Next.WAIT, WebSuggest.next("Bing\nmeteo", "Bing\nmeteo r", false), "one more letter");
        eq(WebSuggest.Next.WAIT, WebSuggest.next(null, "Bing\nme", false), "the second letter");
    }

    public static void testANewKeyAlreadyReadOrNoKeyCancels() {
        eq(WebSuggest.Next.CANCEL, WebSuggest.next("Bing\nmeteo r", "Bing\nmeteo", true), "back to a text already read");
        eq(WebSuggest.Next.CANCEL, WebSuggest.next("Bing\nme", null, false), "back to one letter");
    }
}
