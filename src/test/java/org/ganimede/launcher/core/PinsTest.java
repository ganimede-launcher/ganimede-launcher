package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.util.List;

public class PinsTest {
    public static void testIdsOfOnePackageFromTheEntries() {
        List<String> entries = List.of("com.a/.Main", "s:com.a|x|One", "s:com.b|y|Two", "f:1", "s:com.a|z|Three", "s:bad");
        eq(List.of("x", "z"), Pins.ids(entries, "com.a"), "both of com.a");
        eq(List.of(), Pins.ids(entries, "com.c"), "none");
    }

    public static void testPackagesOfTheEntries() {
        eq(List.of("com.a", "com.b"), Pins.packages(List.of("s:com.a|x|One", "com.q/.M", "s:com.b|y|T", "s:com.a|z|U")), "once each");
    }

    public static void testActionsCountAsShortcutEntries() {
        eq(List.of("s:com.a|x|One", "s:com.b|y|Two"),
                Pins.fromActions(List.of("sc:com.a|x|One", "torch", "app:com.q/.M", "sc:com.b|y|Two")), "only sc: values");
    }

    public static void testOnlyPackagesWhoseIdsChangedOrDroppedOut() {
        List<String> before = List.of("s:com.a|x|A", "s:com.b|y|B", "s:com.c|z|C");
        List<String> after = List.of("s:com.a|x|A", "s:com.b|y2|B", "s:com.d|w|D");
        eq(List.of("com.b", "com.c", "com.d"), Pins.changed(before, after), "b changed, c dropped, d new, a same");
    }

    // ---- issue 274, pinned shortcuts after a restore: the "s:pkg|id|name" rows are in the file (fav, folders, "sc:" actions), the
    // system's pin is not. Ganimede pins again, through Layout.pinShortcuts, every shortcut its rows name (Android keeps what it
    // has: dynamic, manifest, cached or already pinned, lot defect 2); a shortcut that existed only as a pin (a browser page,
    // requestPinShortcut) is gone on a cleared phone: its row stays in its place, grey, and a tap says to pin it again (user,
    // 12/12, as Launcher3). Only the Home app may pin: a restore from the guided setup leaves the pin for the first start as
    // Home. Expected API:
    //   Pins.repin(List<String> entries) -> Map<String, List<String>>, every package's shortcut ids to pin (lot defect 2: never only the offered)
    //   Pins.unavailable(List<String> entries, Map<String, Set<String>> known) -> the shortcut rows the system no longer has
    //   Pins.PENDING_KEY; Pins.afterRestore(boolean home) -> the values the restore writes; Pins.dueAtStart(Map<String, ?> prefs, boolean home)
    //   Pins.allPinned(Map<String, Boolean> byPackage) -> whether the wait may go: every package's pinShortcuts succeeded (review defect 2)

    private static final String FIXTURE = "org.ganimede.fixture";

    /**
     * Lot defect 2 (review): LauncherApps.pinShortcuts(pkg, ids) replaces the package's whole pinned set, so pinning only the
     * ids the app still offers unpins, and deletes, a pin-only shortcut already pinned on this same phone (a browser page).
     * The restore pins, for each package, every shortcut its rows name, in entry order, once each: what Android does not
     * have it ignores, what it has stays pinned. This is Layout.pinShortcuts(List.of()) (Pins.changed from nothing).
     */
    public static void testARestorePinsAgainEveryShortcutOfAPackageSoNoPinIsLost() {
        List<String> entries = new java.util.ArrayList<>(List.of("org.ganimede.fixture/org.ganimede.fixture.Open",
                "s:com.browser|page_kept|Pagina", "f:1001", "s:com.browser|tab_new|Nuova scheda", "s:" + FIXTURE + "|fixture_manifest|Nota"));
        entries.add("s:com.browser|page_kept|Pagina"); // the same page in a folder too
        entries.addAll(Pins.fromActions(List.of("sc:com.mail|compose|Scrivi", "torch")));
        eq(java.util.Map.of("com.browser", List.of("page_kept", "tab_new"), FIXTURE, List.of("fixture_manifest"), "com.mail", List.of("compose")),
                Pins.repin(entries),
                "the browser's page pinned only here stays in the set beside the tab it still offers: both remain pinned");
        eq(java.util.Map.of(), Pins.repin(List.of("com.a/.Main", "f:1")), "no shortcut rows: nothing to pin");
        java.util.Map<String, List<String>> fromNothing = new java.util.HashMap<>();
        for (String pkg : Pins.changed(List.of(), entries)) fromNothing.put(pkg, Pins.ids(entries, pkg).stream().distinct().toList());
        eq(fromNothing, Pins.repin(entries), "the same sets as pinShortcuts from an empty \"before\" (rule 5: one way to pin)");
    }

