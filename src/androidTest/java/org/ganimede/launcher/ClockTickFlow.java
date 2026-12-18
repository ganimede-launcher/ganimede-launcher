package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.os.LocaleList;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Issue 190: a tick (minute or battery, MainActivity.updateClock) redraws the clock in its fixed box without asking for a
 * layout. The box is the week's widest drawing (EXACTLY width), so the current time's narrower drawing must not count as
 * a size change. Id: home_clock (the Home's ClockView). "words" at the smallest size (40 dp), narrower than the screen, so
 * its drawing at most minutes is narrower than the week's widest (at 72 dp it fills the width: drawn and box were equal, CI 47299014472).
 */
@RunWith(AndroidJUnit4.class)
public final class ClockTickFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private ActivityScenario<Activity> home;

    @After public void close() {
        if (home != null) home.close();
    }

    /**
     * Issue 292 F1: the Italian «Verticale» clock reads its date to TalkBack (its accessibility text, read from the Home's
     * ClockView) in the language's order: «18 dicembre», as «GIOVEDÌ 18 DICEMBRE», never «dicembre 18».
     */
    @Test public void theVerticalClockDateFollowsTheLanguage() {
        PlaceholderKit.place(ganimede.seed().putString("clock_style", "vertical").putInt("clock_dp", 40), "clock", 24, 40).commit();
        home = WidgetPanelKit.launchHome();
        onView(withId(R.id.home_clock)).check(matches(isDisplayed())).check((clock, missing) -> {
            if (missing != null) throw missing;
            String date = new SimpleDateFormat("d MMMM", Locale.ITALIAN).format(new Date()); // Italian: the day, then the month
            String read = String.valueOf(clock.createAccessibilityNodeInfo().getText());
            assertTrue("F1: TalkBack reads the Italian date as «" + date + "», got «" + read + "»", read.contains(date));
        });
    }

    /** Issue 292 F1: the date line under a clock that draws no date, in English: «Thu, Dec 18», never the fixed «Thu, 18 Dec». */
    @Test public void theDateLineFollowsTheLanguage() {
        ganimede.seed().putString("lang", "en").putString("clock_style", "basic").commit();
        home = WidgetPanelKit.launchHome();
        onView(withId(R.id.home_date)).check((date, missing) -> {
            if (missing != null) throw missing;
            assertEquals("F1: the English date line", WidgetPanelKit.inLanguage(Locale.ENGLISH, "EEEdMMM", System.currentTimeMillis()),
                    ((TextView) date).getText().toString());
        });
    }

    /**
     * Issue 292 F2: on a British phone with the app on «phone language» the date line keeps the phone's region: «Thu 18 Dec»
     * (day before month), never the American «Thu, Dec 18». The phone's languages are the process default T reads.
     */
    @SdkSuppress(minSdkVersion = 33) // the app's own languages (LocaleManager), Android 13+
    @Test public void theDateLineKeepsThePhonesRegion() {
        ganimede.appLocales(new LocaleList(Locale.UK));
        ganimede.seed().putString("lang", "").putString("clock_style", "basic").commit();
        home = WidgetPanelKit.launchHome();
        onView(withId(R.id.home_date)).check((date, missing) -> {
            if (missing != null) throw missing;
            assertEquals("F2: a British phone's date line on «phone language»",
                    WidgetPanelKit.inLanguage(Locale.UK, "EEEdMMM", System.currentTimeMillis()), ((TextView) date).getText().toString());
        });
    }

    /**
     * Issue 292 F2: on a British phone with the app set to English (the phone's language) the «Orizzontale» clock reads its
     * date to TalkBack in the British order «18 December», never the American «December 18».
     */
    @SdkSuppress(minSdkVersion = 33) // the app's own languages (LocaleManager), Android 13+
    @Test public void theHorizontalClockKeepsThePhonesRegion() {
        ganimede.appLocales(new LocaleList(Locale.UK));
        PlaceholderKit.place(ganimede.seed().putString("lang", "en").putString("clock_style", "horizontal").putInt("clock_dp", 40),
                "clock", 24, 40).commit();
        home = WidgetPanelKit.launchHome();
        onView(withId(R.id.home_clock)).check(matches(isDisplayed())).check((clock, missing) -> {
            if (missing != null) throw missing;
            String date = new SimpleDateFormat("d MMMM", Locale.UK).format(new Date()); // British: the day, then the month
            String read = String.valueOf(clock.createAccessibilityNodeInfo().getText());
            assertTrue("F2: TalkBack reads a British phone's English date as «" + date + "», got «" + read + "»", read.contains(date));
        });
    }

    @Test public void tickInTheFixedBoxAsksForNoLayout() {
        PlaceholderKit.place(ganimede.seed().putString("clock_style", "words").putInt("clock_dp", 40), "clock", 24, 40).commit();
        home = WidgetPanelKit.launchHome();
        ClockView clock = (ClockView) WidgetPanelKit.capture(R.id.home_clock);
        ViewConditionIdlingResource.await("the clock is laid out", clock, v -> v.getWidth() > 0 && !v.getRootView().isLayoutRequested());
        boolean[] asked = new boolean[3]; // clock, root, root was already dirty before the tick
        int[] narrower = new int[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            // A twin with the Home clock's look, measured in the same room: the drawing must be narrower than the box, or the
            // test would be green without the fix. Never measure the Home's own clock (it would reset fixedWidth).
            ClockView twin = new ClockView(clock.getContext());
            twin.look(clock.style, clock.h24, clock.color, clock.accent, clock.face);
            twin.locale = clock.locale;
            twin.scale = clock.scale;
            twin.measure(View.MeasureSpec.makeMeasureSpec(clock.getWidth(), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            narrower[0] = twin.getMeasuredWidth();
            View root = clock.getRootView();
            asked[2] = root.isLayoutRequested(); // baseline in the same turn: a weather or media update may have dirtied it
            clock.tick(); // what MainActivity.updateClock does; checked in the same main-thread turn, before any frame lays out
            asked[0] = clock.isLayoutRequested();
            asked[1] = root.isLayoutRequested();
        });
        assumeTrue("this minute's drawing is the week's widest, the box proves nothing", narrower[0] < clock.getWidth());
        assertFalse("the clock asked for a layout on a tick", asked[0]);
        if (!asked[2]) assertFalse("the Home's root asked for a layout on a tick", asked[1]);
    }
}
