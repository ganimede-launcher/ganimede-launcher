package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.ganimede.launcher.core.Bricks;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Issue 293 G8: a real provider event and TextView; BricksTest alone does not check EventSection's preference read. */
@RunWith(AndroidJUnit4.class)
public final class EventSizeFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test public void anEventSizeBelowTheLimitIsClampedWhenRead() {
        eventSize(1, Bricks.find("event").smin());
    }

    @Test public void anEventSizeAboveTheLimitIsClampedWhenRead() {
        eventSize(25, Bricks.find("event").smax());
    }

    private void eventSize(int stored, int expectedSp) {
        CalendarKit.grantRead();
        try (CalendarKit calendar = new CalendarKit()) {
            calendar.event("X", 60, 30); // short enough to fit without the legitimate long-title shrinking
            assertTrue(ganimede.seed().putBoolean("event_preview", true).putInt("event_size", stored).commit());
            try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
                View section = WidgetPanelKit.capture(R.id.home_event_list);
                CalendarKit.awaitRead(section);
                onView(withId(R.id.home_event_row)).check(matches(isDisplayed())).check((view, missing) -> {
                    if (missing != null) throw missing;
                    TextView text = (TextView) view;
                    float expectedPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, expectedSp,
                            text.getResources().getDisplayMetrics());
                    assertEquals("event_size=" + stored + " must be clamped to " + expectedSp + " sp when the section reads prefs",
                            expectedPx, text.getTextSize(), 0.1f);
                });
            }
        }
    }
}
