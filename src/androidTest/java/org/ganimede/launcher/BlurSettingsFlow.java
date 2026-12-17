package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.InjectEventSecurityException;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.action.GeneralLocation;
import androidx.test.espresso.action.GeneralSwipeAction;
import androidx.test.espresso.action.MotionEvents;
import androidx.test.espresso.action.Press;
import androidx.test.espresso.action.Swipe;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.ganimede.launcher.core.Blur;

import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Issue 200, Specifica approvata 1-7: the blur controls of Customize with no part picked ("More for Whole screen"), and the
 * wallpaper's blur on the Home's and Settings' own SurfaceFlinger layers (never the pixels).
 * Issue 284 (option B): that blur is the window's own background blur (Window.setBackgroundBlurRadius on a translucent
 * theme), observed as blurRegions on the activity window's layer; FLAG_BLUR_BEHIND,
 * the window manager's blur that comes late and drops on each return, is never set. Prefs: "blur_home" (%, default 0),
 * "blur_on" (default off), "blur" (%, default 50); 100 % is 150 px. Ids (res/values/ids.xml, on the real slider rows):
 * blur_home_control, blur_control; the switch is SettingsKit.toggle's settings_toggle tagged "blur_on".
 * Motion's pop-ups blur through Window.setBackgroundBlurRadius, which has no public getter: their radius is Blur.popup's
 * (core BlurTest), checked on an emulator that draws blurs. Android 12 (API 31) only: below it the controls are absent
 * (Specifica 5). Specifica 9, 10: while a finger holds a blur slider, on its bar or on its − or +, the sheet stays the real
 * one (same panel drawn whole, its colour made opaque so nothing under it reads through, grip, corners), anchored at the
 * bottom, with only that slider: the title and the other rows are GONE, so the sheet gets shorter with a short transition
 * and the preview above shows; scrolled, the held row stays by the finger. The hold lasts while any finger holds one (two
 * fingers: until the last lifts); lifted, the sheet is back as it was, its colour and scroll too. Read from the views
 * (visibility, Drawable, bounds, scroll); the grip by its id menu_sheet_grip. The veil and blur the sheet adds meanwhile,
 * and their fade, are Blur.veil's (core BlurTest). Issue 203, Specifica 1-3: the controls work only while the system draws
 * window blurs (WindowManager.isCrossWindowBlurEnabled()); else they stay greyed and off, the switch's summary saying
 * why (Blur.reason, core BlurTest; TalkBack reads it on the row), and come back on by themselves when the system draws blurs again.
 */
