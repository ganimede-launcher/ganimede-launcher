package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.ganimede.launcher.core.Colors;
import org.ganimede.launcher.core.IconLook;
import org.ganimede.launcher.core.IconSet;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Issue 293 G3/G4: independent flows, real installed app, preferences and wizard rows. */
@RunWith(AndroidJUnit4.class)
public final class AppNamesAndWizardIconsFlow {
    private static final String APP = "org.ganimede.fixture/org.ganimede.fixture.Open";
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test public void aRenamedAppKeepsItsNameInHiddenApps() throws Exception {
        assertTrue(ganimede.seed().putString("rn:" + APP, "Chat").putStringSet("hidden", java.util.Set.of(APP)).commit());
        ganimede.openSettings();
        onView(withId(R.id.settings_hidden_apps)).perform(scrollTo(), click());
        onView(withId(R.id.settings_hidden_app)).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            assertTrue("the hidden app must be called Chat after it is renamed",
                    WidgetPanelKit.descendants(view, TextView.class).stream().anyMatch(t -> "Chat".contentEquals(t.getText())));
        });
    }

    @Test public void aRenamedAppKeepsItsNameInTheWizard() {
        assertTrue(ganimede.seed().putBoolean("onboarded", false).putString("fav", APP).putString("rn:" + APP, "Chat").commit());
        try (ActivityScenario<Activity> wizard = wizard()) {
            awaitIcon();
            onView(withId(R.id.wizard_fav_list)).check((view, missing) -> {
                if (missing != null) throw missing;
                View row = appRow(view);
                assertTrue("the wizard app must be called Chat after it is renamed",
                        WidgetPanelKit.descendants(row, TextView.class).stream().anyMatch(t -> "Chat".contentEquals(t.getText())));
            });
        }
    }

    @Test public void theFavouritesStepUsesThePickedBuiltinPackIcon() {
        assertTrue(ganimede.seed().putBoolean("onboarded", false).putString("fav", APP)
                .putString("icon_pack", IconSet.PACK).putString("icon:" + APP, IconSet.PACK + "|okay")
                .putString("icon_glyph", "line").putString("icon_container", "circle").commit());
        Bitmap expected = warmPickedIcon();
        try (ActivityScenario<Activity> wizard = wizard()) {
            awaitIcon();
            onView(withId(R.id.wizard_fav_list)).check(matches(isDisplayed())).check((view, missing) -> {
                if (missing != null) throw missing;
                ImageView icon = appIcon(view);
                assertTrue("the wizard must show the picked pack icon through Icons.apply, not the system icon",
                        icon.getDrawable() instanceof BitmapDrawable);
                assertSame("the wizard must reuse Icons.apply's cached bitmap for the picked pack icon", expected,
                        ((BitmapDrawable) icon.getDrawable()).getBitmap());
            });
        }
    }

    // Warm the actual renderer's cache before opening the list: the fix can hit it synchronously. This reference view is
    // never attached or inserted into the app; the assertion inspects the real wizard list, not pixels or a fake row.
    private Bitmap warmPickedIcon() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        IconPacks.load(context, IconSet.PACK);
        Apps.Item app = Apps.named(context).stream().filter(it -> APP.equals(it.key)).findFirst()
                .orElseThrow(() -> new AssertionError("the e2e fixture must have a launcher entry"));
        Apps.resolveIcon(context, ganimede.prefs(), app);
        assertTrue("fixture: a picked builtin icon is resolved", app.fromPack && app.icon instanceof BuiltinIcon);
        ImageView[] reference = new ImageView[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> reference[0] = new ImageView(context));
        IconLook look = Icons.look(ganimede.prefs());
        int size = Math.round(36 * context.getResources().getDisplayMetrics().density);
        // Off-main Icons.apply draws to the cache synchronously, with the same app, look and 36 dp as the real row.
        Icons.apply(reference[0], app.icon, app.fromPack, app, look, Colors.WHITE, Colors.ACCENT, size);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                Icons.apply(reference[0], app.icon, app.fromPack, app, look, Colors.WHITE, Colors.ACCENT, size));
        assertTrue("reference pack render must be cached", reference[0].getDrawable() instanceof BitmapDrawable);
        return ((BitmapDrawable) reference[0].getDrawable()).getBitmap();
    }

    private static ActivityScenario<Activity> wizard() {
        ActivityScenario<Activity> scenario = ActivityScenario.launch(new Intent()
                .setClassName(GanimedeRule.PKG, GanimedeRule.PKG + ".SettingsActivity").putExtra("wizard", true));
        try {
            for (int step = 0; step < 3; step++) {
                SettingsPress.awaitReady(withId(R.id.wizard_next));
                onView(withId(R.id.wizard_next)).perform(click());
            }
            return scenario;
        } catch (RuntimeException | AssertionError failure) {
            scenario.close();
            throw failure;
        }
    }

    private static void awaitIcon() {
        View list = WidgetPanelKit.capture(R.id.wizard_fav_list);
        ViewConditionIdlingResource.await("fixture app listed and its icon loaded", list, view -> {
            View row = findAppRow(view);
            return row != null && !view.isLayoutRequested() && appIcon(view).getDrawable() != null;
        });
    }

    private static View findAppRow(View list) {
        ViewGroup rows = (ViewGroup) list;
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            if (APP.equals(row.getTag(R.id.entry_key))) return row;
        }
        return null;
    }

    private static View appRow(View list) {
        View row = findAppRow(list);
        assertNotNull("the wizard must list the installed fixture app", row);
        return row;
    }

    private static ImageView appIcon(View list) {
        java.util.List<ImageView> icons = WidgetPanelKit.descendants(appRow(list), ImageView.class);
        assertEquals("the fixture wizard row has one icon", 1, icons.size());
        return icons.get(0);
    }
}