    /** User, 12/12: a shortcut its app no longer offers stays in its place (Home and folders), grey; a tap says to pin it again. */
    public static void testAShortcutTheSystemNoLongerHasIsTheOneShownUnavailable() {
        String note = "s:" + FIXTURE + "|fixture_manifest|Nota", page = "s:com.browser|page_gone|Pagina", mail = "s:com.mail|compose|Scrivi";
        List<String> home = List.of("org.ganimede.fixture/org.ganimede.fixture.Open", note, "f:1001", page, mail, "s:broken");
        java.util.Map<String, java.util.Set<String>> known = java.util.Map.of( // dynamic, manifest or pinned for Ganimede
                FIXTURE, java.util.Set.of("fixture_manifest"), "com.mail", java.util.Set.of("compose"));
        eq(List.of(page), Pins.unavailable(home, known), "only the browser page, gone with its pin, is shown unavailable; apps and folders never are");
        eq(List.of(page, page), Pins.unavailable(List.of(page, note, page), known), "each of its rows (Home and a folder) is grey");
        eq(List.of(note, page, mail), Pins.unavailable(List.of(note, page, mail), java.util.Map.of()), "a phone that knows none: all three grey");
        java.util.Map<String, java.util.Set<String>> pinnedAgain = new java.util.HashMap<>(known);
        pinnedAgain.put("com.browser", java.util.Set.of("page_gone"));
        eq(List.of(), Pins.unavailable(home, pinnedAgain), "pinned again from the browser: the row is in colour again");
    }

    public static void testARestoreFromTheGuidedSetupPinsAtTheFirstStartAsHome() {
        eq(java.util.Map.of(Pins.PENDING_KEY, true), Pins.afterRestore(true),
                "Ganimede is the Home app: the restore pins at once, yet the wait is written until that pin succeeded (review defect 2)");
        eq(java.util.Map.of(Pins.PENDING_KEY, true), Pins.afterRestore(false), "restored from the guided setup, not Home yet: the pin waits");
        java.util.Map<String, Object> waiting = java.util.Map.of(Pins.PENDING_KEY, true);
        eq(false, Pins.dueAtStart(waiting, false), "a start while another app is Home: still waiting (only the Home app may pin)");
        eq(true, Pins.dueAtStart(waiting, true), "the first start as Home: the pin is done then");
        eq(false, Pins.dueAtStart(java.util.Map.of(), true), "nothing restored: a start as Home pins nothing");
        org.ganimede.launcher.Expect.yes(!Backup.travels(Pins.PENDING_KEY) && !Backup.restorable(Pins.PENDING_KEY),
                "the wait is this phone's: never in a file");
        org.ganimede.launcher.Expect.yes(!Preferences.rebuildsHome(Pins.PENDING_KEY, false, false), "writing or clearing it does not rebuild the Home");
    }

    /**
     * Review defect 2: the wait was removed before pinning, and LauncherApps.pinShortcuts failing (the Home role lost meanwhile,
     * SecurityException or IllegalStateException) was swallowed, so the restore's pins were never tried again. The wait goes only
     * when every package's pin succeeded; one failure keeps it for the next start as Home.
     */
    public static void testTheWaitGoesOnlyWhenEveryPackageWasPinned() {
        eq(true, Pins.allPinned(java.util.Map.of("com.browser", true, FIXTURE, true)), "every package pinned: the wait goes");
        eq(false, Pins.allPinned(java.util.Map.of("com.browser", true, FIXTURE, false)),
                "the fixture's pin failed: the wait stays, the next start as Home pins again");
        eq(false, Pins.allPinned(java.util.Map.of("com.browser", false)), "the only package failed: the wait stays");
        eq(true, Pins.allPinned(java.util.Map.of()), "no shortcut rows, nothing to pin: the wait goes");
    }
}
