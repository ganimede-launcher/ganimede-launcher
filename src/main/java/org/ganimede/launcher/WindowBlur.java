package org.ganimede.launcher;

import org.ganimede.launcher.core.Blur;

import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.function.Consumer;

/** Applies a window's own background blur (Android 12+), and asks the system whether it draws window blurs now. */
final class WindowBlur {
    private WindowBlur() {}

    /**
     * Within the window's bounds, through its own background, drawn with the window's frames (issue 284: the window
     * manager's FLAG_BLUR_BEHIND came late and dropped on each return). A translucent window only: Home, Settings and
     * Motion's pop-ups from values-v31. Android dedups an unchanged radius and follows the system's blur switch by itself.
     */
    static void background(Window w, int px) {
        if (w == null || Build.VERSION.SDK_INT < Blur.API) return; // no such method before Android 12
        w.setBackgroundBlurRadius(px);
    }

    /** Whether the system draws window blurs now (issue 203): never before Android 12, nor under battery saver, nor where off or unsupported. */
    static boolean enabled(Window w) {
        return Build.VERSION.SDK_INT >= Blur.API && w.getWindowManager().isCrossWindowBlurEnabled();
    }

    /** Why it does not (Blur.reason), from what Android tells: battery saver, the Developer options' switch. */
    static String reason(Context c) {
        boolean blursOff;
        try { // "Allow window-level blurs" in Developer options; a system that hides the key counts as not off
            blursOff = Settings.Global.getInt(c.getContentResolver(), "disable_window_blurs", 0) == 1;
        } catch (SecurityException e) {
            blursOff = false;
        }
        return Blur.reason(c.getSystemService(PowerManager.class).isPowerSaveMode(), blursOff);
    }

    /** While {@code w} is on screen, {@code changed} runs each time the system turns window blurs off or on. The listener goes with the window. */
    static void follow(Window w, Runnable changed) {
        if (w == null || Build.VERSION.SDK_INT < Blur.API) return;
        WindowManager wm = w.getWindowManager();
        boolean[] was = new boolean[1];
        Consumer<Boolean> listener = on -> {
            if (on == was[0]) return; // the call that comes with adding the listener: nothing changed
            was[0] = on;
            changed.run();
        };
        w.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                was[0] = wm.isCrossWindowBlurEnabled();
                wm.addCrossWindowBlurEnabledListener(listener);
            }

            @Override public void onViewDetachedFromWindow(View v) {
                wm.removeCrossWindowBlurEnabledListener(listener);
            }
        });
    }
}
