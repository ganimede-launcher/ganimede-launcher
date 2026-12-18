package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isClickable;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.CalendarContract;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ListView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.action.GeneralLocation;
import androidx.test.espresso.action.GeneralSwipeAction;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Swipe;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.ganimede.launcher.core.Bricks;
import org.ganimede.launcher.core.Colors;
import org.ganimede.launcher.core.EventList;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Issue 111, Home: the calendar section shows the next three events at most, never scrolls, and a tap on it opens the agenda
 * pop-up, where each event opens on its own. The events are real ones in a local calendar of the device (CalendarKit),
 * with invented titles.
 */
@RunWith(AndroidJUnit4.class)
public final class CalendarHomeFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    /** Minutes to an event three days ahead: past Today and Tomorrow, its date is written out. */
    private static final long IN_THREE_DAYS = 3 * 24 * 60;
    private CalendarKit calendar;
    private ActivityScenario<Activity> home;

    @Before public void permission() {
        CalendarKit.grantRead();
        calendar = new CalendarKit();
    }

    @After public void clean() {
        if (home != null) home.close();
        calendar.close();
    }

    /** The home with the section switched on, once the calendar read is applied and laid out. */
    private View open() {
        ganimede.seed().putBoolean("event_preview", true).commit();
        return launch();
    }

    /** The home with the prefs already written, once the calendar read is applied and laid out. */
    private View launch() {
        home = WidgetPanelKit.launchHome();
        View list = WidgetPanelKit.capture(R.id.home_event_list);
        CalendarKit.awaitRead(list);
        return list;
    }

    private static List<View> rows(View list) { return WidgetPanelKit.descendantsWithId(list, R.id.home_event_row); }

    private static boolean whole(View row, View list) {
        Rect r = WidgetPanelKit.bounds(row), l = WidgetPanelKit.bounds(list);
        return row.isShown() && r.top >= l.top && r.bottom <= l.bottom;
    }

    private static float dp(View v) { return v.getResources().getDisplayMetrics().density; }

    @Test public void showsAtMostThreeRows() {
        calendar.events(5);
        View list = open();
        onView(withId(R.id.home_event_list)).check(matches(isDisplayed()));
        List<View> rows = rows(list);
        assertEquals("five events, the next three on the home", 3, rows.size());
        for (View row : rows) assertTrue("each of the three rows shows whole inside the section", whole(row, list));
        onView(withId(R.id.ask_positive)).check(doesNotExist()); // the agenda opens on a tap only
    }

    /** User decision of 2026-12-02: no scrolling inside the section; what does not fit is in the agenda. */
    @Test public void theSectionDoesNotScroll() {
        calendar.events(5);
        View list = open();
        for (View v : WidgetPanelKit.descendants(list, View.class))
            assertFalse("nothing in the section scrolls (" + v.getClass().getSimpleName() + ")",
                    v.canScrollVertically(1) || v.canScrollVertically(-1));
    }

    /** With no scrolling the section is home like any other spot: a swipe up from it opens the search, not the agenda. */
    @Test public void swipeUpOnTheSectionIsTheHomeSwipe() {
        calendar.events(5);
        View list = open();
        float up = 300 * dp(list);
        onView(withId(R.id.home_event_list)).perform(new GeneralSwipeAction(Swipe.FAST, GeneralLocation.CENTER,
                v -> { Rect b = WidgetPanelKit.bounds(v); return new float[]{b.centerX(), Math.max(1, b.centerY() - up)}; }, Press.FINGER));
        onView(withId(R.id.app_search)).check(matches(isDisplayed()));
        onView(withId(R.id.ask_positive)).check(doesNotExist());
    }

    @Test public void tapOpensTheAgenda() {
        calendar.event("Test event 1", 60, 30);
        open();
        onView(withId(R.id.home_event_list)).perform(click());
        onView(withId(R.id.ask_positive)).inRoot(isDialog()).check(matches(isDisplayed()));
    }

    /** Issue 294 H2 (choice b): the agenda pop-up's scroll box shows no vertical scroll bar. */
    @Test public void theAgendaShowsNoVerticalScrollBar() {
        calendar.event("Test event 1", 60, 30);
        open();
        onView(withId(R.id.home_event_list)).perform(click());
        onView(withId(R.id.agenda_event_row)).inRoot(isDialog())
                .check(WidgetPanelKit.verticalScrollBar(false, "issue 294 H2: the agenda's scroll box shows a vertical scroll bar"));
    }

    /**
     * Issue 292 F1: past Today and Tomorrow an agenda day is headed by its date in the language's order: in English
     * «Thursday, December 18», never the fixed «Thursday 18 December».
     */
    @Test public void anAgendaDayHeadingFollowsTheLanguage() {
        long start = System.currentTimeMillis() + IN_THREE_DAYS * 60_000L;
        calendar.event("Test event 1", IN_THREE_DAYS, 30);
        ganimede.seed().putString("lang", "en").putBoolean("event_preview", true).commit();
        launch();
        onView(withId(R.id.home_event_list)).perform(click());
        onView(withId(R.id.agenda_day_heading)).inRoot(isDialog()).check((heading, missing) -> {
            if (missing != null) throw missing;
            assertEquals("F1: the English agenda's heading of a day three days ahead",
                    WidgetPanelKit.inLanguage(Locale.ENGLISH, "EEEEdMMMM", start), ((TextView) heading).getText().toString());
        });
    }

    /** Issue 292 F1: a later day's event on the Home names its date in the language's order (English: the day number first). */
    @Test public void aLaterEventsDateFollowsTheLanguage() {
        long start = System.currentTimeMillis() + IN_THREE_DAYS * 60_000L;
        calendar.event("Test event 1", IN_THREE_DAYS, 30);
        ganimede.seed().putString("lang", "en").putBoolean("event_preview", true).commit();
        launch();
        onView(withId(R.id.home_event_row)).check((row, missing) -> {
            if (missing != null) throw missing;
            String date = WidgetPanelKit.inLanguage(Locale.ENGLISH, "EEEd", start), read = String.valueOf(row.getContentDescription());
            assertTrue("F1: the English event row three days ahead starts with «" + date + "», got «" + read + "»", read.startsWith(date + " "));
        });
    }

    /** In the pop-up every event is its own row: a tap opens that event in the calendar app (ACTION_VIEW on its URI). */
    @Test public void aRowOfTheAgendaOpensThatEvent() {
        long[] ids = calendar.events(2);
        open();
        onView(withId(R.id.home_event_list)).perform(click());
        View dialog = WidgetPanelKit.captureInDialog(R.id.ask_positive).getRootView();
        List<View> agenda = WidgetPanelKit.descendantsWithId(dialog, R.id.agenda_event_row);
        assertEquals("the agenda lists both events, one row each", 2, agenda.size());
        // The first child is the day heading; the next is that day's first event.
        Intent opened = opened(allOf(withId(R.id.agenda_event_row), withParentIndex(1)));
        assertEquals("the row opens its event", Intent.ACTION_VIEW, opened.getAction());
        assertEquals("the first row is the first event", ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, ids[0]),
                opened.getData());
    }

    /**
     * Issue 289 C5: a repeated event opens on the occurrence the agenda shows, not the first of its series: ACTION_VIEW on the
     * event with CalendarContract's EXTRA_EVENT_BEGIN_TIME and EXTRA_EVENT_END_TIME of that occurrence. A daily event begun
     * yesterday: its only coming occurrence is today's, a day after its first. Today the extras are missing.
     */
    @Test public void aRepeatedEventOpensOnTheOccurrenceShown() {
        long day = 24 * 60 * 60_000L, minute = 60_000L;
        long first = System.currentTimeMillis() + 60 * minute - day;
        calendar.daily("Test event 1", first, 30, 2);
        long begin = first + day, end = begin + 30 * minute;
        open();
        Intent opened = openedFromTheAgenda();
        assertEquals("the occurrence's begin", begin, opened.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1));
        assertEquals("the occurrence's end", end, opened.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1));
    }

    /**
     * Issue 289 C5, an all-day event: it opens with the provider's own Instances.BEGIN and END, the UTC midnights the calendar
     * app reads an all-day occurrence by, not the phone's midnights the agenda places it at (Wx.allDayToLocal). The phone in
     * Rome, east of UTC: its midnight is 23:00 UTC of the day before, which is what the extras say today.
     */
    @Test public void anAllDayEventOpensOnTheProvidersDay() {
        long day = 24 * 60 * 60_000L, begin = (System.currentTimeMillis() / day + 1) * day; // tomorrow's UTC midnight
        String zone = TimeZone.getDefault().getID(), auto = Shell.putSetting("global", "auto_time_zone", "0"); // a zone picked by hand
        try {
            inZone("Europe/Rome");
            calendar.allDay("Test event 1", begin);
            open();
            Intent opened = openedFromTheAgenda();
            assertEquals("the all-day event's begin: the provider's, its date's UTC midnight", begin,
                    opened.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1));
            assertEquals("the all-day event's end: the provider's, the next UTC midnight", begin + day,
                    opened.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1));
        } finally {
            inZone(zone);
            Shell.restoreSetting("global", "auto_time_zone", auto);
        }
    }

    /** Opens the agenda from the Home's section and taps its one event: the ACTION_VIEW it starts. */
    private static Intent openedFromTheAgenda() {
        onView(withId(R.id.home_event_list)).perform(click());
        WidgetPanelKit.captureInDialog(R.id.ask_positive);
        return opened(withId(R.id.agenda_event_row));
    }

    /** Taps that row of the agenda's dialog: the ACTION_VIEW it starts, caught before anything opens. */
    private static Intent opened(Matcher<View> row) {
        Opened opened = Opened.view();
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.addMonitor(opened);
        try {
            onView(row).inRoot(isDialog()).perform(click());
        } finally {
            instrumentation.removeMonitor(opened);
        }
        assertNotNull("tapping the row opened nothing", opened.intent);
        return opened.intent;
    }

    /** Puts the phone in that time zone (Android's, as Settings set it) and waits for this process, the app's, to have it. */
    private static void inZone(String zone) {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        GanimedeRule.change("the app in the time zone " + zone, () -> TimeZone.getDefault().getID().equals(zone), wake -> {
            BroadcastReceiver heard = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    TimeZone.setDefault(null); // what Android's own update does in every process (ActivityThread.updateTimeZone), whichever comes first
                    wake.run();
                }
            };
            app.registerReceiver(heard, new IntentFilter(Intent.ACTION_TIMEZONE_CHANGED)); // a protected broadcast: no export flag
            return () -> app.unregisterReceiver(heard);
        }, () -> {
            UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            ui.adoptShellPermissionIdentity("android.permission.SET_TIME_ZONE");
            try {
                app.getSystemService(AlarmManager.class).setTimeZone(zone);
            } finally {
                ui.dropShellPermissionIdentity();
            }
        });
    }

    /**
     * Catches a start the predicate picks before it starts (the start is answered here, nothing opens), lets every other
     * start through: the calendar app's event here, Breezy Weather's page in SettingsPagesFlow, the plugin's uninstall in
     * SuggestionsSettingsFlow.
     */
    static final class Opened extends Instrumentation.ActivityMonitor {
        private final java.util.function.Predicate<Intent> caught;
        volatile Intent intent;

        Opened(java.util.function.Predicate<Intent> caught) { this.caught = caught; }

        /** A page to view (ACTION_VIEW): a browser, a store, an event. */
        static Opened view() { return new Opened(i -> Intent.ACTION_VIEW.equals(i.getAction())); }

        @Override public Instrumentation.ActivityResult onStartActivity(Intent started) {
            if (!caught.test(started)) return null;
            intent = started;
            return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
        }
    }

    @Test public void hiddenWithoutEvents() {
        View list = open();
        onView(withId(R.id.home_event_list)).check(matches(not(isDisplayed())));
        assertEquals("no row for no event", 0, rows(list).size());
    }

    @Test public void hiddenWhenTheSwitchIsOff() {
        calendar.events(5);
        ganimede.seed().putBoolean("event_preview", false).commit();
        launch();
        onView(withId(R.id.home_event_list)).check(matches(not(isDisplayed())));
    }

    /** The place comes from the settings the preview writes (issue 184): the section's box at m_event_x, m_event_y dp. */
    @Test public void homeSectionSitsAtItsSavedPlace() {
        calendar.event("Test event 1", 60, 30);
        PlaceholderKit.place(ganimede.seed().putBoolean("event_preview", true), "event", 52, 120).commit();
        Rect atRest = WidgetPanelKit.bounds(launch());
        WidgetPanelKit.destroyForRelaunch(home);
        PlaceholderKit.place(ganimede.seed().putBoolean("event_preview", true), "event", 52, 112).commit();
        View moved = launch();
        assertEquals("the section's top sits 8 dp higher (px)", atRest.top - 8 * dp(moved), WidgetPanelKit.bounds(moved).top, 1f);
        assertEquals("and as far from the edge (px)", atRest.left, WidgetPanelKit.bounds(moved).left);
    }

    /** Review of 111: a read giving the same texts (every resume, every minute) keeps the rows it has. */
    @Test public void theSameEventsKeepTheirRows() {
        calendar.event("Test event 1", 60, 30);
        View list = open();
        View row = rows(list).get(0);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> list.setTag(null)); // set again by the next read applied
        home.moveToState(Lifecycle.State.STARTED);
        home.moveToState(Lifecycle.State.RESUMED); // onResume reads the calendar again
        CalendarKit.awaitRead(list);
        assertSame("the same event keeps its row: no rebuild when the texts are the same", row, rows(list).get(0));
    }

    /** Review of 111 (platform P0): one tap target for the whole section, at least Bricks.TARGET (48 dp) tall even with one row. */
    @Test public void theSectionIsOneTargetOfAtLeast48Dp() {
        calendar.event("Test event 1", 60, 30);
        View list = open();
        float target = Bricks.TARGET * dp(list);
        assertTrue("fixture: one row is shorter than the 48 dp target", rows(list).get(0).getHeight() < target);
        onView(withId(R.id.home_event_list)).check(matches(isClickable()));
        assertTrue("the section is at least 48 dp tall with one row (px " + list.getHeight() + ")", list.getHeight() >= target - 1);
    }

    /** Review of 111 (platform P1): rows as wide as the section, not as their text. */
    @Test public void rowsSpanTheSection() {
        calendar.event("Test event 1", 60, 30);
        calendar.event("Test event with a much longer invented title", 120, 30);
        View list = open();
        List<View> rows = rows(list);
        assertEquals("fixture: two rows", 2, rows.size());
        for (View row : rows) {
            View parent = (View) row.getParent();
            assertEquals("each row is as wide as the section's inside (MATCH_PARENT)",
                    parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight(), row.getWidth());
        }
    }

    /** Review of 111 (platform P1): TalkBack offers the section's tap by name, "La tua agenda" (the app is in Italian). */
    @Test public void theSectionOffersTheAgendaToTalkBack() {
        calendar.event("Test event 1", 60, 30);
        open();
        onView(withId(R.id.home_event_list)).check((view, missing) -> {
            if (missing != null) throw missing;
            boolean named = false;
            for (AccessibilityNodeInfo.AccessibilityAction a : view.createAccessibilityNodeInfo().getActionList())
                named |= a.getId() == AccessibilityNodeInfo.ACTION_CLICK && "La tua agenda".contentEquals(String.valueOf(a.getLabel()));
            assertTrue("the section's click action is labelled with the agenda", named);
        });
    }

    /**
     * Review of 111 (platform P1): the home's light text (text_color light, the seed's) on a white opaque background is
     * unreadable; the background decides the colour as FolderLook does, and the home's shadow goes.
     */
    @Test public void textIsReadableOnAnOpaqueBackground() {
        calendar.event("Test event 1", 60, 30);
        ganimede.seed().putBoolean("event_preview", true).putInt(EventList.BACKGROUND_KEY, Colors.WHITE).putInt(EventList.ALPHA_KEY, 100).commit();
        TextView row = (TextView) rows(launch()).get(0);
        assertEquals("dark text on the white section", Colors.INK, row.getCurrentTextColor());
        assertEquals("no wallpaper shadow on an opaque background", 0f, row.getShadowRadius(), 0f);
    }

    /**
     * Issue 276 (N4, Specifica 1 and 8): calendar B hidden from "Scegli i calendari" (R.id.settings_choose_calendars), a
     * backup made; on another phone with the same accounts the restored file hides B, not A. The other phone: the same two
     * calendars made again, B first, so that the provider gives them other ids (B's old id is now A's, or nobody's).
     */
    @Test public void hiddenCalendarsFollowTheRestoreToAnotherPhone() throws Exception {
        calendar.close(); // only this test's calendars on the phone
        CalendarKit a = new CalendarKit("Calendario A"), b = new CalendarKit("Calendario B");
        a.event("Test event A", 60, 30);
        b.event("Test event B", 90, 30);
        assertTrue(ganimede.seed().putBoolean("event_preview", true).commit());
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_calendar));
        IconsCardFlow.tap(withId(R.id.settings_choose_calendars));
        ListView choice = (ListView) WidgetPanelKit.capture(isAssignableFrom(ListView.class)); // the dialog's: no id of the app's
        ViewConditionIdlingResource.await("the calendars listed", choice, v -> v.hasWindowFocus() && ((ListView) v).getCount() > 0);
        // the dialog lists the phone's calendars in the order the app reads them: B's row is at B's place in that list
        List<Long> listed = new ArrayList<>(Agenda.calendars(choice.getContext()).keySet());
        int at = listed.indexOf(b.id());
        assertTrue("fixture: the app reads Calendario B (" + b.id() + ") among " + listed, at >= 0);
        assertEquals("one row per calendar the app reads", listed.size(), choice.getCount());
        onData(anything()).inAdapterView(sameInstance(choice)).inRoot(isDialog()).atPosition(at).perform(click()); // unticked: hidden
        WidgetPanelKit.inFocusedDialog(android.R.id.button1).perform(click()); // Salva
        ganimede.awaitPref("cal_hidden", "one calendar hidden", v -> v instanceof Set && ((Set<?>) v).size() == 1);
        Uri file = BackupKit.save(ganimede);

        b.close(); // every calendar of the test account: the phone's calendars are gone with it
        assertTrue("the settings cleared", ganimede.prefs().edit().clear().commit());
        CalendarKit b2 = new CalendarKit("Calendario B"), a2 = new CalendarKit("Calendario A"); // closed by clean(), as the account's
        b2.event("Test event B", 90, 30);
        a2.event("Test event A", 60, 30);
        BackupKit.restore(ganimede, file);
        List<String> shown = new ArrayList<>();
        for (View row : rows(launch())) shown.add(((TextView) row).getText().toString());
        assertTrue("A's event is on the Home after the restore: " + shown, shown.stream().anyMatch(t -> t.contains("Test event A")));
        assertFalse("B, hidden before the backup, is hidden after the restore: " + shown, shown.stream().anyMatch(t -> t.contains("Test event B")));
    }
}
