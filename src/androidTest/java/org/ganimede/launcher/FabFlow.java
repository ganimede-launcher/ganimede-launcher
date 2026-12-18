package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeDown;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.espresso.action.GeneralLocation;
import androidx.test.espresso.action.GeneralSwipeAction;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Swipe;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * F29, the Ganimede button on the home (was e2e/sections/14-pages.sh "Ganimede button: tap opens its pop-up, drag to the left
 * edge saves fab_left"). The rules of a drop (grid, 4 dp edge, parts, magnets) are core's ButtonPlaceTest (issue 229);
 * here the real tap, and one fast drag (rule 27: a slow one tripped the button's long press).
 * <pre>
 * tap opens the button's pop-up                            folder_title displayed in a dialog, with the current name
 * an old pop-up shows no old name                          no old name among the pop-up's TextViews
 * back closes it                                           folder_popup detached and gone
 * dragged to the middle it stays there                     bounds within 8 dp of the release point, on no part's bounds
 * a vertical drag on it in the band opposite the alphabet  moves the button (saved lower), the alphabet does not take it
 * 4 dp from a side edge                                    its own bounds are excluded from the system Back gesture
 * a drag the system cancels                                saves nothing and draws the button back where it was
 * </pre>
 */
@RunWith(AndroidJUnit4.class)
public final class FabFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test
    public void tapOpensItsPopUpWithTodaysName() {
        // A pop-up saved by an older build kept its default name: it must read as today's single name.
        ganimede.seed().putString("folder:button", "{\"name\":\"Pulsante rapido\",\"apps\":[]}").commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View button = WidgetPanelKit.capture(R.id.ganimede_button);
            View popup = WidgetPanelKit.openButtonPopUp(button);
            onView(withId(R.id.folder_title)).check(matches(isDisplayed())).check((view, missing) -> {
                if (missing != null) throw missing;
                assertEquals("Pulsante Ganimede", ((TextView) view).getText().toString());
            });
            onView(withId(R.id.folder_popup)).check((view, missing) -> {
                if (missing != null) throw missing;
                assertFalse("the pop-up still shows its old name", WidgetPanelKit.descendants(view, TextView.class).stream()
                        .anyMatch(text -> "Pulsante rapido".contentEquals(text.getText())));
            });
            pressBack();
            ViewConditionIdlingResource.await("button pop-up closed", popup, v -> !v.isAttachedToWindow());
            onView(withId(R.id.folder_popup)).check(doesNotExist());
        }
    }

    /** Issue 294 H2 (choice b): the button pop-up's «Personalizza cartella» dialog shows no vertical scroll bar. */
    @Test
    public void theButtonPopUpsCustomiseDialogShowsNoVerticalScrollBar() {
        ganimede.seed().commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            WidgetPanelKit.openButtonPopUp(WidgetPanelKit.capture(R.id.ganimede_button));
            onView(withId(R.id.folder_edit)).perform(click());
            WidgetPanelKit.inFocusedDialog(R.id.menu_customize_folder).perform(scrollTo(), click());
            WidgetPanelKit.inFocusedDialog(R.id.folder_look_content)
                    .check(WidgetPanelKit.verticalScrollBar(false, "issue 294 H2: the button's customise dialog shows a vertical scroll bar"));
        }
    }

    /** Issue 199 guard: the folders now grow out of their icon; the button's pop-up still grows out of the button itself. */
    @Test
    public void popUpGrowsOutOfTheButton() {
        ganimede.seed().commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View button = WidgetPanelKit.capture(R.id.ganimede_button);
            View popup = WidgetPanelKit.openButtonPopUp(button);
            FolderLookFlow.assertGrowsOutOf(WidgetPanelKit.bounds(button), "the Ganimede button");
            pressBack();
            ViewConditionIdlingResource.await("button pop-up closed", popup, v -> !v.isAttachedToWindow());
        }
    }

    /**
     * Issue 229: dragged to the middle of the Home and released, the button stays there (no glide to a side edge) and lies
     * on no part. The middle is left free: no favourites, no events, and no player box, which shows while either
     * media_player or music_on_headset (default on) is (MagnetFrame.on); the clock and the line are at the top.
     * Espresso's swipe moves 10/12 of the way and lifts at the release point (Swipe.sendLinearSwipe): the drop is where
     * the finger lifts, the UP's own coordinates (CI 47663587703: dropped at the last MOVE, 54 px short).
     */
    @Test
    public void dragToTheMiddleStaysThere() {
        ganimede.seed().putString("fav", "").putBoolean("media_player", false).putBoolean("music_on_headset", false)
                .putBoolean("event_preview", false).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View button = WidgetPanelKit.capture(R.id.ganimede_button), area = WidgetPanelKit.capture(R.id.home_screen);
            ViewConditionIdlingResource.await("button laid out", button, v -> v.isLaidOut() && v.getWidth() > 0);
            Rect frame = WidgetPanelKit.bounds(area);
            float dp = button.getResources().getDisplayMetrics().density;
            float[] release = {frame.exactCenterX(), frame.exactCenterY()};
            onView(withId(R.id.ganimede_button)).perform(new GeneralSwipeAction(Swipe.FAST, GeneralLocation.CENTER,
                    v -> release.clone(), Press.FINGER));
            ViewConditionIdlingResource.await("the drop saved as a place in dp and drawn there", button,
                    v -> ganimede.prefs().contains("m_fab_x") && !v.isLayoutRequested()
                            && Math.abs(v.getX() - ganimede.prefs().getInt("m_fab_x", -1) * dp) < 1);
            Rect at = WidgetPanelKit.bounds(button);
            // 2 dp of the 4 dp grid plus 6 dp of a magnet's reach.
            assertEquals("released in the middle it stays there, not at a side edge: " + at, release[0], at.exactCenterX(), 8 * dp);
            assertEquals("and at the height it was released: " + at, release[1], at.exactCenterY(), 8 * dp);
            ViewGroup parts = (ViewGroup) area;
            for (int i = 0; i < parts.getChildCount(); i++) {
                View part = parts.getChildAt(i);
                if (part == button || part.getVisibility() != View.VISIBLE || part.getWidth() == 0) continue;
                Rect b = WidgetPanelKit.bounds(part);
                assertFalse("the button " + at + " lies on a part " + b + " (" + part.getClass().getSimpleName() + ")", Rect.intersects(at, b));
            }
            assertFalse("the old side is not saved by a drop", ganimede.prefs().contains("fab_left"));
        }
    }

    /**
     * Issue 229 round 2 (D6): 4 dp from the left the button lies in the 58 dp band opposite the alphabet, now a legal place.
     * A vertical drag that starts on it moves the button; the opposite-edge alphabet gesture does not take it.
     */
    @Test
    public void aVerticalDragOnTheButtonInTheBandOppositeTheAlphabetMovesTheButton() {
        freeLeftColumn().putInt("m_fab_x", 4).putInt("m_fab_y", 300).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View button = laidOut();
            float dp = button.getResources().getDisplayMetrics().density;
            Rect before = WidgetPanelKit.bounds(button), window = WidgetPanelKit.bounds(button.getRootView());
            assertTrue("fixture: the button's centre is in the 58 dp band opposite the alphabet: " + before,
                    before.centerX() - window.left <= 58 * dp);
            onView(withId(R.id.ganimede_button)).perform(swipeDown());
            assertTrue("the drag moved the button down: m_fab_y saved below 300, was " + ganimede.prefs().getInt("m_fab_y", -1),
                    ganimede.prefs().getInt("m_fab_y", -1) > 300);
            ViewConditionIdlingResource.await("the moved button drawn", button, v -> !v.isLayoutRequested());
            assertTrue("and drawn lower: " + WidgetPanelKit.bounds(button) + " from " + before, WidgetPanelKit.bounds(button).top > before.top);
        }
    }

    /** Issue 229 round 2 (D8): 4 dp from a side edge, a drag starting there is the button's, not the system Back gesture's. */
    @Test
    @SdkSuppress(minSdkVersion = 29) // system gesture exclusion exists from API 29, where the Back swipe came
    public void nearASideEdgeTheButtonExcludesItselfFromTheSystemBackGesture() {
        freeLeftColumn().putInt("m_fab_x", 4).putInt("m_fab_y", 300).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            laidOut();
            onView(withId(R.id.ganimede_button)).check((view, missing) -> {
                if (missing != null) throw missing;
                List<Rect> rects = view.getSystemGestureExclusionRects();
                assertTrue("the button's own bounds are excluded from the system gestures: " + rects, rects.stream()
                        .anyMatch(r -> r.contains(0, 0, view.getWidth(), view.getHeight())));
            });
        }
    }

    /** Issue 229 round 2 (D8): a drag the system cancels (its Back gesture took it) is not a release: nothing is saved. */
    @Test
    public void aCancelledDragSavesNothingAndPutsTheButtonBack() {
        freeLeftColumn().putInt("m_fab_x", 200).putInt("m_fab_y", 300).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View button = laidOut();
            float dp = button.getResources().getDisplayMetrics().density;
            Rect before = WidgetPanelKit.bounds(button);
            onView(withId(R.id.ganimede_button)).perform(WidgetPanelKit.dragThenCancel(80 * dp));
            assertEquals("a cancelled drag keeps the saved x", 200, ganimede.prefs().getInt("m_fab_x", -1));
            assertEquals("a cancelled drag keeps the saved y", 300, ganimede.prefs().getInt("m_fab_y", -1));
            ViewConditionIdlingResource.await("the button drawn again", button, v -> !v.isLayoutRequested());
            assertEquals("and draws the button back where it was", before, WidgetPanelKit.bounds(button));
        }
    }

    /**
     * Issue 289 C1: an app the button's tap opens goes the Home's way (Launcher.launch): its launch is counted ("use:<key>",
     * the smart order and suggestions), as from a favourite. Today Actions.run starts it straight through LauncherApps.
     */
    @Test
    public void anAppOpenedFromTheButtonCountsItsUse() throws InterruptedException {
        String uses = "use:" + FolderPopupFlow.FIXTURE;
        ganimede.seed().putString("fab_tap", "app:" + FolderPopupFlow.FIXTURE).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            laidOut();
            assertEquals("fixture: Fixture never opened", 0, ganimede.live().getInt(uses, 0));
            onView(withId(R.id.ganimede_button)).perform(click());
            assertEquals("the app the button opened is counted once, as from the Home", 1, ganimede.live().getInt(uses, 0));
            ganimede.pressHome();
        }
    }

    /** Issue 288 B3: with "Vibrazione al tocco" off, the button's long press gives no tick (Ui.onLongPress); today it does. */
    @Test
    public void theButtonsLongPressFollowsTheHapticsSetting() {
        ganimede.seed().putBoolean("haptics", false).commit();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            laidOut();
            assertFalse("haptics off: the button's long press must not tick", buttonTicks());
        }
    }

    /**
     * Issue 288 B3: «Vibrazione al tocco» turned off in Settings while the Home lives; back on the Home, the button's long
     * press gives no tick. QuickButton arms it once, when MainActivity builds it (Ui.onLongPress), and the Home back from
     * Settings keeps that button: today it still ticks.
     */
    @Test
    public void theButtonsLongPressFollowsTheHapticsSettingChangedInSettings() throws InterruptedException {
        ganimede.seed().commit(); // haptics on, the default
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            laidOut();
            assertTrue("fixture: haptics on, the button's long press ticks", buttonTicks());
            ganimede.openSettings();
            IconsCardFlow.tap(withId(R.id.settings_gestures));
            ganimede.changes("haptics", false, () -> IconsCardFlow.tap(SettingsPress.toggle("haptics")));
            pressBack(); // the Gestures page: the settings home again
            SettingsPagesFlow.onHome();
            ganimede.awaitResumed(ganimede.mainClass(), Espresso::pressBackUnconditionally); // Settings closed: the Home
            WidgetPanelKit.awaitHomeFocus();
            laidOut();
            assertFalse("haptics turned off in Settings: back on the Home, the button's long press must not tick", buttonTicks());
        }
    }

    /** Whether the Ganimede button's long press ticks: its view's haptic feedback, which Ui.onLongPress arms. */
    private static boolean buttonTicks() {
        boolean[] ticks = new boolean[1];
        onView(withId(R.id.ganimede_button)).check((view, missing) -> {
            if (missing != null) throw missing;
            ticks[0] = view.isHapticFeedbackEnabled();
        });
        return ticks[0];
    }

    /** No favourites, events or player: the left column is free under the clock and the line. */
    private SharedPreferences.Editor freeLeftColumn() {
        return ganimede.seed().putString("fav", "").putBoolean("media_player", false).putBoolean("music_on_headset", false)
                .putBoolean("event_preview", false);
    }

    private static View laidOut() {
        View button = WidgetPanelKit.capture(R.id.ganimede_button);
        ViewConditionIdlingResource.await("button laid out", button, v -> v.isLaidOut() && v.getWidth() > 0 && !v.isLayoutRequested());
        return button;
    }

    /** Taps the button once it is laid out; the pop-up, once open at full size. */
}
