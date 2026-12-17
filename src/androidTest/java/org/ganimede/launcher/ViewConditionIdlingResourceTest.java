package org.ganimede.launcher;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Issue 298: when a window closes, Android tells the listeners of the detach while the view still says it is attached, and
 * no layout follows. The wait must announce the detach itself: without it Espresso notices only at its next check, 5 s later.
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public final class ViewConditionIdlingResourceTest {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test public void aClosedWindowIsAnnouncedWithoutAnotherEvent() {
        assertTrue(ganimede.seed().commit());
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            Dialog[] dialog = new Dialog[1];
            home.onActivity(a -> {
                dialog[0] = new Dialog(a);
                dialog[0].setContentView(new View(a));
                dialog[0].show();
            });
            View window = dialog[0].getWindow().getDecorView();
            ViewConditionIdlingResource.await("the dialog is on screen", window, View::isAttachedToWindow);
            AtomicBoolean announced = new AtomicBoolean();
            try (ViewConditionIdlingResource gone = new ViewConditionIdlingResource("detached", window, v -> !v.isAttachedToWindow())) {
                home.onActivity(a -> {
                    gone.registerIdleTransitionCallback(() -> announced.set(true));
                    assertFalse("still attached", announced.get());
                    dialog[0].dismiss();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                assertTrue("the detach was announced", announced.get());
            }
        }
    }
}
