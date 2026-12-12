package org.ganimede.launcher;

import org.ganimede.launcher.core.WidgetPages;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;

/**
 * Issue 274, Specifica points 2-4 and 7: a backup brings the widgets back in their places (panel, folder, button pop-up) as
 * new widgets of the same providers and heights; one that needs setting up waits as a placeholder for a tap. Orchestrator
 * clears the app between tests (build.gradle, tools/instrument.sh). Binding is allowed (appwidget grantbind, as
 * WidgetPanelKit.bind): Android's ACTION_APPWIDGET_BIND window is outside the app and not what these check.
 */
@RunWith(AndroidJUnit4.class)
public final class BackupWidgetRestoreFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final FolderWidgetKit folders = new FolderWidgetKit(ganimede);

    @After public void close() { folders.close(); }

    /**
     * Rule 25, the user's Home: the panel of their screenshot (the tall feed alone on page 1, a second page) with a widget in a
     * folder and one in the button's pop-up; backed up, the phone cleared, restored: each widget is back in its place, bound
     * again under a new id, with its height.
     */
    @Test
    public void theUsersHomeComesBackWithItsWidgetsOnAClearedPhone() throws Exception {
        int feed = BackupKit.bindOne(folders.widgets, "FeedWidget"), choice = BackupKit.bindOne(folders.widgets, "ChoiceWidget"),
                wide = BackupKit.bindOne(folders.widgets, "WideWidget"), fixed = BackupKit.bindOne(folders.widgets, "FixedWidget");
        assertTrue("the user's Home saved", BackupKit.usersHome(ganimede, List.of(wide + ":200"), List.of(String.valueOf(fixed)))
                .putString("stack", feed + ":648|" + choice).commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, folders.widgets);
        BackupKit.restore(ganimede, file);

        folders.launchHome();
        View folder = FolderWidgetKit.openFolder("1001");
        WidgetPanelKit.awaitOrFail("the folder shows its WideWidget again", folder,
                v -> BackupKit.popupShows(v).size() == 1 && BackupKit.popupShows(v).get(0).startsWith("WideWidget#"),
                v -> "the folder shows " + BackupKit.popupShows(v));
        int newWide = FolderWidgetKit.shownWidgetIds(folder).get(0);
        assertTrue("a new widget, not the freed one", newWide != wide);
        assertEquals("with its 200 dp", List.of(newWide + ":200"), folders.savedWidgets("1001"));
        FolderWidgetKit.closeFolder(folder);

        View button = WidgetPanelKit.openButtonPopUp(WidgetPanelKit.capture(R.id.ganimede_button));
        WidgetPanelKit.awaitOrFail("the button's pop-up shows its FixedWidget again", button,
                v -> BackupKit.popupShows(v).size() == 1 && BackupKit.popupShows(v).get(0).startsWith("FixedWidget#"),
                v -> "the button's pop-up shows " + BackupKit.popupShows(v));
        FolderWidgetKit.closeFolder(button);

        // the panel opens from an empty Home: without a folder favourite under the swipe
        assertTrue(ganimede.prefs().edit().putString("fav", "").commit());
        emptyHome();
        View panel = WidgetPanelKit.openFromEmptyHome();
        WidgetPanelKit.awaitOrFail("page 1 holds the tall feed alone, page 2 the other widget", panel, v -> {
            List<List<String>> shown = BackupKit.panelShows(v);
            return shown.size() == 2 && shown.get(0).size() == 1 && shown.get(0).get(0).startsWith("FeedWidget#")
                    && shown.get(1).size() == 1 && shown.get(1).get(0).startsWith("ChoiceWidget#");
        }, v -> "the panel shows " + BackupKit.panelShows(v));
        int newFeed = WidgetPanelKit.widgetsByPage(panel).get(0).get(0).getAppWidgetId(),
                newChoice = WidgetPanelKit.widgetsByPage(panel).get(1).get(0).getAppWidgetId();
        assertTrue("new widgets, not the freed ones", newFeed != feed && newChoice != choice);
        assertEquals("the panel saved with the feed's 648 dp", newFeed + ":648|" + newChoice, ganimede.prefs().getString("stack", null));
    }

    /**
     * Point 3: a widget that must be set up (configure, without configuration_optional) comes back as a placeholder; nothing
     * outside Ganimede opens by itself (point 7). A tap opens the widget's own setup; once it is done, the widget is there.
     */
    @Test
    public void aWidgetThatNeedsSetupComesBackAsAPlaceholder() throws Exception {
        int setup = BackupKit.bindOne(folders.widgets, "SetupWidget");
        assertTrue(ganimede.seed().putString("fav", "").putString("stack", String.valueOf(setup)).commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, folders.widgets);
        BackupKit.restore(ganimede, file);

        emptyHome();
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        assertFalse("the widget's setup did not open by itself", device.hasObject(By.res(BackupKit.FIXTURE, "widget_configuration")));
        WidgetPanelKit.openFromEmptyHome();
        onView(withId(R.id.widget_restore_placeholder)).check(matches(isDisplayed())).check((placeholder, missing) -> {
            if (missing != null) throw missing;
            assertTrue("the placeholder names the widget", WidgetPanelKit.descendants(placeholder, TextView.class).stream()
                    .anyMatch(t -> "Widget da configurare".contentEquals(t.getText())));
        });

        onView(withId(R.id.widget_restore_placeholder)).perform(click());
        WidgetReconfigureFlow.control(device, "widget_configuration"); // outside Ganimede: the fixture's own setup
        WidgetReconfigureFlow.control(device, "configuration_ok").click();
        View panel = WidgetPanelKit.awaitPanel();
        WidgetPanelKit.awaitOrFail("the set-up widget in the placeholder's place", panel,
                v -> v.findViewById(R.id.widget_restore_placeholder) == null && BackupKit.panelShows(v).equals(List.of(List.of(
                        "SetupWidget#" + WidgetPanelKit.widgetsByPage(v).get(0).get(0).getAppWidgetId()))),
                v -> "the panel shows " + BackupKit.panelShows(v) + (v.findViewById(R.id.widget_restore_placeholder) != null ? " and the placeholder" : ""));
    }

    /**
     * The issuer's bug (SettingsBackup.java:91-98, :107-108): a restore on the same phone of a file just made there freed the
     * folders' widgets, so the folder and the button's pop-up lost them. They keep them.
     */
    @Test
    public void theSamePhoneKeepsItsFolderWidgets() throws Exception {
        int wide = BackupKit.bindOne(folders.widgets, "WideWidget"), fixed = BackupKit.bindOne(folders.widgets, "FixedWidget");
        assertTrue(BackupKit.usersHome(ganimede, List.of(String.valueOf(wide)), List.of(String.valueOf(fixed))).commit());
        BackupKit.restore(ganimede, BackupKit.save(ganimede));

        folders.launchHome();
        View folder = FolderWidgetKit.openFolder("1001");
        WidgetPanelKit.awaitOrFail("the folder still shows its WideWidget", folder,
                v -> BackupKit.popupShows(v).size() == 1 && BackupKit.popupShows(v).get(0).startsWith("WideWidget#"),
                v -> "the folder shows " + BackupKit.popupShows(v) + ", saved " + savedOf("1001"));
        FolderWidgetKit.closeFolder(folder);
        View button = WidgetPanelKit.openButtonPopUp(WidgetPanelKit.capture(R.id.ganimede_button));
        WidgetPanelKit.awaitOrFail("the button's pop-up still shows its FixedWidget", button,
                v -> BackupKit.popupShows(v).size() == 1 && BackupKit.popupShows(v).get(0).startsWith("FixedWidget#"),
                v -> "the button's pop-up shows " + BackupKit.popupShows(v) + ", saved " + savedOf("button"));
    }

    /**
     * Issue 005 kept (was the e2e step "folder widget ids are not in the file", rule 27; its grep now matched the new key
     * "panel_widgets"): the file holds the folders' "providers" and the panel's providers, never a widget id.
     */
    @Test
    public void theFileHoldsProvidersNeverWidgetIds() throws Exception {
        int feed = BackupKit.bindOne(folders.widgets, "FeedWidget"), wide = BackupKit.bindOne(folders.widgets, "WideWidget");
        assertTrue(BackupKit.usersHome(ganimede, List.of(wide + ":200"), List.of()).putString("stack", feed + ":648").commit());
        BackupKit.save(ganimede);
        JSONObject values = new JSONObject(new String(BackupKit.bytes(), StandardCharsets.UTF_8)).getJSONObject("values");
        for (Iterator<String> keys = values.keys(); keys.hasNext(); ) {
            String k = keys.next();
            if (!k.startsWith("folder:")) continue;
            JSONObject folder = new JSONObject(values.getJSONObject(k).getString("v"));
            assertFalse(k + " holds no \"widgets\" (ids): " + folder, folder.has("widgets"));
        }
        assertEquals("folder 1001's widget as its provider and height", "[\"" + BackupKit.FIXTURE + "/.WideWidget:200\"]",
                new JSONObject(values.getJSONObject("folder:1001").getString("v")).getJSONArray("providers").toString().replace("\\/", "/"));
        assertEquals("the panel as providers", BackupKit.FIXTURE + "/.FeedWidget:648", values.getJSONObject("panel_widgets").getString("v"));
    }

    /**
     * Lot defect 1: on a new phone Android refuses the bind (or it is allowed without "always"): the restored widgets wait as
     * placeholders, in the panel and in their folder with their height; the panel must not prune them as gone. Here no
     * grantbind: Android's own window opens once at the first start (point 3) and the person says no.
     */
    @Test
    public void aRefusedBindLeavesPlaceholdersInThePanelAndTheFolder() throws Exception {
        int feed = BackupKit.bindOne(folders.widgets, "FeedWidget"), wide = BackupKit.bindOne(folders.widgets, "WideWidget");
        assertTrue(BackupKit.usersHome(ganimede, List.of(wide + ":200"), List.of()).putString("stack", feed + ":648").commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, folders.widgets);
        Shell.run("appwidget revokebind --package " + GanimedeRule.PKG); // a new phone: Ganimede may not bind without asking
        BackupKit.restore(ganimede, file);

        answerTheBindWindow("android:id/button2"); // "Annulla"
        folders.launchHome();
        View folder = FolderWidgetKit.openFolder("1001");
        WidgetPanelKit.awaitOrFail("the folder keeps its WideWidget as a placeholder 200 dp tall", folder,
                v -> v.findViewById(R.id.widget_restore_placeholder) != null
                        && v.findViewById(R.id.widget_restore_placeholder).getHeight() == dp(200),
                v -> "the folder shows " + BackupKit.popupShows(v) + ", placeholder " + heightOf(v.findViewById(R.id.widget_restore_placeholder))
                        + ", saved " + savedOf("1001"));
        FolderWidgetKit.closeFolder(folder);

        assertTrue(ganimede.prefs().edit().putString("fav", "").commit());
        emptyHome();
        View panel = WidgetPanelKit.openFromEmptyHome();
        WidgetPanelKit.awaitOrFail("the panel keeps the feed as a placeholder", panel,
                v -> v.findViewById(R.id.widget_restore_placeholder) != null,
                v -> "the panel shows " + BackupKit.panelShows(v) + ", no placeholder; stack '" + ganimede.prefs().getString("stack", null) + "'");
        assertEquals("and the stack still holds it", 1, WidgetPages.ids(WidgetPages.parse(ganimede.prefs().getString("stack", ""))).size());
    }

    /**
     * Lot defect 7 (Specifica points 3 and 7): the bind Android refused at the restore is allowed in its window at the first
     * start; a widget that needs setting up stays a placeholder: its setup, another app's screen, opens only at a tap.
     */
    @Test
    public void aBindAllowedAtTheFirstStartDoesNotOpenTheWidgetsSetup() throws Exception {
        int setup = BackupKit.bindOne(folders.widgets, "SetupWidget");
        assertTrue(ganimede.seed().putString("fav", "").putString("stack", String.valueOf(setup)).commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, folders.widgets);
        Shell.run("appwidget revokebind --package " + GanimedeRule.PKG);
        BackupKit.restore(ganimede, file);

        answerTheBindWindow("android:id/button1"); // "Crea": allowed
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        assertFalse("the widget's setup did not open by itself", device.hasObject(By.res(BackupKit.FIXTURE, "widget_configuration")));
        emptyHome();
        WidgetPanelKit.openFromEmptyHome();
        onView(withId(R.id.widget_restore_placeholder)).check(matches(isDisplayed())); // it waits for a tap
    }

    /** The first start after the restore: Android's bind window (outside Ganimede, UiAutomator) is answered, the Home is back. */
    private void answerTheBindWindow(String button) throws Exception {
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        ganimede.startAndAwait(new android.content.Intent(android.content.Intent.ACTION_MAIN) // resumed only: the window takes the focus
                .setClassName(GanimedeRule.PKG, GanimedeRule.PKG + ".MainActivity").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        UiObject2 answer = device.wait(Until.findObject(By.res(button)), 10_000);
        assertTrue("Android's window to allow the widgets did not open at the first start", answer != null);
        ganimede.awaitResumed(GanimedeRule.PKG + ".MainActivity", answer::click);
        WidgetPanelKit.awaitHomeFocus(); // the Home in front again: no other app's screen opened over it
    }

    private static int dp(int value) {
        return Math.round(value * InstrumentationRegistry.getInstrumentation().getTargetContext().getResources().getDisplayMetrics().density);
    }

    private static String heightOf(View v) { return v == null ? "none" : v.getHeight() + " px (200 dp = " + dp(200) + " px)"; }

    /** The Home without favourites (the panel opens from its middle), launched again if it was. */
    private void emptyHome() {
        if (folders.home != null) WidgetPanelKit.destroyForRelaunch(folders.home);
        folders.home = WidgetPanelKit.launchHome();
    }

    private List<String> savedOf(String folder) {
        try { return folders.savedWidgets(folder); } catch (org.json.JSONException e) { return List.of("broken: " + e); }
    }
}
