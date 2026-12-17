package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.res.Resources;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.function.BooleanSupplier;

/** G2 RED: the approved settings page and its consent, using the real rows and saved preferences. */
@RunWith(AndroidJUnit4.class)
public final class PhotoEngineFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    @After public void noPlugin() { SuggestionsPlugin.absent(); }

    /** Rule 25: the mock's Italian page, Foglia accent, default None, plugin already installed. */
    @Test public void rowOpensThePage() throws Exception {
        SuggestionsPlugin.same();
        SuggestionsSettingsFlow.page(ganimede, ganimede.seed().putInt("accent", 0xFFA8D672));
        onView(withId(R.id.settings_photo_engine)).check((row, missing) -> {
            if (missing != null) throw missing;
            ViewGroup card = (ViewGroup) row.getParent();
            int at = card.indexOfChild(row);
            assertEquals("under the Suggestions switch", "web_suggestions", card.getChildAt(at - 1).getTag());
            assertEquals("before uninstall", R.id.settings_suggestions_uninstall, card.getChildAt(at + 1).getId());
            assertEquals("approved row and default value", "Motore foto. Nessuno", String.valueOf(row.getContentDescription()));
            View mark = row.findViewById(R.id.settings_photo_engine_icon);
            assertNotNull("camera glyph in the row", mark);
            assertTrue("glyph is visible", mark.isShown());
        });
        IconsCardFlow.tap(withId(R.id.settings_photo_engine));
        titleIsPhotoEngine();
        String[] engines = {"None", "Google Lens", "Bing", "TinEye"};
        for (int i = 0; i < engines.length; i++) {
            final int index = i;
            onView(choice(engines[i])).check((row, missing) -> {
                if (missing != null) throw missing;
                ViewGroup card = (ViewGroup) row.getParent();
                assertEquals("exactly four choices", 4, card.getChildCount());
                assertSame("approved order", row, card.getChildAt(index));
                assertSelection(row, index == 0);
                if (index == 0) assertEquals("translated None", "Nessuno",
                        WidgetPanelKit.descendants(row, TextView.class).get(0).getText().toString());
            });
        }
    }

    @Test public void rowNeedsTheInstalledPlugin() throws Exception {
        SuggestionsPlugin.absent();
        SuggestionsSettingsFlow.page(ganimede, ganimede.seed());
        onView(withId(R.id.settings_photo_engine)).check(doesNotExist());
    }

    @Test public void rowRemainsAvailableWhenSuggestionsAreOff() throws Exception {
        SuggestionsPlugin.same();
        SuggestionsSettingsFlow.page(ganimede, ganimede.seed().putBoolean("web_suggestions", false));
        IconsCardFlow.tap(withId(R.id.settings_photo_engine));
        titleIsPhotoEngine();
    }

    @Test public void pickingAnEngineAsksFirst() throws Exception {
        open("None");
        View previous = WidgetPanelKit.capture(choice("None"));
        View page = previous.getRootView();
        pick("Bing");
        confirmation("Bing");
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> assertSelection(previous, true));
        assertEquals("not saved while asking", "None", engine());
        WidgetPanelKit.answerConfirmation(R.id.ask_negative, android.R.id.message, page);
        assertEquals("Cancel leaves the previous engine", "None", engine());
        selected("None");
        pick("Bing");
        confirmation("Bing");
        ganimede.changes("photo_engine", "Bing", () -> WidgetPanelKit.answerConfirmation(R.id.ask_positive, android.R.id.message, page));
        selected("Bing");
    }

    @Test public void cancellingADifferentEngineKeepsThePreviousOne() throws Exception {
        open("Bing");
        View previous = WidgetPanelKit.capture(choice("Bing"));
        View page = previous.getRootView();
        pick("TinEye");
        confirmation("TinEye");
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> assertSelection(previous, true));
        assertEquals("Bing while asking", "Bing", engine());
        WidgetPanelKit.answerConfirmation(R.id.ask_negative, android.R.id.message, page);
        selected("Bing");
        assertEquals("Cancel keeps Bing", "Bing", engine());
    }

    @Test public void anotherEngineNeedsFreshConsent() throws Exception {
        open("Bing");
        View page = WidgetPanelKit.capture(choice("Bing")).getRootView();
        pick("TinEye");
        confirmation("TinEye");
        ganimede.changes("photo_engine", "TinEye", () -> WidgetPanelKit.answerConfirmation(R.id.ask_positive, android.R.id.message, page));
        selected("TinEye");
    }

    @Test public void noneAndTheCurrentEngineDoNotAsk() throws Exception {
        open("Bing");
        pick("Bing");
        onView(withId(android.R.id.message)).check(doesNotExist());
        selected("Bing");
        ganimede.changes("photo_engine", "None", () -> pick("None"));
        selected("None");
        onView(withId(android.R.id.message)).check(doesNotExist());
    }

    @Test public void rotationDismissesConsentWithoutChangingTheEngine() throws Exception {
        Activity settings = open("Bing");
        pick("Google Lens");
        confirmation("Google Lens");
        ganimede.awaitResumed(ganimede.settingsClass(),
                () -> InstrumentationRegistry.getInstrumentation().runOnMainSync(settings::recreate));
        onView(withId(android.R.id.message)).check(doesNotExist());
        assertEquals("recreation grants no consent", "Bing", engine());
    }

    /**
     * Issue 278 (S12, user 17/12): another app's window over the consent, on «Attiva» or only on the title and the text,
     * cannot make it take a tap: photo search stays off and the dialog still asks.
     */
    @Test public void theConsentIgnoresTouchesUnderAnOverlay() throws Exception {
        open("None");
        pick("Google Lens");
        confirmation("Google Lens");
        dropsCoveredTaps(R.id.ask_positive, "«Attiva» of «Attivare la ricerca da foto?»", () -> !"None".equals(engine()));
    }

    /**
     * Issue 278 (S12, user 17/12): the consent button {@code id} drops a tap that reached it through another app's window,
     * the point tapped covered (FLAG_WINDOW_IS_OBSCURED) or only another part of the window (FLAG_WINDOW_IS_PARTIALLY_OBSCURED,
     * API 29): nothing is given ({@code given} stays false) and the dialog still asks. The message saying another app covers
     * the screen is a toast, not read (rule 23): which taps are dropped is SafeTest's (Safe.covered).
     */
    static void dropsCoveredTaps(int id, String what, BooleanSupplier given) {
        View button = WidgetPanelKit.captureInDialog(id);
        String[] covers = {"the point tapped covered (FLAG_WINDOW_IS_OBSCURED)", "only another part of the dialog covered (FLAG_WINDOW_IS_PARTIALLY_OBSCURED)"};
        int[] flags = {MotionEvent.FLAG_WINDOW_IS_OBSCURED, MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED};
        for (int i = 0; i < flags.length; i++) {
            WidgetPanelKit.inFocusedDialog(id).perform(WidgetPanelKit.tapThroughAnotherWindow(flags[i]));
            assertFalse(what + " took a tap through another app's window, " + covers[i] + ": the consent was given unseen", given.getAsBoolean());
            assertTrue(what + " closed its dialog on a tap through another app's window, " + covers[i], button.isAttachedToWindow());
        }
    }

    private Activity open(String engine) throws Exception {
        SuggestionsPlugin.same();
        assertTrue(ganimede.seed().putString("photo_engine", engine).commit());
        Activity settings = ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_search));
        IconsCardFlow.tap(withId(R.id.settings_photo_engine));
        titleIsPhotoEngine();
        return settings;
    }

    private String engine() { return ganimede.prefs().getString("photo_engine", "None"); }
    private static Matcher<View> choice(String engine) {
        return allOf(withId(R.id.settings_choice), withTagValue(is((Object) engine)));
    }
    private static void pick(String engine) { IconsCardFlow.tap(choice(engine)); }
    private static void selected(String engine) {
        for (String value : new String[]{"None", "Google Lens", "Bing", "TinEye"})
            onView(choice(value)).check((row, missing) -> {
                if (missing != null) throw missing;
                assertSelection(row, engine.equals(value));
            });
    }
    private static void assertSelection(View row, boolean selected) {
        android.view.accessibility.AccessibilityNodeInfo node = row.createAccessibilityNodeInfo();
        try {
            assertTrue("choice is checkable", node.isCheckable());
            assertEquals("accessible selection", selected, node.isChecked());
        } finally { node.recycle(); }
        ViewGroup group = (ViewGroup) row;
        assertEquals("visible check mark agrees", selected ? View.VISIBLE : View.INVISIBLE,
                group.getChildAt(group.getChildCount() - 1).getVisibility());
    }
    private static void titleIsPhotoEngine() {
        onView(withId(R.id.settings_title)).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("page title", "Motore foto", ((TextView) view).getText().toString());
        });
    }
    private static void confirmation(String engine) {
        WidgetPanelKit.inFocusedDialog(android.R.id.message).check((view, missing) -> {
            if (missing != null) throw missing;
            TextView message = (TextView) view;
            assertEquals("approved text without final full stop", "Le foto vanno a " + engine + ", un servizio di rete non libero", message.getText().toString());
            TextView title = view.getRootView().findViewById(Resources.getSystem().getIdentifier("alertTitle", "id", "android"));
            assertNotNull(title);
            assertEquals("approved title", "Attivare la ricerca da foto?", title.getText().toString());
            assertEquals(sp(view, 16), message.getTextSize(), .5f);
        });
        int[] ids = {R.id.ask_positive, R.id.ask_negative};
        String[] texts = {"Attiva", "Annulla"};
        for (int i = 0; i < ids.length; i++) {
            final String expected = texts[i];
            WidgetPanelKit.inFocusedDialog(ids[i]).check((view, missing) -> {
                if (missing != null) throw missing;
                assertEquals(expected, ((TextView) view).getText().toString());
                assertEquals(sp(view, 15), ((TextView) view).getTextSize(), .5f);
            });
        }
    }
    private static float sp(View view, int value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, view.getResources().getDisplayMetrics());
    }
}
