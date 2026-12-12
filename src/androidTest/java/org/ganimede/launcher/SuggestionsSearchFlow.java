package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.anything;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * Issue 273, the search: with the Suggestions switch on and the plugin signed like Ganimede (e2e/suggestions), up to 8 web
 * suggestions at the end of the «Web» section, under the engine's row and my links' searches; a tap opens that search.
 * The test plugin answers 16 rows per text and engine (WebSuggestTest repeats them); these are the 8 Ganimede keeps.
 */
@RunWith(AndroidJUnit4.class)
public final class SuggestionsSearchFlow {
    /** One of my links with %s: a search there for what I typed («Cerca “meteo” su Wikipedia»). */
    private static final String MY_LINKS = "[{\"name\":\"Wikipedia\",\"uri\":\"https://it.wikipedia.org/wiki/%s\"}]";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @After public void noPlugin() { SuggestionsPlugin.absent(); }

    /** The 8 rows Ganimede shows of the test plugin's 16 for "meteo" and engine m (by hand: the long row cut at 100). */
    private static List<String> expected(String m) {
        String head = "meteo " + m + " ";
        List<String> rows = new ArrayList<>(List.of(head + 1, head + "x".repeat(100 - head.length())));
        for (int i = 2; i <= 7; i++) rows.add(head + i);
        return rows;
    }

    /**
     * The Specifica's flow with the default engine (rule 25: no layout of the user's to reproduce here): the switch turned on
     * in Settings, then the search shows DuckDuckGo's suggestions for what I type.
     */
    @Test public void defaultEngineFromTheSwitchToTheRows() throws Exception {
        SuggestionsPlugin.same();
        SuggestionsSettingsFlow.page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(SuggestionsSettingsFlow.KEY)).getRootView();
        SuggestionsSettingsFlow.tapSwitch();
        SuggestionsSettingsFlow.confirmationNames("DuckDuckGo");
        ganimede.changes(SuggestionsSettingsFlow.KEY, true,
                () -> WidgetPanelKit.answerConfirmation(R.id.ask_positive, android.R.id.message, page));
        ganimede.launchHome();
        search("meteo");
        awaitSuggestions();
        assertEquals("DuckDuckGo's suggestions, cleaned, at the end", expected("DuckDuckGo"), suggestions(rows()));
    }

    @Test public void rowsUnderMyLinkSearches() throws Exception {
        SuggestionsPlugin.same();
        List<String> without = rowsFor(ganimede.seed().putString("engine", "Brave Search").putString("custom_shortcuts", MY_LINKS), false);
        assertTrue("the «Web» section ends with the engine's row and my link's search: " + without, without.size() >= 2
                && without.get(without.size() - 2).startsWith("web_search_row|") && without.get(without.size() - 1).startsWith("link_search_row|"));
        List<String> with = rowsFor(ganimede.seed().putString("engine", "Brave Search").putString("custom_shortcuts", MY_LINKS)
                .putBoolean(SuggestionsSettingsFlow.KEY, true), true);
        assertTrue("more rows with the suggestions: " + with, with.size() > without.size());
        assertEquals("above the suggestions nothing changes", without, with.subList(0, without.size()));
        List<String> added = with.subList(without.size(), with.size());
        assertEquals("only suggestion rows after my link's search", added.size(), suggestions(added).size());
        assertEquals("exactly Brave's 8, in its order", expected("Brave Search"), suggestions(added));
    }

    @Test public void tapOpensTheSearch() throws Exception {
        tapOpens("Brave Search", "meteo Brave Search 1", "https://search.brave.com/search?q=meteo+Brave+Search+1");
    }

    /** Perplexity's suggestions come from DuckDuckGo, its search stays Perplexity's. */
    @Test public void tapWithPerplexityOpensPerplexity() throws Exception {
        tapOpens("Perplexity", "meteo DuckDuckGo 1", "https://www.perplexity.ai/search?q=meteo+DuckDuckGo+1");
    }

    private void tapOpens(String engine, String row, String page) throws Exception {
        SuggestionsPlugin.same();
        assertTrue(ganimede.seed().putString("engine", engine).putBoolean(SuggestionsSettingsFlow.KEY, true).commit());
        ganimede.launchHome();
        search("meteo");
        awaitSuggestions();
        List<String> rows = rows();
        int at = -1;
        for (int i = 0; i < rows.size() && at < 0; i++) if (rows.get(i).startsWith("web_suggestion|" + row + "|")) at = i;
        assertTrue("no suggestion row «" + row + "»", at >= 0);
        View list = WidgetPanelKit.capture(R.id.app_list);
        CalendarHomeFlow.Opened opened = CalendarHomeFlow.Opened.view();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(opened);
        try {
            onData(anything()).inAdapterView(withId(R.id.app_list)).atPosition(at).perform(click());
            ViewConditionIdlingResource.await("the suggestion opened nothing", list, v -> opened.intent != null);
        } finally {
            instrumentation.removeMonitor(opened);
        }
        assertEquals("the engine's search for the suggestion", Uri.parse(page), opened.intent.getData());
    }

    /** The search's rows for "meteo" on a Home launched with these prefs; with {@code suggestions}, once they have arrived. */
    private List<String> rowsFor(SharedPreferences.Editor prefs, boolean suggestions) throws InterruptedException {
        assertTrue(prefs.commit());
        ganimede.launchHome();
        search("meteo");
        if (suggestions) awaitSuggestions();
        return rows();
    }

    private static void search(String q) {
        WidgetPanelKit.awaitHomeFocus();
        onView(withId(R.id.home_screen)).perform(swipeUp());
        onView(withId(R.id.app_search)).perform(replaceText(q), closeSoftKeyboard());
    }

    /** The plugin's rows are in the list (they come all at once, after the pause and the plugin's answer). */
    private static void awaitSuggestions() {
        ViewConditionIdlingResource.await("web suggestion rows in the search", WidgetPanelKit.capture(R.id.app_list), v -> {
            ListView list = (ListView) v;
            ListAdapter adapter = list.getAdapter();
            for (int i = 0; i < adapter.getCount(); i++)
                if (adapter.getView(i, null, list).getId() == R.id.web_suggestion) return true;
            return false;
        });
    }

    /** Every row of the list in order, read from the adapter one position at a time: "id name|entry key|its texts". */
    private static List<String> rows() {
        int[] count = new int[1];
        onView(withId(R.id.app_list)).check((view, missing) -> {
            if (missing != null) throw missing;
            count[0] = ((ListView) view).getAdapter().getCount();
        });
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < count[0]; i++)
            onData(anything()).inAdapterView(withId(R.id.app_list)).atPosition(i).check((row, missing) -> {
                if (missing != null) throw missing;
                String id = row.getId() == View.NO_ID ? "-" : row.getResources().getResourceEntryName(row.getId());
                StringBuilder texts = new StringBuilder();
                for (TextView t : WidgetPanelKit.descendants(row, TextView.class)) texts.append('|').append(t.getText());
                rows.add(id + "|" + row.getTag(R.id.entry_key) + texts);
            });
        return rows;
    }

    /** The texts of the suggestion rows (their entry key), in order. */
    private static List<String> suggestions(List<String> rows) {
        List<String> out = new ArrayList<>();
        for (String r : rows) if (r.startsWith("web_suggestion|")) out.add(r.split("\\|", -1)[1]);
        return out;
    }
}
