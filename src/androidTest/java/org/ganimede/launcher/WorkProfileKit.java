package org.ganimede.launcher;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.UiAutomation;
import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

import androidx.test.platform.app.InstrumentationRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Issue 276: a real managed (work) profile of the device's user, as e2e/sections/18-icons-c.sh makes it
 * ({@code pm create-user --profileOf 0 --managed}), with apps installed in it; removed on close, also when the test fails
 * (rule 23: the next test sees no app in more). A system that refuses the profile fails the test with its answer: never a
 * skip (rules 15 and 27). Apps made the profile's own ({@link #onlyThere}) go back to the device's user before the profile
 * goes, or removing it would take them off the device.
 */
final class WorkProfileKit implements AutoCloseable {
    private static final String NAME = "ganimede-work";
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final List<String> movedAway = new ArrayList<>();
    /** The profile's user id, its handle and the serial number the app's keys carry ("package/class#serial"). */
    final int id;
    final UserHandle user;
    final long serial;

    WorkProfileKit() {
        removeLeftovers();
        String made = Shell.run("pm create-user --profileOf 0 --managed " + NAME);
        Matcher m = Pattern.compile("id (\\d+)").matcher(made);
        assertTrue("this system refuses a managed profile ('pm create-user --profileOf 0 --managed'): " + made, m.find());
        id = Integer.parseInt(m.group(1));
        user = UserHandle.getUserHandleForUid(id * 100_000); // UserHandle.PER_USER_RANGE
        long s = -1;
        try {
            String started = Shell.run("am start-user -w " + id);
            UserManager um = app.getSystemService(UserManager.class);
            assertTrue("the work profile " + id + " did not start: " + started, um.isUserUnlocked(user));
            s = um.getSerialNumberForUser(user);
            assertTrue("the work profile " + id + " has no serial number", s >= 0);
        } catch (RuntimeException | AssertionError e) {
            close();
            throw e;
        }
        serial = s;
    }

    /** Installs the device's {@code pkg} in the profile too (as an IT department does), once its broadcasts are delivered. */
    void install(String pkg) {
        String out = Shell.run("pm install-existing --user " + id + " " + pkg);
        assertFalse("the work profile did not take " + pkg + ": " + out, activities(pkg, user).isEmpty());
        // the profile's first boot goes on after start-user: the checks start once its broadcasts are delivered (18-icons-c.sh)
        Shell.run("am wait-for-broadcast-idle");
    }

    /** {@code pkg}, a system app installed in the profile, only there: gone from the device's user until close. */
    void onlyThere(String pkg) {
        movedAway.add(pkg);
        String out = Shell.run("pm uninstall --user 0 " + pkg);
        assertTrue("the device's user kept " + pkg + ": " + out, activities(pkg, Process.myUserHandle()).isEmpty());
    }

    /** The key Ganimede saves for the profile's copy of {@code component} ("package/class"). */
    String key(String component) { return component + "#" + serial; }

    /** The name the system gives the profile's app {@code pkg}, as its launcher lists it. */
    String label(String pkg) {
        List<LauncherActivityInfo> l = activities(pkg, user);
        assertFalse("the work profile has no " + pkg, l.isEmpty());
        return l.get(0).getLabel().toString();
    }

    /**
     * That name as Android's own Settings show another profile's app, in {@code c}'s language: PackageManager.getUserBadgedLabel,
     * the public face of UserManager.getBadgedLabelForUser (hidden from apps).
     */
    String badged(Context c, String pkg) {
        String plain = label(pkg), badged = c.getPackageManager().getUserBadgedLabel(plain, user).toString();
        assertFalse("fixture: Android does not mark the work profile's names (" + badged + ")", badged.equals(plain));
        return badged;
    }

    /** The profile paused, as from the quick settings' work tile: its apps leave the Home (Apps.java, isQuietModeEnabled). */
    void pause() {
        UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        UserManager um = app.getSystemService(UserManager.class);
        ui.adoptShellPermissionIdentity("android.permission.MODIFY_QUIET_MODE", "android.permission.MANAGE_USERS");
        try {
            um.requestQuietModeEnabled(true, user);
        } finally {
            ui.dropShellPermissionIdentity();
        }
        assertTrue("the work profile " + id + " did not pause", um.isQuietModeEnabled(user));
    }

    private List<LauncherActivityInfo> activities(String pkg, UserHandle who) {
        return app.getSystemService(LauncherApps.class).getActivityList(pkg, who);
    }

    /** A run that died before its close left its profile: a second managed profile would be refused. */
    private static void removeLeftovers() {
        Matcher m = Pattern.compile("UserInfo\\{(\\d+):" + NAME + ":").matcher(Shell.run("pm list users"));
        while (m.find()) Shell.run("pm remove-user --wait " + m.group(1));
    }

    @Override public void close() {
        for (String pkg : movedAway) Shell.run("pm install-existing --user 0 " + pkg);
        String out = Shell.run("pm remove-user --wait " + id);
        assertTrue("the work profile " + id + " was not removed: " + out, out.contains("Success"));
    }
}
