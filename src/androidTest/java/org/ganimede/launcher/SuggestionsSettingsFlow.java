package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.openLinkWithUri;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.Layout;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 273, Settings › «Ricerca e scorciatoie»: the Suggestions switch in the «Cerca» card, what a tap on it does with the
 * plugin absent, signed with another key or signed like Ganimede (e2e/suggestions), its three popups, and the uninstall row.
 * Texts are the Specifica's, in Italian (the seed's language).
 */
@RunWith(AndroidJUnit4.class)
public final class SuggestionsSettingsFlow {
    static final String RELEASE = "https://github.com/ganimede-launcher/ganimede-suggestions/releases/tag/v0.0.1";
    static final String GROUP = "https://t.me/ganimede_launcher";
    static final String KEY = "web_suggestions";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @After public void noPlugin() { SuggestionsPlugin.absent(); }

    @Test public void myShortcutsCardComesFirst() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        int shortcuts = SettingsPagesFlow.top(withId(R.id.settings_shortcuts)), search = SettingsPagesFlow.top(SettingsPress.toggle("swipe_search")),
                engines = SettingsPagesFlow.top(allOf(withId(R.id.settings_choice), withTagValue(is((Object) "DuckDuckGo"))));
        assertTrue("«Le mie scorciatoie» above «Cerca» (" + shortcuts + " < " + search + ")", shortcuts < search);
        assertTrue("«Cerca» above «Motore di ricerca web» (" + search + " < " + engines + ")", search < engines);
    }

    @Test public void theSwitchSitsUnderSearchAndroidSettings() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        onView(SettingsPress.toggle(KEY)).check((row, missing) -> {
            if (missing != null) throw missing;
            ViewGroup card = (ViewGroup) row.getParent();
            View above = card.getChildAt(card.indexOfChild(row) - 1);
            assertEquals("the row above is a switch", R.id.settings_toggle, above.getId());
            assertEquals("the row above is «Cerca nelle impostazioni di Android»", "search_settings", above.getTag());
        });
    }

    @Test public void theSwitchSaysSuggestionsFromTheSearchEngine() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        onView(SettingsPress.toggle(KEY)).check((row, missing) -> {
            if (missing != null) throw missing;
            assertEquals("title, then the line under it", "Suggestions. Suggerimenti dal motore di ricerca", String.valueOf(row.getContentDescription()));
        });
    }

    /** Decision 25: the white tile (ic_light, #F6EEE3) on the dark theme. */
    @Test public void pluginMarkIsTheLightTileOnTheDarkTheme() throws Exception {
        markIsTile(true, 0xFFF6EEE3, 0xFF2A1A14);
    }

    /** Decision 25: the black tile (ic_dark, #2A1A14) on the light theme. */
    @Test public void pluginMarkIsTheDarkTileOnTheLightTheme() throws Exception {
        markIsTile(false, 0xFF2A1A14, 0xFFF6EEE3);
    }

    /**
     * The plugin's icon, untinted, in the switch row's 40 dp mark: its tile colour covers more of it than the other tile's
     * (the other colour is only the orbit and the bar's outline). Read from the view drawn alone, not from the screen.
     */
    private void markIsTile(boolean night, int tile, int other) throws Exception {
        SuggestionsPlugin.same();
        ganimede.night(night);
        page(ganimede, ganimede.seed());
        View mark = WidgetPanelKit.capture(allOf(withId(R.id.settings_suggestions_icon), isDescendantOfA(SettingsPress.toggle(KEY))));
        int side = Math.round(40 * mark.getResources().getDisplayMetrics().density);
        assertEquals("the mark is 40 dp wide (px)", side, mark.getWidth(), 1);
        assertEquals("the mark is 40 dp high (px)", side, mark.getHeight(), 1);
        Bitmap[] drawn = new Bitmap[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> drawn[0] = Pictures.draw(mark));
        int tilePixels = Pictures.count(drawn[0], tile), otherPixels = Pictures.count(drawn[0], other);
        assertTrue("night " + night + ": the tile " + Pictures.hex(tile) + " (" + tilePixels + " px) covers more than "
                + Pictures.hex(other) + " (" + otherPixels + " px)", tilePixels > otherPixels);
    }

    @Test public void noMarkWithoutThePlugin() throws Exception {
        SuggestionsPlugin.absent();
        page(ganimede, ganimede.seed());
        onView(SettingsPress.toggle(KEY)).check((row, missing) -> { if (missing != null) throw missing; }); // the switch is there
        onView(withId(R.id.settings_suggestions_icon)).check(doesNotExist());
    }

    @Test public void pluginMissingOffersGitHub() throws Exception {
        SuggestionsPlugin.absent();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        CalendarHomeFlow.Opened opened = CalendarHomeFlow.Opened.view();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(opened);
        try {
            tapSwitch();
            WidgetPanelKit.tapInSheet(R.id.settings_suggestions_github);
            ViewConditionIdlingResource.await("«GitHub» opened nothing", page, v -> opened.intent != null);
        } finally {
            instrumentation.removeMonitor(opened);
        }
        assertEquals("the plugin's exact release, never «latest»", Uri.parse(RELEASE), opened.intent.getData());
        assertNotEquals("still off", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
    }

    @Test public void foreignSignatureIsRefused() throws Exception {
        SuggestionsPlugin.foreign();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        tapSwitch();
        WidgetPanelKit.inFocusedDialog(android.R.id.message).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("the error, then the group's link on its own line",
                    "Il plugin non ha la firma di Ganimede. Assicurati di averlo installato dalla fonte ufficiale e se il problema "
                            + "persiste avvisa nel gruppo di supporto\nt.me/ganimede_launcher",
                    ((TextView) view).getText().toString().replace("⁠", ""));
            View title = alertTitle(view);
            assertTrue("the error has no title", title == null || !title.isShown());
        });
        buttonSays(R.id.ask_positive, "GitHub");
        buttonSays(R.id.ask_negative, "Chiudi");
        WidgetPanelKit.answerConfirmation(R.id.ask_negative, android.R.id.message, page);
        assertNotEquals("«Chiudi» leaves it off", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        switchShows(false);
    }

    @Test public void foreignPluginShowsOffAndClearsTheSwitch() throws Exception {
        SuggestionsPlugin.foreign();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        switchShows(false);
        ganimede.awaitPref(KEY, "no longer true", v -> !Boolean.TRUE.equals(v));
    }

    @Test public void foreignSignatureOffersGitHub() throws Exception {
        SuggestionsPlugin.foreign();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        CalendarHomeFlow.Opened opened = CalendarHomeFlow.Opened.view();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(opened);
        try {
            tapSwitch();
            WidgetPanelKit.tapInSheet(R.id.ask_positive);
            ViewConditionIdlingResource.await("«GitHub» opened nothing", page, v -> opened.intent != null);
        } finally {
            instrumentation.removeMonitor(opened);
        }
        assertEquals("the plugin's exact release", Uri.parse(RELEASE), opened.intent.getData());
    }

    @Test public void foreignSignatureLinksTheGroup() throws Exception {
        SuggestionsPlugin.foreign();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        tapSwitch();
        WidgetPanelKit.inFocusedDialog(android.R.id.message).check((view, missing) -> {
            if (missing != null) throw missing;
            TextView message = (TextView) view;
            assertTrue("the link can be tapped", message.getMovementMethod() instanceof LinkMovementMethod);
            Spanned text = (Spanned) message.getText();
            URLSpan[] links = text.getSpans(0, text.length(), URLSpan.class);
            assertEquals("one link", 1, links.length);
            assertEquals("the support group", GROUP, links[0].getURL());
            int start = text.getSpanStart(links[0]), end = text.getSpanEnd(links[0]);
            Layout layout = message.getLayout();
            int line = layout.getLineForOffset(start);
            assertEquals("the link starts its own line", layout.getLineStart(line), start);
            assertEquals("the link is whole on that line", line, layout.getLineForOffset(end - 1));
        });
        CalendarHomeFlow.Opened opened = CalendarHomeFlow.Opened.view();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(opened);
        try {
            WidgetPanelKit.inFocusedDialog(android.R.id.message).perform(openLinkWithUri(GROUP));
            ViewConditionIdlingResource.await("the link opened nothing", page, v -> opened.intent != null);
        } finally {
            instrumentation.removeMonitor(opened);
        }
        assertEquals("the group's page", Uri.parse(GROUP), opened.intent.getData());
    }

    @Test public void confirmPopupTextIsLarger() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        tapSwitch();
        larger("the confirmation");
    }

    @Test public void errorPopupTextIsLarger() throws Exception {
        SuggestionsPlugin.foreign();
        page(ganimede, ganimede.seed());
        tapSwitch();
        larger("the signature error");
    }

    /** Decisions 30-31: message at 16 sp, buttons at 15 sp, no full stop at the end. */
    private static void larger(String what) {
        WidgetPanelKit.inFocusedDialog(android.R.id.message).check((view, missing) -> {
            if (missing != null) throw missing;
            TextView message = (TextView) view;
            assertEquals(what + ": the message at 16 sp (px)", sp(message, 16), message.getTextSize(), 0.5f);
            String text = message.getText().toString().trim();
            assertFalse(what + " ends with a full stop: " + text, text.endsWith("."));
        });
        for (int button : new int[]{R.id.ask_positive, R.id.ask_negative})
            onView(withId(button)).inRoot(WidgetPanelKit.dialogWith(android.R.id.message)).check((view, missing) -> {
                if (missing != null) throw missing;
                assertEquals(what + ": the buttons at 15 sp (px)", sp(view, 15), ((TextView) view).getTextSize(), 0.5f);
            });
    }

    /** The Specifica's flow with the default engine, up to the switch: the confirmation names DuckDuckGo, «Attiva» turns it on. */
    @Test public void confirmTurnsOn() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        tapSwitch();
        confirmationNames("DuckDuckGo");
        assertNotEquals("nothing saved while it asks", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        buttonSays(R.id.ask_positive, "Attiva");
        ganimede.changes(KEY, true, () -> WidgetPanelKit.answerConfirmation(R.id.ask_positive, android.R.id.message, page));
        switchShows(true);
    }

    /**
     * Issue 278 (S12, user 17/12): another app's window over the consent, on «Attiva» or only on the title and the text,
     * cannot make it take a tap: the suggestions stay off and the dialog still asks.
     */
    @Test public void theConsentIgnoresTouchesUnderAnOverlay() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        tapSwitch();
        confirmationNames("DuckDuckGo");
        PhotoEngineFlow.dropsCoveredTaps(R.id.ask_positive, "«Attiva» of «Attivare i suggerimenti di ricerca web?»",
                () -> Boolean.TRUE.equals(ganimede.prefs().getAll().get(KEY)));
    }

    /** Issue 278, point 5 (user 17/12): suggestions on, an engine that sends the text to another service asks the consent again. */
    @Test public void anEngineSendingElsewhereAsksTheConsentAgain() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        pickEngine("Google");
        confirmationNames("Google");
        assertNotEquals("off while it asks: nothing typed goes to Google before «Attiva»", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        ganimede.changes(KEY, true, () -> WidgetPanelKit.answerConfirmation(R.id.ask_positive, android.R.id.message, page));
        switchShows(true);
        assertEquals("the engine picked", "Google", ganimede.prefs().getString("engine", null));
    }

    @Test public void cancellingTheNewEnginesConsentLeavesSuggestionsOff() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        pickEngine("Google");
        confirmationNames("Google");
        WidgetPanelKit.answerConfirmation(R.id.ask_negative, android.R.id.message, page);
        assertNotEquals("«Annulla»: the suggestions stay off", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        switchShows(false);
        assertEquals("the engine is still the one picked", "Google", ganimede.prefs().getString("engine", null));
    }

    @Test public void anEngineSendingToTheSameServiceAsksNothing() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        ganimede.changes("engine", "Perplexity", () -> pickEngine("Perplexity"));
        onView(withId(android.R.id.message)).check(doesNotExist());
        assertEquals("Perplexity's suggestions come from DuckDuckGo: still on", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        switchShows(true);
    }

    @Test public void cancelKeepsOff() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(SettingsPress.toggle(KEY)).getRootView();
        tapSwitch();
        buttonSays(R.id.ask_negative, "Annulla");
        WidgetPanelKit.answerConfirmation(R.id.ask_negative, android.R.id.message, page);
        assertNotEquals("«Annulla» leaves it off", Boolean.TRUE, ganimede.prefs().getAll().get(KEY));
        switchShows(false);
    }

    @Test public void confirmationWithPerplexityNamesDuckDuckGo() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed().putString("engine", "Perplexity"));
        tapSwitch();
        confirmationNames("DuckDuckGo");
    }

    @Test public void turningOffIsImmediate() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        switchShows(true);
        ganimede.changes(KEY, false, SuggestionsSettingsFlow::tapSwitch);
        switchShows(false);
        onView(withId(android.R.id.message)).check(doesNotExist());
    }

    @Test public void missingPluginShowsOffAndClearsTheSwitch() throws Exception {
        SuggestionsPlugin.absent();
        page(ganimede, ganimede.seed().putBoolean(KEY, true));
        switchShows(false);
        ganimede.awaitPref(KEY, "no longer true", v -> !Boolean.TRUE.equals(v));
    }

    @Test public void uninstallRow() throws Exception {
        SuggestionsPlugin.same();
        page(ganimede, ganimede.seed());
        View page = WidgetPanelKit.capture(withId(R.id.settings_suggestions_uninstall)).getRootView();
        onView(withId(R.id.settings_suggestions_uninstall)).check((row, missing) -> {
            if (missing != null) throw missing;
            assertEquals("the row's name", "Disinstalla plugin di ricerca", String.valueOf(row.getContentDescription()));
        });
        CalendarHomeFlow.Opened deleting = new CalendarHomeFlow.Opened(i -> Intent.ACTION_DELETE.equals(i.getAction()));
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(deleting);
        try {
            IconsCardFlow.tap(withId(R.id.settings_suggestions_uninstall));
            ViewConditionIdlingResource.await("«Disinstalla plugin di ricerca» asked nothing", page, v -> deleting.intent != null);
        } finally {
            instrumentation.removeMonitor(deleting);
        }
        assertEquals("Android's uninstall pop-up for the plugin", Uri.parse("package:org.ganimede.suggestions"), deleting.intent.getData());
    }

    @Test public void uninstallRowNeedsThePlugin() throws Exception {
        SuggestionsPlugin.absent();
        page(ganimede, ganimede.seed());
        onView(SettingsPress.toggle(KEY)).check((row, missing) -> { if (missing != null) throw missing; }); // the page is drawn
        onView(withId(R.id.settings_suggestions_uninstall)).check(doesNotExist());
    }

    // ---- shared with SuggestionsSearchFlow

    /** Settings › «Ricerca e scorciatoie», with these prefs written first. */
    static void page(GanimedeRule ganimede, SharedPreferences.Editor prefs) throws InterruptedException {
        assertTrue(prefs.commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_search));
        onView(SettingsPress.toggle("swipe_search")).check((row, missing) -> { if (missing != null) throw missing; });
    }

    private static void pickEngine(String engine) {
        IconsCardFlow.tap(allOf(withId(R.id.settings_choice), withTagValue(is((Object) engine))));
    }

    static void tapSwitch() {
        IconsCardFlow.tap(SettingsPress.toggle(KEY));
    }

    /** The confirmation, with {@code engine} as the one that receives the text. */
    static void confirmationNames(String engine) {
        WidgetPanelKit.inFocusedDialog(android.R.id.message).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("the confirmation", "Quello che scrivi nella ricerca va a " + engine + ". Ganimede non sarà più offline",
                    ((TextView) view).getText().toString());
            TextView title = alertTitle(view);
            assertEquals("its title", "Attivare i suggerimenti di ricerca web?", title.getText().toString());
        });
    }

    private static void switchShows(boolean on) {
        onView(allOf(withId(R.id.settings_toggle_switch), isDescendantOfA(SettingsPress.toggle(KEY)))).check(matches(on ? isChecked() : isNotChecked()));
    }

    private static void buttonSays(int id, String text) {
        onView(withId(id)).inRoot(WidgetPanelKit.dialogWith(android.R.id.message)).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("the button", text, ((TextView) view).getText().toString());
        });
    }

    /** The AlertDialog's own title view (android's internal id alertTitle, not in the public R), or null. */
    private static TextView alertTitle(View inDialog) {
        return inDialog.getRootView().findViewById(android.content.res.Resources.getSystem().getIdentifier("alertTitle", "id", "android"));
    }

    private static float sp(View view, float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, view.getResources().getDisplayMetrics());
    }
}
