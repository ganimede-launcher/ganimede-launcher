package org.ganimede.launcher.core;

/** How much memory the drawn-icon cache (Icons) may take. */
public final class IconCache {
    private static final int MB = 1024 * 1024;

    /** A quarter of the app's memory class (MB, ActivityManager.getMemoryClass), from 24 MB to 96 MB. */
    public static int bytes(int memoryClassMb) {
        return Math.max(24, Math.min(96, memoryClassMb / 4)) * MB;
    }

    /**
     * A drawn app icon's cache key, from what a reload of the app gives again (a new Drawable each time): the app's key
     * (with its profile), its install, what its icon was resolved for, then the look and the size it is drawn in.
     */
    public static String key(String appKey, String installed, String resolvedFor, String look, int px) {
        return appKey + '\0' + installed + '\0' + resolvedFor + '\0' + look + '\0' + px;
    }

    /** ComponentCallbacks2's onTrimMemory levels this reads. */
    private static final int RUNNING_LOW = 10, UI_HIDDEN = 20, COMPLETE = 80;

    /**
     * The bytes the cache keeps of {@code size} at an onTrimMemory {@code level} (issue 277): about to be killed (COMPLETE)
     * none; the Home only hidden (UI_HIDDEN) or memory a little short (RUNNING_MODERATE) all; else half, in the background
     * too, so the icons drawn last do not flash back in on return (user, 16/12).
     */
    public static int trimTo(int level, int size) {
        if (level >= COMPLETE) return 0;
        return frees(level) ? size / 2 : size;
    }

    /** Whether an onTrimMemory level frees anything: not the Home only hidden, nor memory a little short. */
    public static boolean frees(int level) {
        return level != UI_HIDDEN && level >= RUNNING_LOW;
    }

    private IconCache() {}
}
