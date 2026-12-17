package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Set;

/**
 * Issue 276 (B2, N5): "Salva" of a choice keeps what its list did not show (Specifica 5, FolderOrder.chosen): a work
 * profile's app chosen from the Home's menu, a paused profile's, a calendar not on the phone now. No work profile here: the
 * saved choices name apps and calendars this phone does not list (invented keys, no personal data). Ids for the dev:
 * R.id.settings_music_apps on "Scegli le app musicali", R.id.settings_choose_calendars on "Scegli i calendari".
 */
@RunWith(AndroidJUnit4.class)
public final class SettingsChoicesKeepFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private ActivityScenario<Activity> settings;
    private CalendarKit calendar;

    @After public void close() {
        if (settings != null) settings.close();
        if (calendar != null) calendar.close();
    }

    @Test public void musicAppsKeepAnAppTheListDoesNotShow() {
        Set<String> chosen = Set.of("org.example/.Player#10");
        assertTrue(ganimede.seed().putStringSet("music_apps", chosen).commit());
        settings = SettingsPress.openCustomize();
        SettingsPress.pickTab(R.id.settings_brick_media);
        SettingsPress.openMore();
        IconsCardFlow.tap(withId(R.id.settings_music_apps));
        saveUnchanged();
        assertEquals("the music app the list did not show is still chosen", chosen, ganimede.prefs().getStringSet("music_apps", null));
    }

    @Test public void summaryAppsKeepAPackageTheListDoesNotShow() throws InterruptedException {
        Set<String> chosen = Set.of("org.example.workonly");
        assertTrue(ganimede.seed().putStringSet("summary_apps", chosen).commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_notifications));
        IconsCardFlow.tap(withId(R.id.settings_summary_apps));
        saveUnchanged();
        assertEquals("the package the list did not show is still in the summary", chosen, ganimede.prefs().getStringSet("summary_apps", null));
    }

    @Test public void breakAppsKeepAnAppTheListDoesNotShow() throws InterruptedException {
        // allowed already: a kept choice asks for nothing (SettingsPages: the notifications permission is asked for a choice)
        Shell.run("pm grant " + GanimedeRule.PKG + " android.permission.POST_NOTIFICATIONS");
        Set<String> chosen = Set.of("org.example/.Game#10");
        assertTrue(ganimede.seed().putStringSet("breaker_apps", chosen).commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_wellbeing));
        IconsCardFlow.tap(withId(R.id.settings_breaker_apps));
        saveUnchanged();
        assertEquals("the app the list did not show still has its break reminders", chosen, ganimede.prefs().getStringSet("breaker_apps", null));
    }

    /** One calendar on the phone; hidden ones of a calendar not on it now (an old id, and an entry of another form) stay hidden. */
    @Test public void hiddenCalendarsKeepOneNotOnThePhone() throws InterruptedException {
        CalendarKit.grantRead();
        calendar = new CalendarKit();
        Set<String> hidden = Set.of("987654321", "ganimede-gone\nRemoved calendar");
        assertTrue(ganimede.seed().putStringSet("cal_hidden", hidden).commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_calendar));
        IconsCardFlow.tap(withId(R.id.settings_choose_calendars));
        saveUnchanged();
        assertEquals("the calendars the list did not show are still hidden", hidden, ganimede.prefs().getStringSet("cal_hidden", null));
    }

    /**
     * Lot 276, item 6: "Scegli i calendari" counts the hidden calendars on the phone, not the entries kept for calendars
     * that are not on it now (an old id, a key of a calendar gone): one of the phone's hidden and two kept, "1 nascosti".
     * The present calendar's key is the one the app reads for it (Agenda.calendars).
     */
    @Test public void theHiddenCountCountsOnlyTheCalendarsOnThePhone() throws InterruptedException {
        CalendarKit.grantRead();
        calendar = new CalendarKit();
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Agenda.Calendar here = Agenda.calendars(app).get(calendar.id());
        assertTrue("fixture: the app reads the test calendar " + calendar.id(), here != null);
        assertTrue(ganimede.seed().putStringSet("cal_hidden", Set.of("987654321", "ganimede-gone\nRemoved calendar", here.key())).commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_calendar));
        View said = WidgetPanelKit.capture(SettingsPress.control(R.id.settings_choose_calendars, R.id.settings_summary));
        String one = T.f(app, "%d hidden", 1);
        ViewConditionIdlingResource.await("\"Scegli i calendari\" says «" + one + "»: one calendar of the phone hidden, the two kept not counted",
                said, v -> ((TextView) v).getText().toString().equals(one));
    }

    /** The choice's dialog, once open: "Salva" with nothing changed, and the dialog gone (its save runs in the tap). */
    private static void saveUnchanged() {
        View save = WidgetPanelKit.captureInDialog(android.R.id.button1);
        WidgetPanelKit.inFocusedDialog(android.R.id.button1).perform(click());
        ViewConditionIdlingResource.await("the choice saved and closed", save, v -> !v.isAttachedToWindow());
    }
}
