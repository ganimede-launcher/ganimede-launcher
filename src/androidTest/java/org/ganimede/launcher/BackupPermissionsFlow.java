package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.Surface;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * Issue 274, Specifica point 8: permissions are not in a file (Android gives them only to the person), so the end of a
 * restore lists what to allow again, and its button opens "Privacy e permessi". Through the real picker and confirmation.
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30) // MediaStore.Downloads, as SettingsPagesFlow
public final class BackupPermissionsFlow {
    private static final String FILE = "ganimede-backup-274.json";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final WidgetPanelKit widgets = new WidgetPanelKit();

    @After public void close() { widgets.close(); }

    @Test
    public void theRestoreEndsListingWhatToAllowAgain() throws Exception {
        restoredThroughThePicker();
        String notifications = T.t(InstrumentationRegistry.getInstrumentation().getTargetContext(), "Notification access"); // Italian
        onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed())).check((list, missing) -> {
            if (missing != null) throw missing;
            String said = list instanceof TextView t ? t.getText().toString() : WidgetPanelKit.descendants(list, TextView.class).stream()
                    .map(v -> v.getText().toString()).reduce("", (a, b) -> a + "\n" + b);
            assertTrue("the list names \"" + notifications + "\": " + said, said.contains(notifications));
        });
    }

    /**
     * Lot defect 9: the way to "Privacy e permessi" is a real button of the window (its neutral one, named as the page), at
     * least 48 dp tall for a finger, not a text that happens to take a tap; it opens the page.
     */
    @Test
    public void theFinalWindowHasAPrivacyButtonThatOpensThePage() throws Exception {
        restoredThroughThePicker();
        String privacy = T.t(InstrumentationRegistry.getInstrumentation().getTargetContext(), "Privacy & permissions");
        onView(withId(android.R.id.button3)).inRoot(isDialog()).check(matches(isDisplayed())).check((button, missing) -> {
            if (missing != null) throw missing;
            assertTrue("a button, not a text: " + button.getClass().getName(), button instanceof android.widget.Button);
            assertEquals("named as the page", privacy, ((TextView) button).getText().toString());
            float dp = button.getResources().getDisplayMetrics().density;
            assertTrue("at least 48 dp tall: " + button.getHeight() / dp + " dp", button.getHeight() >= Math.round(48 * dp));
        });
        onView(withId(android.R.id.button3)).inRoot(isDialog()).perform(click());
        onView(withId(R.id.settings_permission_notifications)).check((row, missing) -> { if (missing != null) throw missing; }); // "Privacy e permessi"
    }

    /** Lot defect 12: the screen turns while the final window is open; Settings is built again and the window with it. */
    @Test
    public void theFinalWindowSurvivesARotation() throws Exception {
        restoredThroughThePicker();
        onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed()));
        String user = Shell.run("settings get system user_rotation").trim();
        Shell.rotationLocked(() -> {
            Activity turned = ganimede.awaitResumed(ganimede.settingsClass(), () -> Shell.run("settings put system user_rotation 1"));
            int rotation = turned.getDisplay().getRotation();
            assertTrue("the screen did not turn (rotation " + rotation + ")", rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270);
            onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed())); // built again with Settings
            ganimede.awaitResumed(ganimede.settingsClass(), () -> Shell.restoreSetting("system", "user_rotation", user));
        });
        onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed())); // and turned back
    }

    /**
     * The user's Home backed up to Downloads, then restored through Settings › Backup, the system's picker and the
     * confirmation, without notification access (as on a new phone: no badges): the final window is open.
     */
    private void restoredThroughThePicker() throws Exception {
        Notifications.listenerOff();
        assertTrue(BackupKit.usersHome(ganimede, List.of(), List.of()).commit());
        BackupKit.save(ganimede);
        byte[] backup = BackupKit.bytes();
        ganimede.download(FILE, "application/json", out -> out.write(backup));

        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_backup));
        onView(withId(R.id.settings_backup_restore)).check((row, missing) -> { if (missing != null) throw missing; });
        ganimede.awaitResumed(ganimede.settingsClass(), () -> {
            IconsCardFlow.tap(withId(R.id.settings_backup_restore));
            Picker.pick(FILE);
        });
        SettingsPagesFlow.restoreAsked();
        View question = WidgetPanelKit.captureInDialog(android.R.id.message);
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // starts the restore on its own thread
        SettingsPagesFlow.awaitFileJobEnded();
        ViewConditionIdlingResource.await("the restore confirmation closed", question, v -> !v.isAttachedToWindow());
    }
}
