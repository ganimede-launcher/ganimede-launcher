package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.net.Uri;
import android.os.Process;
import android.view.View;

import org.hamcrest.Matcher;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * Issue 274, pinned shortcuts: the file keeps the "s:" rows, not the system's pin. Restored on a phone where Ganimede is the Home
 * app, the shortcut the fixture still offers (its manifest's) is pinned again; one that existed only as a pin is not, and stays grey.
 * The pin is the system's state, read through LauncherApps; its wait is UiAutomator's, as for the notification service.
 */
@RunWith(AndroidJUnit4.class)
public final class BackupShortcutsFlow {
    private static final String OFFERED = "fixture_manifest", GONE = "page_gone";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final WidgetPanelKit widgets = new WidgetPanelKit();
    private final FolderWidgetKit folders = new FolderWidgetKit(ganimede);
    private final LauncherApps apps = InstrumentationRegistry.getInstrumentation().getTargetContext().getSystemService(LauncherApps.class);

    @After public void giveHomeBack() throws Exception {
        widgets.close();
        folders.close();
        PinShortcutFlow.role("add-role-holder android.app.role.HOME " + PinShortcutFlow.OTHER_HOME);
    }

    /**
     * User, 12/12 (as Launcher3): a restored shortcut its app no longer offers (a page that existed only as a pin) stays in its
     * place, in a folder and on the Home, grey; still enabled, a tap shows the message that it must be pinned again.
     */
    @Test
    public void aShortcutItsAppNoLongerOffersStaysGreyAndSaysToPinItAgain() throws Exception {
        String page = restoredWithAPageGone();
        folders.launchHome(1);
        FolderWidgetKit.openFolder("1001");
        tapsUnavailable(WidgetPanelKit.entry(R.id.folder_entry, page), "in its folder");
        folders.launchHome(1); // the message and the folder closed: the Home again
        tapsUnavailable(WidgetPanelKit.entry(R.id.shortcut_row, page), "on the Home");
    }

    /**
     * Lot defect 10: TalkBack does not see grey. The unavailable row says it in its description, with the words Ganimede already
     * has for it ("This shortcut is no longer available", translated), on the Home and in its folder.
     */
    @Test
    public void aGreyShortcutTellsTalkBackItIsNoLongerAvailable() throws Exception {
        String page = restoredWithAPageGone();
        String unavailable = T.t(InstrumentationRegistry.getInstrumentation().getTargetContext(), "This shortcut is no longer available");
        folders.launchHome(1);
        saysUnavailable(WidgetPanelKit.entry(R.id.shortcut_row, page), unavailable, "on the Home");
        FolderWidgetKit.openFolder("1001");
        saysUnavailable(WidgetPanelKit.entry(R.id.folder_entry, page), unavailable, "in its folder");
    }

    /**
     * Review defect 3: the grey was remembered until the app list changed, and Ganimede did not listen to shortcut changes. When
     * the app offers the shortcut again (here the fixture publishes it as a dynamic shortcut), the row is in colour again and
     * TalkBack no longer hears that it is unavailable, without restarting the Home.
     */
    @Test
    public void aGreyShortcutItsAppOffersAgainIsInColourAgain() throws Exception {
        String page = restoredWithAPageGone();
        String unavailable = T.t(InstrumentationRegistry.getInstrumentation().getTargetContext(), "This shortcut is no longer available");
        folders.launchHome(1);
        saysUnavailable(WidgetPanelKit.entry(R.id.shortcut_row, page), unavailable, "fixture: grey on the Home first");
        View home = WidgetPanelKit.capture(WidgetPanelKit.entry(R.id.shortcut_row, page)).getRootView(); // the row may be rebuilt
        try {
            Shell.run("cmd shortcut reset-throttling"); // a broadcast receiver is in the background: its updates are rate-limited
            Shell.run("am broadcast -n " + BackupKit.FIXTURE + "/.Shortcuts --es offer " + GONE);
            Notifications.awaitSystem(() -> "fixture: the fixture did not offer " + GONE, () -> shortcuts(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC).contains(GONE));
            WidgetPanelKit.awaitOrFail("the page offered again: its row on the Home in colour, TalkBack not told it is unavailable", home, root -> {
                View row = WidgetPanelKit.entryIn(root, R.id.shortcut_row, page);
                return row != null && row.getAlpha() == 1f && !String.valueOf(row.getContentDescription()).contains(unavailable);
            }, root -> {
                View row = WidgetPanelKit.entryIn(root, R.id.shortcut_row, page);
                return row == null ? "no row" : "alpha " + row.getAlpha() + ", TalkBack hears \"" + row.getContentDescription() + "\"";
            });
        } finally { // the fixture keeps its shortcuts across tests: none left offered or pinned for the next one
            apps.pinShortcuts(BackupKit.FIXTURE, List.of(), Process.myUserHandle());
            Shell.run("am broadcast -n " + BackupKit.FIXTURE + "/.Shortcuts --es withdraw " + GONE);
        }
    }

    /**
     * A Home with a page shortcut that existed only as a pin, on the Home and in folder 1001, backed up, the phone cleared and
     * the file restored with Ganimede the Home app (only it may read shortcuts); returns the page's row.
     */
    private String restoredWithAPageGone() throws Exception {
        String page = "s:" + BackupKit.FIXTURE + "|" + GONE + "|Pagina vecchia";
        PinShortcutFlow.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG); // only the Home app may read shortcuts
        Notifications.awaitSystem(() -> "Ganimede did not become the Home app", apps::hasShortcutHostPermission);
        assertTrue(ganimede.seed().putString("fav", "f:1001\n" + page)
                .putString("folder:1001", FolderWidgetKit.folder("Cartella 1", List.of(BackupKit.APPS.get(0), page), List.of())).commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, widgets);
        BackupKit.restore(ganimede, file);
        assertFalse("fixture: the fixture offers no " + GONE, shortcuts(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                | LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC).contains(GONE));
        return page;
    }

    /** The row's description, what TalkBack reads, says the shortcut is no longer available. */
    private static void saysUnavailable(Matcher<View> row, String unavailable, String where) {
        onView(row).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            String said = String.valueOf(view.getContentDescription());
            assertTrue(where + ": TalkBack hears \"" + said + "\", not \"" + unavailable + "\"", said.contains(unavailable));
        });
    }

    /** The shortcut's row is there, grey and still enabled; a tap shows the message that says to pin it again. */
    private static void tapsUnavailable(Matcher<View> row, String where) {
        onView(row).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            assertTrue(where + ": the unavailable shortcut is grey (alpha " + view.getAlpha() + ", expected under 1)", view.getAlpha() < 1f);
            assertTrue(where + ": still enabled, so a tap answers", view.isEnabled());
        });
        onView(row).perform(click());
        onView(withId(R.id.shortcut_unavailable)).check(matches(isDisplayed()));
    }

    @Test
    public void aShortcutItsAppStillOffersIsPinnedAgainAfterARestore() throws Exception {
        PinShortcutFlow.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG); // only the Home app may pin
        Notifications.awaitSystem(() -> "Ganimede did not become the Home app", apps::hasShortcutHostPermission);
        assertTrue(ganimede.seed().putString("fav", "s:" + BackupKit.FIXTURE + "|" + OFFERED + "|Nota fixture\n"
                + "s:" + BackupKit.FIXTURE + "|" + GONE + "|Pagina vecchia").commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, widgets);
        apps.pinShortcuts(BackupKit.FIXTURE, List.of(), Process.myUserHandle()); // a cleared phone: Ganimede pins nothing
        assertFalse("fixture: nothing pinned before the restore", pinned().contains(OFFERED));
        assertTrue("fixture: the app still offers its manifest shortcut", shortcuts(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST).contains(OFFERED));

        BackupKit.restore(ganimede, file);
        ganimede.launchHome(); // the first start after the restore, as Home
        Notifications.awaitSystem(() -> "the manifest shortcut was not pinned again; pinned: " + pinned(), () -> pinned().contains(OFFERED));
        assertFalse("a shortcut that existed only as a pin cannot be pinned again", pinned().contains(GONE));
    }

    /** The fixture's shortcuts Ganimede has pinned. */
    private List<String> pinned() { return shortcuts(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED); }

    /** The ids of the fixture's shortcuts of that kind (pinned by Ganimede, or offered in its manifest). */
    private List<String> shortcuts(int kind) {
        LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery().setPackage(BackupKit.FIXTURE).setQueryFlags(kind);
        List<String> out = new ArrayList<>();
        List<ShortcutInfo> found = apps.getShortcuts(q, Process.myUserHandle());
        if (found != null) for (ShortcutInfo s : found) out.add(s.getId());
        return out;
    }
}
