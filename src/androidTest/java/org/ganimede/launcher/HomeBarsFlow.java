package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.WindowInsetsController;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Issue 287: the bar icons the window manager draws over a dark-text Home and over a sheet opened from it. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public final class HomeBarsFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    private void darkTextHome() {
        assertTrue("seed a dark-text Home independently for each test", ganimede.seed()
                .putString("text_color", "dark").putInt("dim_home", 0)
                .putString("fav", "f:bars")
                .putString("folder:bars", "{\"name\":\"Bars\",\"where\":\"fav\",\"apps\":[]}").commit());
    }

    @Test public void darkTextGivesDarkStatusIcons() {
        darkTextHome();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            onView(withId(R.id.home_screen)).check(matches(isDisplayed()));
            assertEquals("dark-text Home status icons (window manager)", "dark", SettingsSheetBarsFlow.statusBarIcons());
            assertDarkNavigationIcons(R.id.home_screen);
        }
    }

    @Test public void aSheetOverTheDarkTextHomeKeepsDarkIcons() {
        darkTextHome();
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            onView(allOf(withId(R.id.folder_row), isDescendantOfA(withId(R.id.home_screen)))).perform(longClick());
            WidgetPanelKit.awaitSheet(R.id.menu_sheet);
            onView(withId(R.id.menu_sheet)).check(matches(isDisplayed()));
            // Do not assert the Home's appearance first: this must independently reach Motion's window while A1 is red.
            assertEquals("sheet over dark-text Home status icons (window manager)", "dark", SettingsSheetBarsFlow.statusBarIcons());
            assertDarkNavigationIcons(R.id.menu_sheet);
        }
    }

    private static void assertDarkNavigationIcons(int id) {
        onView(withId(id)).check((view, missing) -> {
            if (missing != null) throw missing;
            WindowInsetsController controller = view.getWindowInsetsController();
            assertNotNull("the focused window has an insets controller", controller);
            int lightNavigation = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            assertEquals("dark-text Home and its sheet request dark navigation icons", lightNavigation,
                    controller.getSystemBarsAppearance() & lightNavigation);
        });
    }
}
