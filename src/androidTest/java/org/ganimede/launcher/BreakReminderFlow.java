package org.ganimede.launcher;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.PowerManager;
import android.app.NotificationChannel;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.os.Build;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

/**
 * Issue 245, point a: the break reminder ("È ora di una pausa?") puts Ganimede's flat silhouette in the status bar, the 24 dp
 * vector ic_stat_ganimede, no longer the app icon's themed layer (108 dp, toned: a smudge at 24 dp). The real BreakReceiver
 * posts it; the system's list of the app's own notifications gives it back. Its colours are core IdentityIconsTest.
 */
@RunWith(AndroidJUnit4.class)
public final class BreakReminderFlow {
    private static final int REMINDER = 7, MARKER = 99; // BreakReceiver's notification id; one of the test

    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test
    public void reminderUsesTheFlatSilhouette() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        if (Build.VERSION.SDK_INT >= 33) Shell.run("pm grant " + GanimedeRule.PKG + " android.permission.POST_NOTIFICATIONS");
        NotificationManager notifications = app.getSystemService(NotificationManager.class);
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> new BreakReceiver().onReceive(app,
                    new Intent(app, BreakReceiver.class).putExtra("label", "Chrome").putExtra("min", 15)));
            Notifications.awaitSystem(() -> "the break reminder was not posted", () -> reminder(notifications) != null);
            int icon = reminder(notifications).getNotification().getSmallIcon().getResId();
            assertEquals("the reminder's status-bar icon", "ic_stat_ganimede", app.getResources().getResourceEntryName(icon));
            Drawable drawn = app.getDrawable(icon);
            assertTrue("the status-bar icon is a vector: " + drawn, drawn instanceof VectorDrawable);
            float dp = app.getResources().getDisplayMetrics().density;
            assertEquals("the status-bar icon is 24 dp wide", 24 * dp, drawn.getIntrinsicWidth(), 1);
            assertEquals("the status-bar icon is 24 dp high", 24 * dp, drawn.getIntrinsicHeight(), 1);
        } finally {
            notifications.cancel(REMINDER);
        }
    }

    /** Issue 305: the time is up with the screen off: nobody is on the app, no reminder. The marker posted after it shows Android has handled both. */
    @Test
    public void noReminderWithTheScreenOff() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        if (Build.VERSION.SDK_INT >= 33) Shell.run("pm grant " + GanimedeRule.PKG + " android.permission.POST_NOTIFICATIONS");
        NotificationManager notifications = app.getSystemService(NotificationManager.class);
        PowerManager power = app.getSystemService(PowerManager.class);
        try {
            Shell.run("input keyevent KEYCODE_SLEEP");
            Notifications.awaitSystem(() -> "the screen did not go off", () -> !power.isInteractive());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> new BreakReceiver().onReceive(app,
                    new Intent(app, BreakReceiver.class).putExtra("label", "Chrome").putExtra("min", 15)));
            notifications.createNotificationChannel(new NotificationChannel("test", "test", NotificationManager.IMPORTANCE_LOW));
            notifications.notify(MARKER, new Notification.Builder(app, "test").setSmallIcon(R.drawable.ic_stat_ganimede).build());
            Notifications.awaitSystem(() -> "the marker was not posted", () -> posted(notifications, MARKER) != null);
            assertNull("a reminder came with the screen off", reminder(notifications));
        } finally {
            Shell.run("input keyevent KEYCODE_WAKEUP");
            Shell.run("wm dismiss-keyguard");
            notifications.cancel(REMINDER);
            notifications.cancel(MARKER);
            notifications.deleteNotificationChannel("test");
        }
    }

    private static StatusBarNotification reminder(NotificationManager notifications) { return posted(notifications, REMINDER); }

    private static StatusBarNotification posted(NotificationManager notifications, int id) {
        return Arrays.stream(notifications.getActiveNotifications()).filter(n -> n.getId() == id).findFirst().orElse(null);
    }
}
