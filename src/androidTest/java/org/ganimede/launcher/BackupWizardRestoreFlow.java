package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.content.pm.LauncherApps;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 274: a backup restored from the guided setup's first step (053), through the system's picker and the confirmation.
 * The "Backup ripristinato" window (Specifica point 8) comes first, over the step; the wizard goes on only once it is closed
 * (lot defect 8). Was e2e/sections/16-backup.sh "Backup: restore from the first wizard step" (rule 27; its decision is
 * SettingsOpenTest.testARestoreFromTheWizardGoesOnToTheHomeStepOrEnds).
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30) // MediaStore.Downloads, as SettingsPagesFlow
public final class BackupWizardRestoreFlow {
    private static final String FILE = "ganimede-backup-274-wizard.json", HOME = GanimedeRule.PKG + ".MainActivity";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @After public void giveHomeBack() throws Exception {
        PinShortcutFlow.role("add-role-holder android.app.role.HOME " + PinShortcutFlow.OTHER_HOME);
    }

    /** Ganimede is not the Home app: the window first, then the home-app step with the file's settings saved. */
    @Test
    public void aRestoreFromTheWizardShowsTheWindowThenTheHomeStep() throws Exception {
        restoredFromTheWizard(false);
        onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()); // "Chiudi"
        onTheHomeStep("closed, the window leaves the home-app step");
        assertEquals("the file's settings are saved", 12, ganimede.prefs().getInt("fav_gap", 0));
        assertTrue("onboarded", ganimede.prefs().getBoolean("onboarded", false));
        ganimede.awaitResumed(HOME, () -> onView(withId(R.id.wizard_next)).perform(click())); // "Avanti": the wizard ends there
    }

    /**
     * Lot defect 8: Ganimede is already the Home app, so the wizard ends with the restore; the window must not end up behind the
     * Home started at once. It stays in front, in focus, and the Home comes once it is closed.
     */
    @Test
    public void aRestoreFromTheWizardAsTheHomeAppShowsTheWindowBeforeTheHome() throws Exception {
        PinShortcutFlow.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG);
        Notifications.awaitSystem(() -> "Ganimede did not become the Home app",
                () -> InstrumentationRegistry.getInstrumentation().getTargetContext().getSystemService(LauncherApps.class).hasShortcutHostPermission());
        Notifications.listenerOff(); // something to allow again, so the window has a list
        restoredFromTheWizard(true);
        onView(withId(R.id.restore_missing)).inRoot(isDialog()).check(matches(isDisplayed())); // in focus: not behind the Home
        ganimede.awaitResumed(HOME, () -> onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click()));
        assertTrue("onboarded", ganimede.prefs().getBoolean("onboarded", false));
    }

    /** Lot defect 8: in the guide, "Privacy e permessi" from the window does not leave the path: Back returns to the step. */
    @Test
    public void thePrivacyButtonInTheWizardComesBackToTheGuide() throws Exception {
        restoredFromTheWizard(false);
        onView(withId(android.R.id.button3)).inRoot(isDialog()).perform(click()); // "Privacy e permessi"
        onView(withId(R.id.settings_permission_notifications)).check((row, missing) -> { if (missing != null) throw missing; });
        pressBack();
        onTheHomeStep("back from Privacy, the guide's home-app step again");
    }

    /**
     * A file of this phone with fav_gap 12, in Downloads; then a fresh install with Italiano chosen, the wizard on its first
     * step, "Ripristina un backup", the picker, the confirmation: the restore has run on its thread and ended.
     */
    private void restoredFromTheWizard(boolean asHome) throws Exception {
        if (!asHome) PinShortcutFlow.role("add-role-holder android.app.role.HOME " + PinShortcutFlow.OTHER_HOME);
        assertTrue(ganimede.seed().putInt("fav_gap", 12).commit());
        BackupKit.save(ganimede);
        byte[] backup = BackupKit.bytes();
        ganimede.download(FILE, "application/json", out -> out.write(backup));
        assertTrue(ganimede.prefs().edit().clear().putString("lang", "it").commit()); // a fresh install, Italiano chosen
        ganimede.startAndAwait(new Intent().setClassName(GanimedeRule.PKG, ganimede.settingsClass())
                .putExtra("wizard", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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

    /** The wizard shows its home-app step, "Rendila la tua Home". */
    private static void onTheHomeStep(String what) {
        String title = T.t(InstrumentationRegistry.getInstrumentation().getTargetContext(), "Make it your home");
        onView(withId(R.id.wizard_title)).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals(what, title, ((TextView) view).getText().toString());
        });
    }
}
