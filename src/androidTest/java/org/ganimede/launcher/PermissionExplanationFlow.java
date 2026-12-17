package org.ganimede.launcher;

import static org.junit.Assert.assertNotNull;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.accessibility.AccessibilityWindowInfo;
import android.view.accessibility.AccessibilityNodeInfo;
import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.Until;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Set;
import java.util.regex.Pattern;

/** Issue 113, the four explanation/permission steps of e2e/sections/21-perms.sh. */
@RunWith(AndroidJUnit4.class)
public final class PermissionExplanationFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());

    @Before public void withoutNotificationAccess() {
        Notifications.listenerOff();
        assertTrue(ganimede.seed().commit());
    }

    @After public void closeSystemPermissionDialog() {
        if (device.hasObject(permissionController())) device.pressBack();
    }

    @Test public void notificationPreviewExplainsStepsSurvivesRotationAndCancelUnchecksIt() throws Exception {
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_notifications));
        IconsCardFlow.tap(SettingsPress.toggle("notif_preview"));
        explanation();
        assertTrue("the first tap did not turn notif_preview on", ganimede.prefs().getBoolean("notif_preview", false));

        Shell.rotationLocked(() -> {
            int before = WidgetPanelKit.captureInDialog(R.id.ask_message).getResources().getConfiguration().orientation;
            int turned = before == Configuration.ORIENTATION_PORTRAIT ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT;
            turn(turned);
            explanation();
            assertTrue("rotation turned notif_preview off", ganimede.prefs().getBoolean("notif_preview", false));
            turn(before);
            explanation();
            assertTrue("turning back turned notif_preview off", ganimede.prefs().getBoolean("notif_preview", false));
        });

        cancelExplanation();
        assertFalse("Cancel left notif_preview true", ganimede.prefs().getBoolean("notif_preview", false));
        onView(SettingsPress.toggle("notif_preview")).perform(Pictures.centred());
        onView(allOf(withId(R.id.settings_toggle_switch), isDescendantOfA(SettingsPress.toggle("notif_preview"))))
                .check(matches(isDisplayed())).check(matches(isNotChecked()));
    }

    @Test public void calendarSummaryWithoutAccessExplainsAndCancelRemovesItFromTheSet() throws Exception {
        ganimede.launchHome();
        WidgetPanelKit.awaitHomeFocus();
        onView(WidgetPanelKit.entry(R.id.favourite_row,
                "com.google.android.calendar/com.android.calendar.AllInOneActivity")).perform(longClick());
        WidgetPanelKit.awaitSheet(R.id.menu_sheet);
        WidgetPanelKit.inFocusedDialog(R.id.menu_favourite).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing; // the same id also carries «Aggiungi ai preferiti»: a favourite's menu removes
            assertEquals("Rimuovi dai preferiti", ((TextView) ((android.view.ViewGroup) view).getChildAt(1)).getText().toString()); // glyph, label
        });
        WidgetPanelKit.inFocusedDialog(R.id.menu_notification_summary).perform(Pictures.centred(), click());
        explanation();
        assertTrue("the menu did not turn summary on", ganimede.prefs().getBoolean("summary", false));
        assertTrue("the menu did not add Calendar", ganimede.prefs().getStringSet("summary_apps", Set.of()).contains("com.google.android.calendar"));
        cancelExplanation();
        assertFalse("Cancel left summary true", ganimede.prefs().getBoolean("summary", false));
        assertFalse("Cancel left Calendar in summary_apps", ganimede.prefs().getStringSet("summary_apps", Set.of()).contains("com.google.android.calendar"));
    }

    @Test public void quickLockExplainsItsSystemLanguageNameAndCancelLeavesItOff() throws Exception {
        String services = Shell.run("settings get secure enabled_accessibility_services").trim();
        Shell.run("settings delete secure enabled_accessibility_services");
        try {
            ganimede.openSettings();
            IconsCardFlow.tap(withId(R.id.settings_gestures));
            IconsCardFlow.tap(SettingsPress.toggle("quick_lock"));
            explanation();
            // Android's locale, independent of Ganimede's Italian preference (as in the shell step).
            String language = InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getResources().getConfiguration().getLocales().get(0).getLanguage();
            String label = language.equals("it") ? "Blocco rapido Ganimede" : "Ganimede Quick Lock";
            WidgetPanelKit.inFocusedDialog(R.id.ask_message).check((view, missing) -> {
                if (missing != null) throw missing;
                String message = ((TextView) view).getText().toString();
                assertTrue("Quick Lock's explanation does not say Attiva and the system label “" + label + "”: " + message,
                        message.contains("Attiva") && message.contains(label));
            });
            cancelExplanation();
            assertFalse("Cancel left quick_lock true", ganimede.prefs().getBoolean("quick_lock", false));
        } finally {
            Shell.restoreSetting("secure", "enabled_accessibility_services", services);
        }
    }

    @Test public void backOnTheContactsPermissionIsNotARefusalAndTheNextTapAsksAgain() throws Exception {
        // Orchestrator clears permissions with package data; revoking a granted permission here would kill the test process.
        assertEquals("Contacts must start denied under Orchestrator clearPackageData", PackageManager.PERMISSION_DENIED,
                InstrumentationRegistry.getInstrumentation().getTargetContext().checkSelfPermission(Manifest.permission.READ_CONTACTS));
        Shell.run("pm clear-permission-flags " + GanimedeRule.PKG + " android.permission.READ_CONTACTS user-set user-fixed");
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_privacy));
        IconsCardFlow.tap(withId(R.id.settings_permission_contacts));
        asksForPermission("the first tap did not open Android's Contacts permission dialog");
        device.pressBack(); // only Android's dialog is driven by UiAutomator
        assertTrue("Back did not close Android's permission dialog", device.wait(Until.gone(permissionController()), 5_000));
        SettingsPress.awaitReady(withId(R.id.settings_permission_contacts));
        onView(withId(R.id.settings_permission_contacts)).check(matches(isDisplayed()));
        assertFalse("Back was recorded as a refusal", ganimede.prefs().getBoolean("asked:" + Manifest.permission.READ_CONTACTS, false));

        IconsCardFlow.tap(withId(R.id.settings_permission_contacts));
        asksForPermission("the next tap did not ask again (opened App info?)");
        device.pressBack();
        assertTrue("Back did not close the second permission dialog", device.wait(Until.gone(permissionController()), 5_000));
        SettingsPress.awaitReady(withId(R.id.settings_permission_contacts));
    }

    private static BySelector permissionController() {
        return By.pkg(Pattern.compile(".*permissioncontroller"));
    }

    private void asksForPermission(String failure) {
        assertTrue(failure + " within 8 s", device.wait(Until.hasObject(permissionController()), 8_000));
        // Back before the dialog's window has input focus is dropped and the system ANRs the task (CI 48925219519)
        assertTrue(failure + ": the dialog never got the focus", device.wait(d -> permissionControllerFocused(), 8_000));
    }

    private static boolean permissionControllerFocused() {
        for (AccessibilityWindowInfo w : InstrumentationRegistry.getInstrumentation().getUiAutomation().getWindows()) {
            AccessibilityNodeInfo root = w.isFocused() ? w.getRoot() : null;
            if (root != null && String.valueOf(root.getPackageName()).endsWith("permissioncontroller")) return true;
        }
        return false;
    }

    /** Settings is rebuilt by Android; the saved explanation must be present on the new activity. */
    private void turn(int orientation) throws InterruptedException {
        Activity rebuilt = ganimede.awaitResumed(ganimede.settingsClass(),
                () -> Shell.run("settings put system user_rotation " + (orientation == Configuration.ORIENTATION_LANDSCAPE ? 1 : 0)));
        assertEquals("Settings was not rebuilt in the requested orientation", orientation, rebuilt.getResources().getConfiguration().orientation);
    }

    private static void explanation() {
        WidgetPanelKit.awaitSheet(R.id.ask_message);
        WidgetPanelKit.inFocusedDialog(R.id.ask_message).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            String message = ((TextView) view).getText().toString();
            assertTrue("no explanation of restricted settings: " + message, message.contains("Consenti impostazioni con restrizioni"));
            for (String step : new String[]{"1.", "2.", "3.", "4.", "Info app"})
                assertTrue("the explanation is missing “" + step + "”: " + message, message.contains(step));
        });
    }

    private static void cancelExplanation() {
        View message = WidgetPanelKit.captureInDialog(R.id.ask_message);
        onView(withId(R.id.ask_negative)).inRoot(WidgetPanelKit.dialogWith(R.id.ask_message)).perform(click());
        ViewConditionIdlingResource.await("Cancel did not close the explanation", message, v -> !v.isAttachedToWindow());
        onView(withId(R.id.ask_message)).check(doesNotExist());
    }

    /** Issue 303: Android stops asking after two refusals; the next tap on the date then opens App info, never nothing. */
    @Test public void theDateOpensAppInfoAfterTheCalendarIsRefusedTwice() throws Exception {
        assertEquals("the calendar must start denied under Orchestrator clearPackageData", PackageManager.PERMISSION_DENIED,
                InstrumentationRegistry.getInstrumentation().getTargetContext().checkSelfPermission(Manifest.permission.READ_CALENDAR));
        Shell.run("pm clear-permission-flags " + GanimedeRule.PKG + " android.permission.READ_CALENDAR user-set user-fixed");
        assertTrue(ganimede.seed().commit());
        ganimede.launchHome();
        WidgetPanelKit.awaitHomeFocus();
        refuseTheCalendar("first");
        refuseTheCalendar("second");
        CalendarHomeFlow.Opened info = new CalendarHomeFlow.Opened(
                i -> android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(i.getAction()));
        InstrumentationRegistry.getInstrumentation().addMonitor(info);
        try {
            onView(withId(R.id.home_date)).perform(click());
            assertNotNull("the third tap opens App info", info.intent);
        } finally {
            InstrumentationRegistry.getInstrumentation().removeMonitor(info);
        }
    }

    private void refuseTheCalendar(String time) {
        onView(withId(R.id.home_date)).perform(click());
        asksForPermission("the " + time + " tap on the date did not open Android's permission dialog");
        device.findObject(By.res(Pattern.compile(".*:id/permission_deny(_and_dont_ask_again)?_button"))).click(); // Android's own dialog
        assertTrue("the " + time + " refusal did not close the dialog", device.wait(Until.gone(permissionController()), 5_000));
        WidgetPanelKit.awaitHomeFocus();
    }
}