@RunWith(AndroidJUnit4.class)
public final class BlurSettingsFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private ActivityScenario<Activity> settings, home;
    private String blursSetting; // what disable_window_blurs held before a test turned blurs off: put back after it

    @After public void close() {
        if (blursSetting != null) Shell.restoreSetting("global", "disable_window_blurs", blursSetting);
        if (settings != null) WidgetPanelKit.destroyForRelaunch(settings);
        if (home != null) WidgetPanelKit.destroyForRelaunch(home);
    }

    /** Customize, the Whole screen tab, and its "More" sheet, where the wallpaper's and the whole screen's options are. */
    private void openScreenSheet() {
        settings = SettingsPress.openCustomize();
        onView(withId(R.id.settings_brick_screen)).perform(click());
        SettingsPress.openMore();
    }

    private static Window window(ActivityScenario<Activity> scenario) {
        Window[] w = new Window[1];
        scenario.onActivity(a -> w[0] = a.getWindow());
        return w[0];
    }

    /** The "Blur" switch's summary in the sheet: why the system draws no blurs, while it draws none; else null. */
    private static TextView reason(View sheet) {
        View enable = sheet.findViewWithTag("blur_on");
        return enable == null ? null : enable.findViewById(R.id.settings_summary);
    }

    /** Whether the system draws window blurs now: the blur controls work only then (issue 203, Specifica 1). */
    private static boolean drawn() {
        return Build.VERSION.SDK_INT >= 31 && InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getSystemService(WindowManager.class).isCrossWindowBlurEnabled();
    }

    /** Whether the window manager blurs behind {@code w} (FLAG_BLUR_BEHIND): the way issue 284 drops. */
    private static boolean behind(Window w) {
        return (w.getAttributes().flags & WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0;
    }

    private static <T> T onMain(java.util.function.Supplier<T> read) {
        Object[] r = new Object[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> r[0] = read.get());
        @SuppressWarnings("unchecked") T t = (T) r[0];
        return t;
    }

    /**
     * AOSP LayerSnapshot.cpp (android14-qpr3-release:253,295-304; android15-release:249-252,294-303):
     * Layer [id] name, then visible reason=...blurRegions.size().
     * SurfaceFlinger.cpp (android16-release:6212) adds "(bottom to top)" to the Composition list heading.
     * SurfaceFlinger.cpp (android12-release:5059-5067) and LayerFECompositionState.cpp (:81-92): * Layer pointer (name),
     * then blurRegions { {radius=Nu, ... }. Only the Composition list/layers section describes the composed windows.
     */
    private static List<BlurLayer> blurLayers(String dump, String title) {
        List<BlurLayer> layers = new ArrayList<>();
        java.util.regex.Matcher composition = Pattern.compile("(?ms)^Composition (?:list(?: \\(bottom to top\\))?|layers)\\r?\\n(.*?)"
                + "(?=^(?:Input list|Offscreen Layers|Displays \\(|Layer Hierarchy)|\\z)").matcher(dump);
        if (!composition.find()) return layers;
        Pattern name = Pattern.compile(Pattern.quote(title) + "(?:#\\d+)?(?:\\s*\\(BLAST\\)(?:#\\d+)?)?");
        Pattern header = Pattern.compile("^[ \\t]*(?:Layer \\[(\\d+)\\] ([^\\r\\n]+)|\\* Layer (\\S+) \\(([^\\r\\n]+)\\))\\r?\\n");
        for (String block : composition.group(1).split("(?m)(?=^[ \\t]*(?:Layer \\[|\\* Layer ))")) {
            java.util.regex.Matcher h = header.matcher(block);
            if (!h.find() || !name.matcher(h.group(1) != null ? h.group(2) : h.group(4)).matches()) continue;
            if (h.group(1) != null) {
                java.util.regex.Matcher visible = Pattern.compile("(?m)^[ \\t]+visible reason=([^\\r\\n]*)").matcher(block);
                if (!visible.find()) continue;
                java.util.regex.Matcher count = Pattern.compile("\\bblurRegions\\.size\\(\\)=(\\d+)").matcher(visible.group(1));
                layers.add(new BlurLayer("Layer[" + h.group(1) + "]", count.find() ? Integer.parseInt(count.group(1)) : 0, List.of()));
            } else {
                List<Integer> radii = new ArrayList<>();
                java.util.regex.Matcher regions = Pattern.compile("(?s)\\bblurRegions \\{(.*?)\\n[ \\t]*\\}").matcher(block);
                if (regions.find()) {
                    java.util.regex.Matcher radius = Pattern.compile("\\{radius=(\\d+)u\\b").matcher(regions.group(1));
                    while (radius.find()) radii.add(Integer.parseInt(radius.group(1)));
                    assertFalse("unreadable legacy blurRegions: " + block, radii.isEmpty());
                }
                layers.add(new BlurLayer("Layer@" + h.group(3), (int) radii.stream().filter(r -> r > 0).count(), radii));
            }
        }
        return layers;
    }

    private record BlurLayer(String id, int regions, List<Integer> radii) {
        boolean matches(int px) {
            return (regions > 0) == (px > 0) && radii.stream().allMatch(r -> r == px);
        }
    }

    /** A positive observation pins the window's layer; losing that layer must never pass an off check. */
    private static final class SurfaceBlur {
        private final ActivityScenario<Activity> scenario;
        private final Window w;
        private final String title;
        private String layer;

        SurfaceBlur(ActivityScenario<Activity> scenario) {
            this.scenario = scenario;
            w = window(scenario);
            title = onMain(() -> w.getAttributes().getTitle().toString());
            assertTrue("the activity window title contains its package/component: " + title, title.startsWith(GanimedeRule.PKG + "/"));
        }

        // Core BlurTest verifies percent-to-radius values; the new compositor exposes only blur-region presence.
        void awaitRadius(String what, View any, int px) {
            assertTrue(what + ": prove blur present before checking it is absent", layer != null || px > 0);
            assertTrue(what + ": the activity's theme must be translucent", translucent(scenario));
            BlurLayer[] observed = new BlurLayer[1];
            ViewConditionIdlingResource.await(what + " (own blur " + (px > 0 ? "present" : "absent") + ", " + title + ")", any, v -> {
                if (behind(w)) return true;
                // Shell.run reads UiAutomation.executeShellCommand's descriptor to EOF and closes it.
                for (BlurLayer at : blurLayers(Shell.run("dumpsys SurfaceFlinger"), title)) {
                    if ((layer == null || layer.equals(at.id)) && at.matches(px)) {
                        observed[0] = at;
                        return true;
                    }
                }
                // SurfaceFlinger can latch after pre-draw; keep draw callbacks flowing until its state agrees.
                v.postInvalidateOnAnimation();
                return false;
            });
            assertFalse(what + ": FLAG_BLUR_BEHIND must be absent", onMain(() -> behind(w)));
            assertTrue(what + ": the activity's own layer must exist", observed[0] != null);
            layer = observed[0].id;
            for (int radius : observed[0].radii) assertEquals(what + ": legacy BlurRegion radius", px, radius);
        }
    }

    /** Whether the activity's theme is translucent: Android draws a window's own background blur only then. */
    private static boolean translucent(ActivityScenario<Activity> scenario) {
        boolean[] on = new boolean[1];
        scenario.onActivity(a -> {
            android.content.res.TypedArray t = a.getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowIsTranslucent});
            on[0] = t.getBoolean(0, false);
            t.recycle();
        });
        return on[0];
    }

    /** Dump fixtures follow the AOSP printers above; input entries and other windows must never satisfy a blur check. */
    @Test public void surfaceFlingerBlurIsScopedToTheActivityCompositionLayer() {
        String title = "org.ganimede.launcher/org.ganimede.launcher.SettingsActivity";
        String modern = "Composition list\nLayerStack=0\n"
                + "  Layer [10] " + title + "#10\n    visible reason= color{1,1,1,1}\n"
                + "  Layer [11] " + title + "#10(BLAST)#11\n    visible reason= buffer=1 blurRegions.size()=1\n"
                + "  Layer [12] " + title + "Extra#12\n    visible reason= blurRegions.size()=3\n"
                + "  Layer [13] SurfaceView[" + title + "]#13\n    visible reason= blurRegions.size()=1\n"
                + "  Layer [14] Dim Layer for - Task=1\n    visible reason= backgroundBlurRadius=150\n"
                + "Input list\n  Layer [11] " + title + "#10(BLAST)#11\n    visible reason= blurRegions.size()=7\n";
        List<BlurLayer> layers = blurLayers(modern, title);
        assertEquals("only the activity's own composition layers", 2, layers.size());
        assertTrue("the unblurred parent still exists", layers.get(0).matches(0));
        assertTrue("the window's buffer layer is blurred", layers.get(1).matches(30));
        assertTrue("API 36's heading", blurLayers(modern.replace("Composition list", "Composition list (bottom to top)"), title).get(1).matches(30));
        BlurLayer off = blurLayers(modern.replace(" buffer=1 blurRegions.size()=1", " buffer=2"), title).get(1);
        assertEquals("off keeps the same layer identity", layers.get(1).id, off.id);
        assertTrue("off means an existing layer without blur regions, despite the input entry", off.matches(0));
        assertFalse("off cannot pass an on check", off.matches(30));
        assertTrue("a missing activity is not an unblurred layer", blurLayers(modern, title + "Missing").isEmpty());
        assertTrue("an invisible layer cannot pass", blurLayers("Composition list\n  Layer [11] " + title
                + "#11\n    invisible reason= hidden by parent\nInput list\n", title).isEmpty());

        String legacy = "Composition layers\n* Layer 0x10 (" + title + "#10)\n"
                + "      alpha=1 backgroundBlurRadius=0\n"
                + "      blurRegions {\n           {radius=30u, cornerRadii=[0, 0, 0, 0], alpha=1, rect=[0, 0, 100, 100]\n      }\n"
                + "* Layer 0x11 (org.ganimede.launcher.Popup#11)\n"
                + "      blurRegions {\n           {radius=150u, alpha=1, rect=[0, 0, 100, 100]\n      }\n"
                + "Displays (1 entries)\n";
        layers = blurLayers(legacy, title);
        assertEquals("legacy also excludes other windows", 1, layers.size());
        assertTrue("legacy exposes the exact radius", layers.get(0).matches(30));
        assertFalse("the wrong legacy radius fails", layers.get(0).matches(60));
        off = blurLayers(legacy.replace("radius=30u", "radius=0u"), title).get(0);
        assertEquals("legacy off keeps the same layer", layers.get(0).id, off.id);
        assertTrue("a zero-radius legacy region draws no blur", off.matches(0));
        assertFalse("blur-behind is not an own BlurRegion", blurLayers(legacy.replace("blurRegions", "otherRegions")
                .replace("backgroundBlurRadius=0", "backgroundBlurRadius=150"), title).get(0).matches(30));
    }

    /** Specifica 1, 2: the wallpaper's slider and the blur switch are in the sheet; the strength slider only with the switch on. */
    @Test public void theBlurControlsAreInTheWholeScreenSheet() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().commit();
        openScreenSheet();
        onView(allOf(withId(R.id.blur_home_control), isDescendantOfA(withId(R.id.menu_sheet)))).perform(scrollTo()).check(matches(isDisplayed()));
        onView(allOf(SettingsPress.toggle("blur_on"), isDescendantOfA(withId(R.id.menu_sheet)))).perform(scrollTo()).check(matches(isDisplayed()));
        onView(withId(R.id.blur_control)).check((view, missing) ->
                assertTrue("with blur_on off the strength slider is not there", missing != null || !view.isShown()));
        onView(SettingsPress.toggle("blur_on")).perform(scrollTo(), click());
        assertTrue("the switch turned blur_on on", ganimede.prefs().getBoolean("blur_on", false));
        onView(allOf(withId(R.id.blur_control), isDescendantOfA(withId(R.id.menu_sheet)))).perform(scrollTo());
        SettingsPress.awaitReady(withId(R.id.blur_control));
        onView(withId(R.id.blur_control)).check(matches(isDisplayed()));
    }

    /**
     * Specifica 4, 6: Settings' own layer stays blurred when blur_home changes above 0 %, and loses its blur at 0 %.
     * Issue 284: through the window's own background, as the Home's (Settings shows the wallpaper the same way).
     */
    @Test public void theWallpaperSliderMovesTheSettingsWindowRadius() {
        assumeTrue("the blur behind a window is Android 12's (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 100).commit();
        openScreenSheet();
        SurfaceBlur blur = new SurfaceBlur(settings);
        View sheet = WidgetPanelKit.capture(R.id.menu_sheet);
        blur.awaitRadius("blur_home 100 %: Settings' own layer is blurred", sheet, 150);
        SettingsPress.step(R.id.blur_home_control, false, 1);
        int percent = ganimede.prefs().getInt("blur_home", 100);
        assertTrue("one step down saved a positive, lower blur_home, got " + percent, percent > 0 && percent < 100);
        blur.awaitRadius("blur_home " + percent + " %: the slider keeps Settings' own layer blurred", sheet, percent * 150 / 100);
        onView(SettingsPress.control(R.id.blur_home_control, R.id.settings_slider)).perform(scrollTo());
        SettingsPress.awaitReady(SettingsPress.control(R.id.blur_home_control, R.id.settings_slider));
        onView(SettingsPress.control(R.id.blur_home_control, R.id.settings_slider)).perform(
                new GeneralSwipeAction(Swipe.SLOW, GeneralLocation.CENTER, GeneralLocation.CENTER_LEFT, Press.FINGER));
        assertEquals("the slider reached blur_home 0 %", 0, ganimede.prefs().getInt("blur_home", -1));
        blur.awaitRadius("blur_home 0 %: the same Settings layer has no blur regions", sheet, 0);
    }

    /**
     * Specifica 2, 6: the Home has blur_home's radius; the app list, with blur_on, has blur's. Issue 284: through the Home
     * window's own background, its theme translucent, never FLAG_BLUR_BEHIND.
     */
    @Test public void theHomeHasTheWallpaperBlurAndTheListTheBlurStrength() {
        assumeTrue("the blur behind a window is Android 12's (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 20).putBoolean("blur_on", true).putInt("blur", 60).commit();
        home = WidgetPanelKit.launchHome();
        SurfaceBlur blur = new SurfaceBlur(home);
        View screen = WidgetPanelKit.capture(R.id.home_screen), pane = WidgetPanelKit.capture(R.id.app_list_screen);
        blur.awaitRadius("Home: blur_home 20 % blurs its own layer", screen, 30);
        onView(withId(R.id.home_screen)).perform(swipeUp());
        ViewConditionIdlingResource.await("app list open", pane, View::isShown);
        blur.awaitRadius("app list with blur_on: blur 60 % blurs its own layer", pane, 90);
    }

    /** Specifica 6: with blur_on off the app list keeps the Home's blur_home radius, not blur's. */
    @Test public void withBlurOffTheListKeepsTheWallpaperBlur() {
        assumeTrue("the blur behind a window is Android 12's (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 20).putBoolean("blur_on", false).putInt("blur", 60).commit();
        home = WidgetPanelKit.launchHome();
        SurfaceBlur blur = new SurfaceBlur(home);
        View pane = WidgetPanelKit.capture(R.id.app_list_screen);
        onView(withId(R.id.home_screen)).perform(swipeUp());
        ViewConditionIdlingResource.await("app list open", pane, View::isShown);
        blur.awaitRadius("app list with blur_on off: blur_home 20 % still blurs its own layer", pane, 30);
    }

    /** Specifica 5: below Android 12 there is no blur to set, so neither control is offered. */
    @Test public void belowAndroid12TheBlurControlsAreAbsent() {
        assumeTrue("the controls are hidden below Android 12 (API 31)", Build.VERSION.SDK_INT < 31);
        ganimede.seed().commit();
        openScreenSheet();
        onView(withId(R.id.blur_home_control)).check(doesNotExist());
        onView(SettingsPress.toggle("blur_on")).check(doesNotExist());
        onView(withId(R.id.blur_control)).check(doesNotExist());
    }

    /**
     * Issue 203, Specifica 1-3: with window blurs turned off in Developer options (disable_window_blurs = 1, put back after),
     * the three controls stay in the sheet, greyed and off down to their bars and switch, the switch's summary naming
     * Developer options (battery saver first, if on), read by TalkBack on the row; a tap changes nothing, the saved values
     * stay. Its own layer proves blur present, absent, present; back on, the controls recover by themselves, the line gone.
     */
    @Test public void blursTurnedOffBySystemGreyTheControlsUnderTheReason() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 40).putBoolean("blur_on", true).putInt("blur", 70).commit();
        openScreenSheet();
        SurfaceBlur blur = new SurfaceBlur(settings);
        View sheet = WidgetPanelKit.capture(R.id.menu_sheet);
        blur.awaitRadius("before system blurs off: Settings' own layer is blurred", sheet, 60);
        blursSetting = Shell.putSetting("global", "disable_window_blurs", "1");
        android.content.Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String why = T.t(app, Blur.reason(app.getSystemService(PowerManager.class).isPowerSaveMode(), true));
        ViewConditionIdlingResource.await("the blur controls greyed under the reason", sheet, v -> {
            TextView line = reason(v);
            return line != null && why.contentEquals(line.getText()) && !v.findViewById(R.id.blur_home_control).isEnabled();
        });
        onView(allOf(withId(R.id.settings_summary), isDescendantOfA(SettingsPress.toggle("blur_on")))).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), withText(why))));
        onView(SettingsPress.toggle("blur_on")).check(matches(withContentDescription(containsString(why)))); // what TalkBack says
        for (Matcher<View> row : List.of(withId(R.id.blur_home_control), SettingsPress.toggle("blur_on"), withId(R.id.blur_control))) {
            onView(allOf(row, isDescendantOfA(withId(R.id.menu_sheet)))).perform(scrollTo()).check(matches(allOf(isDisplayed(), not(isEnabled()))))
                    .check((view, missing) -> assertTrue("a greyed row is drawn faded", view.getAlpha() < 1));
        }
        for (int id : new int[]{R.id.blur_home_control, R.id.blur_control})
            onView(allOf(withId(R.id.settings_slider), isDescendantOfA(withId(id)))).check(matches(not(isEnabled())));
        onView(SettingsPress.toggle("blur_on")).perform(click());
        SharedPreferences p = ganimede.prefs();
        assertEquals("a tap on the greyed switch leaves blur_on on", true, p.getBoolean("blur_on", false));
        assertEquals("blur_home kept", 40, p.getInt("blur_home", 0));
        assertEquals("blur kept", 70, p.getInt("blur", 0));
        blur.awaitRadius("blurs off: the same Settings layer has no blur regions", sheet, 0);
        Shell.restoreSetting("global", "disable_window_blurs", blursSetting);
        blursSetting = null;
        ViewConditionIdlingResource.await("the blur controls as the system allows again", sheet,
                v -> v.findViewById(R.id.blur_home_control).isEnabled() && reason(v) == null);
        onView(allOf(withId(R.id.blur_home_control), isDescendantOfA(withId(R.id.menu_sheet)))).perform(scrollTo())
                .check(matches(isEnabled()));
        assertEquals("blur_home kept after the system's switch", 40, ganimede.prefs().getInt("blur_home", 0));
        blur.awaitRadius("blurs back: the same Settings layer is blurred again, by itself", sheet, 60);
    }

    /** Specifica 9, 10: while the finger holds "Blur the wallpaper" only that slider shows on the sheet; lifted, the sheet is back. */
    @Test public void holdingTheWallpaperSliderLeavesOnlyItOnTheSheet() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().commit();
        openScreenSheet();
        holdThenLift(R.id.blur_home_control, R.id.settings_slider, true);
    }

    /** Specifica 9, 10: while the finger holds "Blur strength" only that slider shows on the sheet; lifted, the sheet is back. */
    @Test public void holdingTheStrengthSliderLeavesOnlyItOnTheSheet() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putBoolean("blur_on", true).commit();
        openScreenSheet();
        holdThenLift(R.id.blur_control, R.id.settings_slider, true);
    }

    /** Specifica 10: holding − of "Blur the wallpaper" (it repeats) leaves only its row on the sheet, as dragging does. */
    @Test public void holdingTheWallpaperSlidersMinusLeavesOnlyItOnTheSheet() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 50).commit();
        openScreenSheet();
        holdThenLift(R.id.blur_home_control, R.id.settings_slider_less, false);
    }

    /** Specifica 10: holding + of "Blur strength" (it repeats) leaves only its row on the sheet, as dragging does. */
    @Test public void holdingTheStrengthSlidersPlusLeavesOnlyItOnTheSheet() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putBoolean("blur_on", true).commit();
        openScreenSheet();
        holdThenLift(R.id.blur_control, R.id.settings_slider_more, false);
    }

    /**
     * Specifica 9, 10, one finger on "Blur the wallpaper"'s bar and another on "Blur strength"'s +: the sheet stays reduced
     * while either holds, and comes back exactly as it was only when both have lifted.
     */
    @Test public void theSheetStaysReducedUntilTheLastFingerOnAnotherSliderLifts() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 50).putBoolean("blur_on", true).putInt("blur", 0).commit();
        openScreenSheet();
        twoFingers(R.id.blur_home_control, R.id.blur_control, R.id.settings_slider_more, "blur", true);
    }

    /** Specifica 9, 10, one finger on "Blur the wallpaper"'s bar and another on its own −: the same, on one row. */
    @Test public void theSheetStaysReducedUntilTheLastFingerOnTheSameSliderLifts() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        ganimede.seed().putInt("blur_home", 50).commit();
        openScreenSheet();
        twoFingers(R.id.blur_home_control, R.id.blur_home_control, R.id.settings_slider_less, "blur_home", false);
    }

    /**
     * Specifica 10: the sheet gets shorter, and taller again, with a short transition, not in one jump. With the animators
     * running ten times slower (CI turns them off; this test turns them on and back), so that even a slow emulator draws frames
     * inside the transition, the top of the sheet on screen is read at every frame while the slider is held and lifted: it
     * passes through places between the full sheet's and the reduced one's, on the way down and on the way back up. The finger
     * lifts only once the shrink is over (the views from the sheet up to its window as tall as they measure), so the reduced
     * top is read from the end layout, whatever the frame rate; the way down is every frame before then, the way up every
     * frame after (Sheet.awaitBack waits for the sheet back in place). The first pre-draw after each change sees the end layout
     * before the transition puts back its start (e.g. tops [136, 1921, 136, 139, …]), so the end top itself is not counted as
     * a place between. The length (about 150 ms) is a time, seen on the emulator; the veil's fade is Blur.veil's hold (core
     * BlurTest).
     */
    @Test public void theSheetShrinksAndGrowsBackOverFrames() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        ganimede.seed().commit();
        slowAnimators(() -> {
            View box = WidgetPanelKit.capture(R.id.menu_sheet);
            Rect shown = new Rect();
            AnimatorKit.Frames tops = new AnimatorKit.Frames(box, () -> {
                box.getGlobalVisibleRect(shown);
                return shown.top;
            });
            int[] held = new int[2]; // frames seen until the shrink was over, and the sheet's top then
            try {
                holdThenLift(R.id.blur_home_control, R.id.settings_slider, true, ui -> {
                    ViewConditionIdlingResource.await(ui, "the sheet's transition over: the views from the sheet up to its "
                            + "window as tall as they measure", box, b -> settled(b, b.getRootView()));
                    held[0] = tops.values.size();
                    box.getGlobalVisibleRect(shown);
                    held[1] = shown.top;
                });
            } finally {
                tops.stop();
            }
            List<Integer> t = tops.values;
            int full = t.get(0), low = held[1];
            assertTrue("held, the sheet's top goes down: tops " + t, low > full);
            assertTrue("it gets shorter over frames, not in one jump: tops " + t, between(t.subList(0, held[0]), full, low));
            assertTrue("it grows back over frames, not in one jump: tops " + t, between(t.subList(held[0], t.size()), full, low));
        });
    }

    /**
     * Specifica 10, quinto giro punti 3 and 4, the sheet scrolled to its last row, "Blur strength", before the hold: on every
     * frame from the finger down to the end of the shrink (the views from the row up to the scroll box as tall as they
     * measure) the held row's top stays between where the finger took it and its place on the reduced sheet, never further
     * (the scroll does not jump to 0 under it while the sheet animates). Lifted, the end state only: once the transition is
     * over the sheet is scrolled as before (Sheet.awaitBack). The animators run, ten times slower, as in
     * theSheetShrinksAndGrowsBackOverFrames.
     */
    @Test public void onAScrolledSheetTheHeldRowStaysByTheFingerAndTheScrollComesBack() {
        assumeTrue("the blur controls are offered from Android 12 (API 31)", Build.VERSION.SDK_INT >= 31);
        ganimede.fontScale(2f); // issue 238: without Temi and Cartelle the Whole screen sheet fits; at the largest font it scrolls again
        ganimede.seed().putBoolean("blur_on", true).commit();
        slowAnimators(() -> {
            Matcher<View> bar = SettingsPress.control(R.id.blur_control, R.id.settings_slider);
            onView(bar).perform(scrollTo());
            SettingsPress.awaitReady(bar);
            View row = WidgetPanelKit.capture(allOf(withId(R.id.blur_control), isDescendantOfA(withId(R.id.menu_sheet))));
            int[] scroll = new int[1];
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> scroll[0] = ((View) ancestor(row, R.id.menu_sheet).getParent()).getScrollY());
            assertTrue("fixture: the sheet is scrolled to reach its last row, Blur strength (scrollY " + scroll[0] + ")", scroll[0] > 0);
            AnimatorKit.Frames tops = new AnimatorKit.Frames(row, () -> screenTop(row));
            int[] held = new int[2]; // frames seen until the sheet was reduced and settled, and the row's top then
            try {
                holdThenLift(R.id.blur_control, R.id.settings_slider, true, ui -> {
                    View pull = (View) ancestor(row, R.id.menu_sheet).getParent();
                    ViewConditionIdlingResource.await(ui, "the sheet's transition over: the views from the held row up to the "
                            + "sheet's scroll box as tall as they measure", pull, p -> settled(row, p));
                    held[0] = tops.values.size();
                    held[1] = screenTop(row);
                });
            } finally {
                tops.stop();
            }
            List<Integer> t = tops.values.subList(0, held[0]);
            int from = t.get(0), lo = Math.min(from, held[1]) - ROUNDING, hi = Math.max(from, held[1]) + ROUNDING;
            for (int top : t)
                assertTrue("held on the scrolled sheet, the row's top stays between where the finger took it (" + from
                        + ") and its place on the reduced sheet (" + held[1] + "), on every frame: tops " + t, top >= lo && top <= hi);
        });
    }

    /** ChangeBounds is over on the way from {@code from} up to its ancestor {@code to}: each view as tall as it measures. */
    private static boolean settled(View from, View to) {
        for (View at = from; at.getHeight() == at.getMeasuredHeight(); at = (View) at.getParent()) if (at == to) return true;
        return false;
    }

    /** px: the row's top on screen sums the animated tops of the views it sits in, each rounded to a pixel. */
    private static final int ROUNDING = 2;

    private static int screenTop(View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return at[1];
    }

    /** Opens the sheet and runs {@code check} with the animators ten times slower (AnimatorKit.slow: the sheet's window first). */
    private void slowAnimators(Runnable check) {
        assertTrue("the CI emulator draws no window blurs: the blur controls are greyed (issue 203)", drawn());
        openScreenSheet();
        AnimatorKit.slow(check);
    }

    private static boolean between(List<Integer> tops, int full, int low) {
        for (int top : tops) if (top > full && top < low) return true;
        return false;
    }

    /**
     * Puts a finger on {@code control} of the slider row {@code row} and keeps it down: on the bar ({@code drag}) it moves
     * sideways past the touch slop (a bar inside a scroll box starts tracking only then); − and + are held still (they repeat).
     * Meanwhile the sheet is reduced to that row (Sheet.await), and {@code whileHeld} runs then, before the finger lifts;
     * lifted, it is as it was (Sheet.awaitBack). One gesture in one action, so the finger is always lifted, even on a failure.
     */
    private static void holdThenLift(int row, int control, boolean drag) {
        holdThenLift(row, control, drag, ui -> {});
    }

    private static void holdThenLift(int row, int control, boolean drag, Consumer<UiController> whileHeld) {
        Matcher<View> target = SettingsPress.control(row, control);
        onView(target).perform(scrollTo());
        SettingsPress.awaitReady(target);
        onView(target).perform(new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isDisplayed(); }
            @Override public String getDescription() { return "finger held on a blur slider's control, then lifted"; }
            @Override public void perform(UiController ui, View view) {
                View held = ancestor(view, row);
                Sheet rest = new Sheet(ancestor(view, R.id.menu_sheet), held);
                float[] from = GeneralLocation.CENTER.calculateCoordinates(view), to = from;
                MotionEvent down = MotionEvents.sendDown(ui, from, Press.FINGER.describePrecision()).down;
                try {
                    if (drag) {
                        int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                        for (int i = 1; i <= 4; i++) {
                            to = new float[]{from[0] + slop * i, from[1]};
                            assertTrue("Espresso injected MOVE", MotionEvents.sendMovement(ui, down, to));
                            ui.loopMainThreadUntilIdle();
                        }
                    }
                    rest.await(ui, "while the finger holds the blur slider", List.of(held), List.of());
                    whileHeld.accept(ui);
                } finally {
                    MotionEvents.sendUp(ui, down, to);
                    down.recycle();
                }
                rest.awaitBack(ui, "the finger lifted");
            }
        });
    }

    /**
     * Two fingers on the sheet, as a hand does: A on the bar of {@code rowA}, B on {@code controlB} (− or +, it repeats)
     * of {@code rowB}. A goes down, then B (both rows are on screen, so both are touched before the sheet changes), then A
     * moves sideways past the touch slop and the bar starts tracking. Once B repeats ({@code key} moves {@code up} or down
     * from where A left it, or sits at that end of 0..100) both hold: the sheet is reduced, with the held rows only. A lifts
     * first: the sheet stays reduced and B's row shows. B lifts: the sheet is exactly as it was. Raw touch-screen events,
     * one per finger change, through Espresso's UiController; every finger is lifted, even on a failure.
     */
    private void twoFingers(int rowA, int rowB, int controlB, String key, boolean up) {
        Matcher<View> bar = SettingsPress.control(rowA, R.id.settings_slider), button = SettingsPress.control(rowB, controlB);
        onView(button).perform(scrollTo());
        SettingsPress.awaitReady(button);
        onView(bar).check(matches(isCompletelyDisplayed()));
        onView(button).check(matches(isCompletelyDisplayed()));
        SharedPreferences prefs = ganimede.prefs();
        onView(withId(R.id.menu_sheet)).perform(new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isDisplayed(); }
            @Override public String getDescription() { return "finger A on a blur bar, finger B on a − or +, A lifted first, then B"; }
            @Override public void perform(UiController ui, View box) {
                View heldA = box.findViewById(rowA), heldB = box.findViewById(rowB);
                Sheet rest = heldA == heldB ? new Sheet(box, heldA) : new Sheet(box, heldA, heldB);
                float[] from = GeneralLocation.CENTER.calculateCoordinates(heldA.findViewById(R.id.settings_slider)), a = from,
                        b = GeneralLocation.CENTER.calculateCoordinates(heldB.findViewById(controlB));
                int[] both = {0, 1};
                long down = SystemClock.uptimeMillis();
                boolean aDown = false, bDown = false;
                try {
                    touch(ui, down, MotionEvent.ACTION_DOWN, new int[]{0}, a);
                    aDown = true;
                    touch(ui, down, pointer(MotionEvent.ACTION_POINTER_DOWN, 1), both, a, b);
                    bDown = true;
                    int slop = ViewConfiguration.get(box.getContext()).getScaledTouchSlop();
                    for (int i = 1; i <= 4; i++) {
                        a = new float[]{from[0] + slop * i, from[1]};
                        touch(ui, down, MotionEvent.ACTION_MOVE, both, a, b);
                        ui.loopMainThreadUntilIdle();
                    }
                    int moved = prefs.getInt(key, -1), end = up ? 100 : 0;
                    ViewConditionIdlingResource.await(ui, "B repeats on its " + (up ? "+" : "−") + " (" + key + " from " + moved
                            + " towards " + end + ") while A holds the bar", box, v -> {
                        int now = prefs.getInt(key, -1);
                        return now == end || (up ? now > moved : now < moved);
                    });
                    rest.await(ui, "both fingers hold", heldA == heldB ? List.of(heldA) : List.of(), List.of(heldA, heldB));
                    touch(ui, down, pointer(MotionEvent.ACTION_POINTER_UP, 0), both, a, b);
                    aDown = false;
                    rest.await(ui, "A lifted while B still holds", List.of(heldB), List.of(heldA));
                    touch(ui, down, MotionEvent.ACTION_UP, new int[]{1}, b);
                    bDown = false;
                } finally {
                    if (aDown && bDown) touch(ui, down, pointer(MotionEvent.ACTION_POINTER_UP, 0), both, a, b);
                    if (aDown && !bDown) touch(ui, down, MotionEvent.ACTION_UP, new int[]{0}, a);
                    if (bDown) touch(ui, down, MotionEvent.ACTION_UP, new int[]{1}, b);
                }
                rest.awaitBack(ui, "both fingers lifted");
            }
        });
    }

    /** One touch-screen event, built as Espresso's MotionEvents builds a one-finger one: finger {@code ids[i]} at {@code at[i]} (screen). */
    private static void touch(UiController ui, long down, int action, int[] ids, float[]... at) {
        MotionEvent.PointerProperties[] fingers = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] where = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            fingers[i] = new MotionEvent.PointerProperties();
            fingers[i].id = ids[i];
            fingers[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            where[i] = new MotionEvent.PointerCoords();
            where[i].x = at[i][0];
            where[i].y = at[i][1];
            where[i].pressure = 1;
            where[i].size = 1;
        }
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, ids.length, fingers, where, 0, 0, 1, 1, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            assertTrue("Espresso injected " + MotionEvent.actionToString(action), ui.injectMotionEvent(e));
        } catch (InjectEventSecurityException denied) {
            throw new AssertionError("Espresso could not inject " + MotionEvent.actionToString(action), denied);
        } finally {
            e.recycle();
        }
    }

    /** {@code action} (ACTION_POINTER_DOWN or ACTION_POINTER_UP) for the finger at {@code index} in the event. */
    private static int pointer(int action, int index) {
        return action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
    }

    /**
     * The "More" sheet at rest, read from its views: the views on the way from the box down to the held slider rows (grip,
     * title, the body's other rows) with their visibility, the panel's Drawable, alpha, colour and corners, the rows' own
     * backgrounds, the part of the box on screen and the scroll of the sheet's scroll box (the box's parent).
     */
    private static final class Sheet {
        final View box, title, grip;
        final List<View> rows, views = new ArrayList<>();
        final int[] visibility;
        final Drawable[] backgrounds;
        final Drawable panel;
        final int panelAlpha, color, scroll;
        final float[] corners;
        final Rect shown = new Rect();

        Sheet(View box, View... rows) {
            this.box = box;
            this.rows = List.of(rows);
            title = box.findViewById(R.id.menu_sheet_title);
            grip = box.findViewById(R.id.menu_sheet_grip);
            for (View row : rows)
                for (View at = row; at != box; at = (View) at.getParent()) {
                    ViewGroup parent = (ViewGroup) at.getParent();
                    for (int i = 0; i < parent.getChildCount(); i++) {
                        View v = parent.getChildAt(i);
                        if (!holds(v) && !views.contains(v)) views.add(v);
                    }
                }
            visibility = new int[views.size()];
            for (int i = 0; i < views.size(); i++) visibility[i] = views.get(i).getVisibility();
            backgrounds = new Drawable[rows.length];
            for (int i = 0; i < rows.length; i++) backgrounds[i] = rows[i].getBackground();
            panel = box.getBackground();
            panelAlpha = panel == null ? -1 : panel.getAlpha();
            assertTrue("the sheet is on screen", box.getGlobalVisibleRect(shown));
            assertTrue("at rest the sheet shows its title", title != null && title.isShown());
            assertTrue("at rest the sheet shows its grip", grip != null && grip.isShown());
            assertTrue("at rest the sheet's panel is a colour drawn whole", panel instanceof GradientDrawable && panelAlpha == 255
                    && ((GradientDrawable) panel).getColor() != null);
            color = ((GradientDrawable) panel).getColor().getDefaultColor();
            corners = ((GradientDrawable) panel).getCornerRadii();
            scroll = ((View) box.getParent()).getScrollY();
            boolean others = false;
            for (View v : views) others |= v != title && v != grip && v.isShown();
            assertTrue("at rest the sheet shows rows besides the held ones", others);
            for (View row : rows) assertTrue("at rest the held row shows", row.isShown());
        }

        /** {@code v} is a held row or holds one. */
        private boolean holds(View v) {
            for (View row : rows) for (View at = row; at != box; at = (View) at.getParent()) if (at == v) return true;
            return false;
        }

        /** The panel's colour without its transparency: what the sheet is painted while held, so nothing under it reads through. */
        int opaque() { return color | 0xFF000000; }

        /** {@code d} is a panel of the colour {@code c}, drawn whole, with the rest panel's corners. */
        boolean panelOf(Drawable d, int c) {
            return d instanceof GradientDrawable g && g.getAlpha() == 255 && g.getColor() != null && g.getColor().getDefaultColor() == c
                    && Arrays.equals(g.getCornerRadii(), corners);
        }

        /**
         * Held: the sheet is the real one, its panel drawn whole with the same corners in the rest colour made opaque (quinto
         * giro, punto 2: the text of the page under it does not read through) and its grip shown, anchored at the bottom and
         * shorter, so the preview above shows; the title and every other row are GONE; each row of {@code shows} is fully
         * visible on the panel itself (its own background, no card), a row of {@code may} shows or is GONE, and one row shows.
         */
        void await(UiController ui, String when, List<View> shows, List<View> may) {
            ViewConditionIdlingResource.await(ui, when + ": the sheet keeps its panel, opaque (colour " + Integer.toHexString(opaque())
                    + " for " + Integer.toHexString(color) + " at rest, same corners), and grip, anchored at its bottom (" + shown.bottom
                    + ") and lower than its top of " + shown.top + "; its title and the other " + (views.size() - 2)
                    + " views of the sheet GONE, " + shows.size() + " held rows fully visible on the panel", box, b -> {
                if (!panelOf(b.getBackground(), opaque())) return false;
                if (!grip.isShown() || alpha(grip, null) != 1f || title.getVisibility() != View.GONE) return false;
                for (View v : views) if (v != grip && v.getVisibility() != View.GONE) return false;
                boolean any = false;
                for (int i = 0; i < rows.size(); i++) {
                    View row = rows.get(i);
                    boolean on = row.isShown() && alpha(row, null) == 1f;
                    if (shows.contains(row) && !on || !shows.contains(row) && !may.contains(row) && row.getVisibility() != View.GONE) return false;
                    if (on && row.getBackground() != backgrounds[i]) return false;
                    any |= on;
                }
                Rect now = new Rect();
                return any && b.getGlobalVisibleRect(now) && now.bottom == shown.bottom && now.top > shown.top;
            });
        }

        /**
         * Lifted: every view with its visibility of before, the panel as it was (the same Drawable, alpha and colour), the
         * sheet in the same place and size and scrolled as before.
         */
        void awaitBack(UiController ui, String when) {
            ViewConditionIdlingResource.await(ui, when + ", the sheet is back as it was: its panel at alpha " + panelAlpha + " in colour "
                    + Integer.toHexString(color) + ", the " + views.size() + " views of the sheet with their visibility of before, the "
                    + "held rows on their own background, on screen " + shown.toShortString() + ", scrolled to " + scroll, box, b -> {
                if (b.getBackground() != panel || !panelOf(panel, color) || !title.isShown() || !grip.isShown()
                        || ((View) b.getParent()).getScrollY() != scroll) return false;
                for (int i = 0; i < views.size(); i++) if (views.get(i).getVisibility() != visibility[i]) return false;
                for (int i = 0; i < rows.size(); i++) if (!rows.get(i).isShown() || rows.get(i).getBackground() != backgrounds[i]) return false;
                Rect now = new Rect();
                return b.getGlobalVisibleRect(now) && now.equals(shown);
            });
        }
    }

    /** The nearest ancestor of {@code v} (itself included) with {@code id}. */
    private static View ancestor(View v, int id) {
        View at = v;
        while (at.getId() != id) at = (View) at.getParent();
        return at;
    }

    /** {@code v}'s alpha as drawn: its own times its ancestors' up to {@code top} included (null: the whole window). */
    private static float alpha(View v, View top) {
        float a = 1f;
        for (View at = v; at != null; at = at == top || !(at.getParent() instanceof View p) ? null : p) a *= at.getAlpha();
        return a;
    }
}
