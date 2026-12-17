package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

/** Fable c3 P2-2: the drawn-icon cache follows the app's memory class, not a fixed 24 MB. */
public class IconCacheTest {
    private static final int MB = 1024 * 1024;

    public static void testQuarterOfTheMemoryClass() {
        eq(64 * MB, IconCache.bytes(256), "a 256 MB class: 64 MB, room for a big drawer at 80 dp on 3.5x (313 KB an icon)");
    }

    public static void testFloorAndCeiling() {
        eq(24 * MB, IconCache.bytes(48), "a small class keeps today's 24 MB");
        eq(96 * MB, IconCache.bytes(1024), "a huge class stops at 96 MB");
    }

    // Issue 219. API asked of the dev: IconCache.key(appKey, installed, resolvedFor, look, px), the drawn bitmap's cache key
    // from values a reload gives again (today Icons keys by the Drawable's identity: every new Item misses the cache).
    private static final String CLOCK = "com.android.deskclock/com.android.deskclock.DeskClock";
    private static final String APK = "/data/app/~~a/base.apk", FOR = "p|true|pack.x|true|0", LOOK = "squircle|original|0xFFFFFFFF", LOOK2 = "circle|original|0xFFFFFFFF";

    public static void testStableKeyEqualAcrossNewDrawables() {
        eq(IconCache.key(CLOCK, APK, FOR, LOOK, 147), IconCache.key(CLOCK, new String(APK), new String(FOR), new String(LOOK), 147),
                "the same app read again (new Item, new Drawable): the same key, so the bitmap drawn before is reused");
    }

    public static void testStableKeyChangesWithWhatChangesTheIcon() {
        String k = IconCache.key(CLOCK, APK, FOR, LOOK, 147);
        yes(!k.equals(IconCache.key(CLOCK + "#10", APK, FOR, LOOK, 147)), "the work profile's copy (key with the user's serial): its own bitmap, with the badge");
        yes(!k.equals(IconCache.key(CLOCK, "/data/app/~~b/base.apk", FOR, LOOK, 147)), "updated app: maybe a new icon");
        yes(!k.equals(IconCache.key(CLOCK, APK, "p|true|pack.y|true|0", LOOK, 147)), "another icon pack");
        yes(!k.equals(IconCache.key(CLOCK, APK, FOR, LOOK2, 147)), "another look (shape, glyph, tint)");
        yes(!k.equals(IconCache.key(CLOCK, APK, FOR, LOOK, 168)), "another size in px");
        yes(!IconCache.key("a", "bc", FOR, LOOK, 147).equals(IconCache.key("ab", "c", FOR, LOOK, 147)), "fields do not run into each other");
    }

    // Issue 277 (user's decision of 16/12, audit perf 16). API asked of the dev: IconCache.trimTo(level, size), the size in
    // bytes Icons.trim leaves the drawn-icon cache at for an onTrimMemory level. ComponentCallbacks2's levels:
    private static final int RUNNING_MODERATE = 5, RUNNING_LOW = 10, RUNNING_CRITICAL = 15, UI_HIDDEN = 20, BACKGROUND = 40,
            MODERATE = 60, COMPLETE = 80;

    public static void testHidingTheHomeAloneFreesNoIcon() {
        eq(64 * MB, IconCache.trimTo(UI_HIDDEN, 64 * MB), "the Home hidden (UI_HIDDEN): it comes back at once, every icon stays");
        eq(64 * MB, IconCache.trimTo(RUNNING_MODERATE, 64 * MB), "running, memory a little short: every icon stays");
    }

    public static void testMemoryShortWhileRunningHalvesTheIcons() {
        eq(32 * MB, IconCache.trimTo(RUNNING_LOW, 64 * MB), "running, memory low: half the drawn icons go");
        eq(32 * MB, IconCache.trimTo(RUNNING_CRITICAL, 64 * MB), "running, memory critical: half the drawn icons go");
    }

    public static void testInTheBackgroundTheIconsAreHalvedNotCleared() {
        eq(32 * MB, IconCache.trimTo(BACKGROUND, 64 * MB),
                "in the background (BACKGROUND): half kept, so the icons drawn last do not flash back in on return (16/12)");
        eq(32 * MB, IconCache.trimTo(MODERATE, 64 * MB), "in the background, mid-list of what Android would kill: still half");
    }

    public static void testAboutToBeKilledTheIconsAreCleared() {
        eq(0, IconCache.trimTo(COMPLETE, 64 * MB), "next to be killed (COMPLETE): everything goes, as Android asks");
    }

    public static void testAnOddOrEmptyCacheIsHalvedDown() {
        eq(3, IconCache.trimTo(BACKGROUND, 7), "7 bytes: 3 kept, never more than half");
        eq(0, IconCache.trimTo(BACKGROUND, 0), "an empty cache stays empty");
    }
}
