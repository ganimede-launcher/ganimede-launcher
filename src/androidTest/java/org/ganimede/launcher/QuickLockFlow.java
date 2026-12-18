package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.doubleClick;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.action.GeneralClickAction;
import androidx.test.espresso.action.MotionEvents;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Tap;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;

import org.ganimede.launcher.core.Bricks;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 182: a double tap on any empty space of the Home is Quick Lock, also on the empty part of the favourites panel;
 * a double tap on a favourite opens it and does not lock. Accessibility is off, so Quick Lock shows its explanation
 * instead of locking the device: the explanation is what the test sees.
 */
@RunWith(AndroidJUnit4.class)
public final class QuickLockFlow {
    private static final String CLOCK = "com.google.android.deskclock/com.android.deskclock.DeskClock";
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private ActivityScenario<Activity> home;
    private String accessibilityServices;

    @Before public void start() {
        accessibilityServices = Shell.run("settings get secure enabled_accessibility_services").trim();
        Shell.run("settings delete secure enabled_accessibility_services");
        // One favourite: the panel keeps room for three rows (MagnetFrame.EMPTY_ROWS), two of them empty.
        assertTrue(ganimede.seed().putString("fav", CLOCK).putBoolean("quick_lock", true).commit());
        home = WidgetPanelKit.launchHome();
    }

    @After public void cleanup() {
        if (home != null) home.close();
        Shell.run("am force-stop com.google.android.deskclock");
        if (accessibilityServices != null) Shell.restoreSetting("secure", "enabled_accessibility_services", accessibilityServices);
    }

    @Test public void aDoubleTapOnTheFavouritesPanelsEmptyPartLocks() {
        onView(withId(R.id.home_favourites_panel)).perform(new GeneralClickAction(Tap.DOUBLE, QuickLockFlow::underTheRows, Press.FINGER));
        WidgetPanelKit.inFocusedDialog(R.id.ask_message).check(matches(isDisplayed()));
    }

    @Test public void aDoubleTapOnAFavouriteOpensItAndDoesNotLock() {
        onView(WidgetPanelKit.entry(R.id.favourite_row, CLOCK)).perform(doubleClick());
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        assertTrue("the double tap opened the Clock", device.wait(d -> CLOCK.startsWith(d.getCurrentPackageName() + "/"), 10_000));
        device.pressBack(); // back to the Home's task, without HOME: HOME would close an explanation (issue 181)
        onView(withId(R.id.ask_message)).check(doesNotExist());
        WidgetPanelKit.awaitHomeFocus();
    }

    /**
     * Issue 288 B1: a tap on a letter, then at once (within the double-tap time, past Android's 40 ms minimum) the finger down
     * again on the letters and scrolling them: a scroll, not a double tap. Quick Lock answers only once the second touch lifts
     * where it went down, as on the empty Home (Gestures.doubleTapped); today it locks at the second touch down. Over the open
     * list (lettersOverTheList), or the tap's slow touch down leaves the second touch out of the double-tap time.
     */
    @Test public void aTapThenAScrollOnTheLettersDoesNotLock() {
        AlphabetView alphabet = lettersOverTheList();
        onView(withId(R.id.home_alphabet)).perform(AlphabetJumpFlow.finger("a tap on a letter, then a scroll down the letters", ui -> {
            int row = freeLetter(alphabet, 6);
            float[] from = AlphabetJumpFlow.letterPoint(alphabet, row);
            float step = AlphabetJumpFlow.letterPoint(alphabet, row + 1)[1] - from[1];
            MotionEvent tap = MotionEvents.sendDown(ui, from, Press.FINGER.describePrecision()).down;
            assertTrue("Espresso injected the tap's UP", MotionEvents.sendUp(ui, tap, from));
            tap.recycle();
            ui.loopMainThreadForAtLeast(ViewConfiguration.getDoubleTapTimeout() / 4); // a second touch Android could take as a double tap
            MotionEvent down = MotionEvents.sendDown(ui, from, Press.FINGER.describePrecision()).down;
            float[] at = from;
            for (int k = 1; k <= 6; k++) {
                at = new float[]{from[0], from[1] + k * step};
                assertTrue("Espresso injected a MOVE", MotionEvents.sendMovement(ui, down, at));
            }
            assertTrue("Espresso injected the scroll's UP", MotionEvents.sendUp(ui, down, at));
            down.recycle();
        }));
        onView(withId(R.id.ask_message)).check(doesNotExist());
        WidgetPanelKit.awaitHomeFocus();
    }

    /** Issue 288 B1, the user's 5/12 rule kept: a still double tap on a letter is Quick Lock; over the open list (lettersOverTheList). */
    @Test public void aStillDoubleTapOnALetterLocks() {
        AlphabetView alphabet = lettersOverTheList();
        onView(withId(R.id.home_alphabet)).perform(new GeneralClickAction(Tap.DOUBLE,
                v -> AlphabetJumpFlow.letterPoint(alphabet, freeLetter(alphabet, 0)), Press.FINGER));
        WidgetPanelKit.inFocusedDialog(R.id.ask_message).check(matches(isDisplayed()));
    }

    /**
     * The alphabet over the app list opened beforehand: a touch down on a letter then only moves the list. From the Home it
     * opens the list on the main thread (MainActivity.showList), ~630 ms on the CI emulator (CI 50376126631: «Overslept and
     * turned a tap into a long press»), past the double-tap time, so no second touch could count as a double tap.
     */
    private static AlphabetView lettersOverTheList() {
        AlphabetJumpFlow.openList();
        return (AlphabetView) WidgetPanelKit.capture(R.id.home_alphabet);
    }

    /**
     * A letter row that is the letters' own, with {@code below} rows under it: no clock, line or events of the Home lies on
     * it (MagnetFrame.passes). On such a part AlphabetView holds the touch and gives a tap to the part (AlphabetView:159), so
     * the letters never see a double tap (CI 50361420301 on main: row 2 never locked in 60 s, and its tap then scroll passed).
     * From the column's bottom up, away from the top group; on the main thread, as the parts' places are read.
     */
    private static int freeLetter(AlphabetView alphabet, int below) {
        MagnetFrame home = (MagnetFrame) alphabet.passTo;
        for (int row = alphabet.count() - 1 - below; row >= 1; row--) {
            float[] at = AlphabetJumpFlow.letterPoint(alphabet, row);
            if (!home.passes(at[0], at[1])) return row;
        }
        throw new AssertionError("fixture: every letter row of " + alphabet.count() + " lies under the clock, the line or the events");
    }

    /** The middle of the panel's empty part: under the last row's touch target (RowTargets), above the panel's end. */
    private static float[] underTheRows(View panel) {
        ViewGroup rows = panel.findViewById(R.id.home_favourites);
        View last = rows.getChildAt(rows.getChildCount() - 1);
        Rect box = WidgetPanelKit.bounds(panel), row = WidgetPanelKit.bounds(last);
        float dp = panel.getResources().getDisplayMetrics().density;
        float top = Math.max(row.bottom, row.centerY() + Bricks.TARGET * dp / 2);
        assertTrue("no empty part in the favourites panel: the last row's target ends at " + top + ", the panel at " + box.bottom,
                box.bottom - top >= 24 * dp);
        return new float[]{box.centerX(), (top + box.bottom) / 2};
    }
}
