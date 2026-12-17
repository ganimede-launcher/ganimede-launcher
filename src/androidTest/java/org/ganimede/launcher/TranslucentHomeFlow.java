package org.ganimede.launcher;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.view.Display;
import android.view.Surface;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.uiautomator.UiDevice;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 284, option B: from Android 12 the Home's theme is translucent, so the wallpaper's blur can be the window's own
 * background blur. Android counts a translucent activity as covering what is under it only because the Home shows the
 * wallpaper (ActivityRecord: mOccludesParent = !(translucent || floating) || windowShowWallpaper). These guard what a
 * translucent window would otherwise cost: the app the Home key leaves keeps running on screen under it, and "rotate" off
 * no longer holds portrait (a covering activity's orientation is the one Android follows). Settings, in its own task
 * (taskAffinity), stands for that app: an activity of this process whose lifecycle the test sees, with no orientation of
 * its own. The screen is a phone's (portrait at rotation 0).
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 31)
public final class TranslucentHomeFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private boolean rotated;

    @After public void restoreRotation() throws RemoteException {
        if (!rotated) return;
        device.setOrientationNatural();
        device.unfreezeRotation();
    }

    @Test public void theAppTheHomeKeyLeavesIsStopped() throws InterruptedException {
        ganimede.seed().putInt("blur_home", 100).commit();
        ganimede.openSettings();
        ganimede.awaitStage(ganimede.settingsClass(), Stage.STOPPED, () -> {
            try {
                ganimede.pressHome();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }, a -> {});
    }

    @Test public void withRotateOffTheHomeTurnsALandscapeScreenBackToPortrait() throws InterruptedException {
        ganimede.seed().putInt("blur_home", 100).putBoolean("rotate", false).commit();
        ganimede.openSettings();
        rotated = true;
        GanimedeRule.change("the screen turned landscape under Settings", () -> !portrait(), this::onDisplay, () -> {
            try {
                device.setOrientationLeft();
            } catch (RemoteException e) {
                throw new AssertionError(e);
            }
        });
        ganimede.pressHome();
        GanimedeRule.change("the Home, rotate off, turned the screen back to portrait", this::portrait, this::onDisplay, () -> {});
    }

    private boolean portrait() {
        int r = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRotation();
        return r == Surface.ROTATION_0 || r == Surface.ROTATION_180;
    }

    /** Wakes {@code wake} at each change of the screens (a rotation among them); returns what stops it. */
    private Runnable onDisplay(Runnable wake) {
        DisplayManager displays = app.getSystemService(DisplayManager.class);
        DisplayManager.DisplayListener changed = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) {}
            @Override public void onDisplayRemoved(int id) {}
            @Override public void onDisplayChanged(int id) { wake.run(); }
        };
        displays.registerDisplayListener(changed, new Handler(Looper.getMainLooper()));
        return () -> displays.unregisterDisplayListener(changed);
    }
}
