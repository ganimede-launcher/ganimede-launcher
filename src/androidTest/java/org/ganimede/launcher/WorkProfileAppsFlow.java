package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.ganimede.launcher.FolderPopupFlow.FIXTURE;
import static org.ganimede.launcher.FolderPopupFlow.FIXTURE_PKG;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.os.Process;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Issue 276 (B1, N1, N2, N3): the settings' lists and preview see the apps of every profile the Home sees, with the Home's
 * keys ("package/class#serial" for the work profile's), and name them as Android's Settings do (Specifica 3 and 4). A real
 * work profile (WorkProfileKit) holding the fixture app, which the device's user has too: the work copy is the one checked.
 * Contracts for the dev: the wizard's favourites rows carry their app's key as the R.id.entry_key tag, as the Home's rows do
 * (Entries); "Apri un'app…" in a gesture's sheet is R.id.settings_action_app.
 */
@RunWith(AndroidJUnit4.class)
public final class WorkProfileAppsFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private WorkProfileKit work;
    private ActivityScenario<Activity> home, settings;
    private String workKey;
    private final LauncherApps apps = InstrumentationRegistry.getInstrumentation().getTargetContext().getSystemService(LauncherApps.class);

    @Before public void workProfile() {
        work = new WorkProfileKit();
        work.install(FIXTURE_PKG);
        workKey = work.key(FIXTURE);
    }

    @After public void close() throws Exception {
        if (settings != null) WidgetPanelKit.destroyForRelaunch(settings);
        if (home != null) WidgetPanelKit.destroyForRelaunch(home);
        BackupKit.role("add-role-holder android.app.role.HOME " + BackupKit.OTHER_HOME);
        if (work != null) work.close(); // null: the system refused the profile, the test failed saying so
    }

    /** B1: Customize's preview draws the work favourite the Home draws: two rows for two favourites. */
    @Test public void thePreviewDrawsAWorkProfileFavourite() {
        assertTrue(ganimede.seed().putString("fav", FIXTURE + "\n" + workKey).commit());
        home = WidgetPanelKit.launchHome();
        View panel = WidgetPanelKit.capture(R.id.home_favourites_panel);
        ViewConditionIdlingResource.await("fixture: the Home draws both favourites, the own and the work Fixture", panel,
                v -> WidgetPanelKit.entryIn(v, R.id.favourite_row, FIXTURE) != null && WidgetPanelKit.entryIn(v, R.id.favourite_row, workKey) != null);
        WidgetPanelKit.destroyForRelaunch(home);
        home = null;

        settings = SettingsPress.openCustomize();
        ViewGroup rows = (ViewGroup) WidgetPanelKit.capture(R.id.settings_preview_favourite_rows);
        ViewConditionIdlingResource.await("the preview drew its favourites", rows,
                v -> ((ViewGroup) v).getChildCount() > 0 && !v.getRootView().isLayoutRequested());
        assertEquals("the preview draws both favourites, as the Home", 2, rows.getChildCount());
    }

    /** N2: the wizard's favourites step lists the work app, by the name Android gives it there; a tick saves its work key. */
    @Test public void theWizardListsWorkProfileApps() throws InterruptedException {
        assertTrue(ganimede.seed().putString("fav", "").putBoolean("onboarded", false).commit());
        settings = ActivityScenario.launch(new Intent().setClassName(GanimedeRule.PKG, GanimedeRule.PKG + ".SettingsActivity")
                .putExtra("wizard", true));
        for (int step = 0; step < 3; step++) onView(withId(R.id.wizard_next)).perform(click()); // W_LANG, W_HOME, W_CUSTOM
        ViewGroup list = (ViewGroup) WidgetPanelKit.capture(R.id.wizard_fav_list);
        ViewConditionIdlingResource.await("apps listed and laid out", list, v -> ((ViewGroup) v).getChildCount() >= 3 && !v.isLayoutRequested());
        View row = WidgetPanelKit.entryIn(list, View.NO_ID, workKey);
        assertNotNull("the favourites step has no row for the work Fixture (" + workKey + "); its rows: " + names(list), row);
        String badged = work.badged(row.getContext(), FIXTURE_PKG);
        assertEquals("the work app's row is named as Android names it", badged, String.valueOf(row.getContentDescription()));
        onView(withId(R.id.wizard_fav_search)).perform(replaceText(badged)); // its row first under the search bar, in view
        onView(sameInstance(row)).perform(click());
        ganimede.awaitPref("fav", workKey);
    }

    /**
     * N1, N3: "Apri un'app…" lists the work app; picked, the gesture saves its work key and its row names it. The list is the
     * app's (Apps.named), a row per app in its order: the work Fixture's row is at its place there, not found by its text.
     */
    @Test public void aGestureOpensAWorkProfileApp() throws InterruptedException {
        assertTrue(ganimede.seed().putString("fab_tap", "popup").commit());
        ListView list = openAnAppList();
        String badged = work.badged(list.getContext(), FIXTURE_PKG);
        List<String> keys = keys(Apps.named(list.getContext()));
        int at = keys.indexOf(workKey);
        assertTrue("fixture: the app reads the work Fixture (" + workKey + ") among " + keys, at >= 0);
        assertEquals("\"Apri un'app…\" has a row for each app the Home lists: " + items(list), keys.size(), list.getCount());
        assertEquals("the work Fixture's row is named as Android names it", badged, String.valueOf(list.getItemAtPosition(at)));
        onData(anything()).inAdapterView(sameInstance(list)).inRoot(isDialog()).atPosition(at).perform(click());
        ganimede.awaitPref("fab_tap", "app:" + workKey);
        View summary = WidgetPanelKit.capture(SettingsPress.control(R.id.settings_button_tap, R.id.settings_summary));
        String said = ((TextView) summary).getText().toString();
        assertTrue("the tap's row names the work app: «" + said + "»", said.contains(badged));
    }

    /** N3: a hidden work app is listed under "App nascoste" by its name, marked as Android marks it, not by its key. */
    @Test public void aHiddenWorkProfileAppShowsItsName() throws InterruptedException {
        assertTrue(ganimede.seed().putStringSet("hidden", Set.of(workKey)).commit());
        ganimede.openSettings();
        onView(withId(R.id.settings_hidden_apps)).perform(scrollTo(), click());
        View row = WidgetPanelKit.capture(R.id.settings_hidden_app);
        assertEquals("the hidden work app's row", work.badged(row.getContext(), FIXTURE_PKG), String.valueOf(row.getContentDescription()));
    }

    /**
     * A paused profile's apps leave the lists as they leave the Home (Apps.java: isQuietModeEnabled); the own ones stay. Counted
     * from the app's list read while the profile runs (Apps.named), not found by the rows' text.
     */
    @Test public void aPausedProfileIsLeftOutOfTheLists() throws InterruptedException {
        assertTrue(ganimede.seed().putString("fab_tap", "popup").commit());
        ListView list = openAnAppList();
        List<String> running = keys(Apps.named(list.getContext()));
        int theWorkOnes = 0;
        for (String key : running) if (key.endsWith("#" + work.serial)) theWorkOnes++;
        assertTrue("fixture: the app reads the work Fixture (" + workKey + ") among " + running, running.contains(workKey));
        assertEquals("running, every app is listed, the work ones too: " + items(list), running.size(), list.getCount());
        View dialog = list.getRootView();
        pressBack();
        ViewConditionIdlingResource.await("the list closed", dialog, v -> !v.isAttachedToWindow());

        work.pause();
        onView(withId(R.id.settings_button_tap)).perform(scrollTo(), click());
        WidgetPanelKit.awaitSheet(R.id.menu_sheet);
        tapAction(R.id.settings_action_app);
        ListView paused = appList();
        assertEquals("paused, the " + theWorkOnes + " work apps leave the list and the own ones stay: " + items(paused),
                running.size() - theWorkOnes, paused.getCount());
    }

    /**
     * Lot 276, item 2: a hidden app of a paused profile is left out of "App nascoste" as the Home leaves it out, never shown
     * by its raw key; the own hidden app keeps its row.
     */
    @Test public void aPausedProfilesHiddenAppIsLeftOutOfHiddenApps() throws InterruptedException {
        assertTrue(ganimede.seed().putStringSet("hidden", Set.of(workKey, FIXTURE)).commit());
        String own = work.label(FIXTURE_PKG);
        work.pause();
        ganimede.openSettings();
        onView(withId(R.id.settings_hidden_apps)).perform(scrollTo(), click());
        View row = WidgetPanelKit.capture(R.id.settings_hidden_app);
        List<View> rows = WidgetPanelKit.descendantsWithId(row.getRootView(), R.id.settings_hidden_app);
        List<String> shown = new ArrayList<>();
        for (View r : rows) shown.add(String.valueOf(r.getContentDescription()));
        assertEquals("only the own hidden Fixture has a row, the paused profile's is left out: " + shown, List.of(own), shown);
    }

    /**
     * Lot 276, item 2: a gesture that opens an app of a paused profile names that app on its row; the app is installed, so
     * the row never says it is no longer installed (Actions.name).
     */
    @Test public void aGestureOnAPausedProfilesAppNamesIt() throws InterruptedException {
        assertTrue(ganimede.seed().putString("fab_tap", "app:" + workKey).commit());
        String name = work.label(FIXTURE_PKG); // read while the profile runs: paused, its apps are not listed
        work.pause();
        ButtonEditorKit.open(ganimede);
        ButtonEditorKit.more();
        View summary = WidgetPanelKit.capture(SettingsPress.control(R.id.settings_button_tap, R.id.settings_summary));
        String said = ((TextView) summary).getText().toString();
        assertTrue("the tap's row names the paused profile's " + name + ": «" + said + "»", said.contains(name));
    }

    /**
     * Lot 276, items 3 and 9: "App nel riepilogo" takes apps by package: a package in both profiles is one row, and a row
     * says the app's own name, never the work profile's mark (Contacts, installed only in the work profile, is the row of a
     * package the device's user does not have). Rows at their place in the app's list (Apps.named, by package), not by text.
     */
    @Test public void theSummaryHasOneUnmarkedRowPerPackage() throws InterruptedException {
        String contacts = ComponentName.unflattenFromString(FolderWidgetKit.CONTACTS).getPackageName();
        work.install(contacts);
        work.onlyThere(contacts);
        String plain = work.label(contacts);
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_notifications));
        IconsCardFlow.tap(withId(R.id.settings_summary_apps));
        ListView list = appList();
        List<Apps.Item> all = Apps.named(list.getContext());
        List<String> pkgs = new ArrayList<>();
        for (Apps.Item it : all) if (!pkgs.contains(it.pkg)) pkgs.add(it.pkg);
        assertTrue("fixture: the app reads the Fixture of both profiles", keys(all).containsAll(List.of(FIXTURE, workKey)));
        int at = pkgs.indexOf(contacts);
        assertTrue("fixture: the app reads the work profile's " + contacts + " among " + pkgs, at >= 0);
        assertEquals("one row per package, the Fixture of both profiles once: " + items(list), pkgs.size(), list.getCount());
        assertEquals("the work-only package's row says the app's own name, unmarked", plain, String.valueOf(list.getItemAtPosition(at)));
    }

    /**
     * Lot 276, item 9: "Una scorciatoia di un'app…" lists only the device user's apps (a "sc:" entry opens in its profile,
     * Actions.run): as many rows as the own apps of the app's list (Apps.named), the work ones left out.
     */
    @Test public void anAppsShortcutListsOnlyTheOwnApps() throws InterruptedException {
        assertTrue(ganimede.seed().putString("fab_tap", "popup").commit());
        ButtonEditorKit.open(ganimede);
        ButtonEditorKit.more();
        onView(withId(R.id.settings_button_tap)).perform(scrollTo(), click());
        WidgetPanelKit.awaitSheet(R.id.menu_sheet);
        tapAction(R.id.settings_action_app_shortcut);
        ListView list = appList();
        List<Apps.Item> all = Apps.named(list.getContext());
        int own = 0;
        for (Apps.Item it : all) if (it.info.getUser().equals(Process.myUserHandle())) own++;
        assertTrue("fixture: the app reads the work Fixture (" + workKey + ")", keys(all).contains(workKey));
        assertEquals("one row per own app, none of the work profile's: " + items(list), own, list.getCount());
    }

    /**
     * Issue 289 C2, choice a: "Fissa una scorciatoia nei preferiti…" (R.id.menu_pin_shortcut) is offered on the device user's
     * apps only; a work app's menu has no such row (a pinned "s:" entry opens in the device user's profile). Both favourites
     * are the same Fixture APK, so the work copy has the manifest's shortcuts the own copy's menu shows; the check goes
     * through the Home's real menus (LauncherApps.getShortcuts from the test refused: «Caller can't access shortcut information»),
     * with Ganimede the Home app: only it may read shortcuts, else no menu has a Shortcuts section (Menus, Apps.shortcuts).
     */
    @Test public void aWorkAppOffersNoPersonalPin() throws Exception {
        BackupKit.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG);
        Notifications.awaitSystem(() -> "Ganimede did not become the Home app", apps::hasShortcutHostPermission);
        assertTrue(ganimede.seed().putString("fav", FIXTURE + "\n" + workKey).commit());
        home = WidgetPanelKit.launchHome();
        View panel = WidgetPanelKit.capture(R.id.home_favourites_panel);
        ViewConditionIdlingResource.await("fixture: the Home draws both favourites, the own and the work Fixture", panel,
                v -> WidgetPanelKit.entryIn(v, R.id.favourite_row, FIXTURE) != null && WidgetPanelKit.entryIn(v, R.id.favourite_row, workKey) != null);
        assertEquals("fixture: the own Fixture's menu offers the pin, its manifest's shortcuts read", 1, pinRows(FIXTURE));
        WidgetPanelKit.awaitHomeFocus();
        assertEquals("the work Fixture's menu offers no pin", 0, pinRows(workKey));
    }

    /** The menu of the favourite {@code key} opened with a long press: its pin rows, counted; then the menu closed. */
    private static int pinRows(String key) {
        onView(WidgetPanelKit.entry(R.id.favourite_row, key)).perform(longClick());
        View menu = WidgetPanelKit.awaitSheet(R.id.menu_sheet);
        int rows = WidgetPanelKit.descendantsWithId(menu.getRootView(), R.id.menu_pin_shortcut).size();
        pressBack();
        ViewConditionIdlingResource.await("app menu closed", menu, v -> !v.isAttachedToWindow());
        return rows;
    }

    /** Pulsante Ganimede › More › Tocco › "Apri un'app…": the list of apps, once read and shown. */
    private ListView openAnAppList() throws InterruptedException {
        ButtonEditorKit.open(ganimede);
        ButtonEditorKit.more();
        onView(withId(R.id.settings_button_tap)).perform(scrollTo(), click());
        WidgetPanelKit.awaitSheet(R.id.menu_sheet);
        tapAction(R.id.settings_action_app);
        return appList();
    }

    /**
     * A row of the gesture's sheet: the sheet scrolls (Motion's Pull, a ScrollView) and its last rows start below the screen
     * (CI run 50109968188: "Apri un'app…" at y=3324 of a 2424 px screen), so it is scrolled into view before the tap.
     */
    private static void tapAction(int id) {
        WidgetPanelKit.inFocusedDialog(id).perform(scrollTo(), click());
    }

    private static List<String> keys(List<Apps.Item> apps) {
        List<String> out = new ArrayList<>();
        for (Apps.Item it : apps) out.add(it.key);
        return out;
    }

    /** The open dialog's list (an AlertDialog's items: no id of the app's), once filled. */
    private static ListView appList() {
        ListView list = (ListView) WidgetPanelKit.capture(isAssignableFrom(ListView.class));
        ViewConditionIdlingResource.await("the apps listed", list, v -> v.hasWindowFocus() && ((ListView) v).getCount() > 0);
        return list;
    }

    private static List<String> items(ListView list) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < list.getCount(); i++) out.add(String.valueOf(list.getItemAtPosition(i)));
        return out;
    }

    private static List<String> names(ViewGroup rows) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++) out.add(String.valueOf(rows.getChildAt(i).getContentDescription()));
        return out;
    }
}
