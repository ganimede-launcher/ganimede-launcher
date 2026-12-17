package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.util.List;
import java.util.Set;

/** Which favourites and suggestions the home column lists; the Settings preview asks the same functions. */
public class FavouritesTest {
    public static void testFoldersAndShortcutsStayAndHiddenOrMissingAppsGo() {
        List<String> favs = List.of("app.one", "f:7", "s:pkg|id|Zz Prova", "app.hidden", "app.gone", "f:9");
        List<String> shown = Favourites.shown(favs, Set.of("app.hidden"), k -> !k.equals("app.gone") && !k.equals("f:9"));
        eq(List.of("app.one", "f:7", "s:pkg|id|Zz Prova"), shown, "kept in order");
    }

    public static void testShownEntriesKeepTheirPlaceInTheSavedList() {
        List<String> favs = List.of("app.hidden", "app.one", "app.gone", "f:7");
        eq(List.of(1, 3), Favourites.positions(favs, Set.of("app.hidden"), k -> !k.equals("app.gone")), "drag and drop index the saved list, not the drawn one");
    }

    public static void testSuggestsTheTwoMostUsedAppsNotFavouriteNorRefused() {
        List<String> visible = List.of("a", "b", "c", "d", "e");
        java.util.Map<String, Integer> uses = java.util.Map.of("a", 9, "b", 2, "c", 5, "d", 7, "e", 6);
        eq(List.of("d", "e"), Favourites.suggested(visible, List.of("a"), Set.of(), k -> uses.get(k)), "most used first");
        eq(List.of("e", "c"), Favourites.suggested(visible, List.of("a"), Set.of("d"), k -> uses.get(k)), "refused ones skipped");
        eq(List.of(), Favourites.suggested(visible, List.of(), Set.of(), k -> 2), "used fewer than 3 times: not suggested");
        eq(List.of("a"), Favourites.suggested(List.of("a"), List.of(), Set.of(), k -> 3), "used exactly 3 times: suggested");
    }

    public static void testTheHintNeedsAnEmptyColumnAndALoadedAppList() {
        eq(true, Favourites.showHint(0, true), "nothing drawn, apps loaded: say how to fill it");
        eq(false, Favourites.showHint(0, false), "the list is still loading: every favourite was dropped, not missing");
        eq(false, Favourites.showHint(2, true), "something is drawn");
    }

    // Issue 276 (B4, Specifica 7): "Move up" and "Move down" go between the favourites the Home draws. API asked of the dev:
    // Favourites.canMoveUp(onFavourites, drawn, at), Favourites.canMoveDown(onFavourites, drawn, at) and
    // Favourites.moved(favs, drawn, at, by), with drawn = Favourites.positions(...) (the places in the saved list the Home
    // draws), at the pressed favourite's place in the saved list (-1: not a favourite), by -1 up or +1 down. The old
    // canMoveUp(onFavourites, at) and canMoveDown(onFavourites, at, size) go (rule 5).
    private static final List<Integer> ALL_THREE = List.of(0, 1, 2);

    public static void testMoveRowsAreOfferedOnlyOnTheFavouritesList() {
        eq(false, Favourites.canMoveUp(false, ALL_THREE, 2), "a favourite pressed in the alphabetical list: no Move up");
        eq(false, Favourites.canMoveDown(false, ALL_THREE, 0), "a favourite pressed in the alphabetical list: no Move down");
        eq(true, Favourites.canMoveUp(true, ALL_THREE, 2), "on the favourites list, not first: Move up");
        eq(true, Favourites.canMoveDown(true, ALL_THREE, 0), "on the favourites list, not last: Move down");
    }

    public static void testTheFirstFavouriteCannotGoUpAndTheLastCannotGoDown() {
        eq(false, Favourites.canMoveUp(true, ALL_THREE, 0), "first");
        eq(false, Favourites.canMoveDown(true, ALL_THREE, 2), "last");
        eq(false, Favourites.canMoveUp(true, ALL_THREE, -1), "not a favourite at all");
        eq(false, Favourites.canMoveDown(true, ALL_THREE, -1), "not a favourite at all");
    }

    public static void testMoveUpSwapsWithTheFavouriteDrawnAbove() {
        List<String> favs = List.of("a", "gone", "b");
        List<Integer> drawn = List.of(0, 2); // "gone": uninstalled, or of a paused work profile; the Home draws a, then b
        eq(true, Favourites.canMoveUp(true, drawn, 2), "b has a drawn favourite above it: Move up");
        eq(List.of("b", "gone", "a"), Favourites.moved(favs, drawn, 2, -1), "Move up on b: b and a swap, gone keeps its place");
        eq(List.of("b", "gone", "a"), Favourites.moved(favs, drawn, 0, 1), "Move down on a: the same swap");
    }

    public static void testTheLastDrawnFavouriteCannotGoDown() {
        eq(false, Favourites.canMoveDown(true, List.of(0), 0), "[a, gone]: a is the last favourite drawn, no Move down");
        eq(false, Favourites.canMoveUp(true, List.of(1), 1), "[gone, a]: a is the first favourite drawn, no Move up");
    }

    // Issue 185. API asked of the dev: Favourites.canToggle(entry), Favourites.newFolderIsFavourite(fromList).
    public static void testTheButtonPopupHasNoFavouriteToggle() {
        eq(false, Favourites.canToggle("f:button"), "spec 10: the Ganimede button's pop-up is not offered \"Add to favourites\"");
        eq(true, Favourites.canToggle("f:1733300000000"), "any other folder is");
        eq(true, Favourites.canToggle("com.app/com.app.Main"), "an app is");
    }

    public static void testANewFolderIsAFavouriteWheneverItStartsFromTheHome() {
        // spec 6 and 6b: the favourites' rows, a suggested app, an app in a folder opened from the Home and "Create pop-up
        // folder" all start from the Home (fromList false); the A-Z list never does, even for an app that is a favourite.
        eq(true, Favourites.newFolderIsFavourite(false), "started from the Home");
        eq(false, Favourites.newFolderIsFavourite(true), "started from the A-Z list");
    }

    // Issue 219 (Home istantanea). A realistic Home of the emulator's own apps, no personal data (rule 25): three apps,
    // a folder holding two more, a pinned shortcut. API asked of the dev: Favourites.phaseOneKeys(favs, folderApps),
    // folderApps keyed by folder id (Entry.folderId), the apps the first load must read before the first draw.
    private static final String CLOCK = "com.android.deskclock/com.android.deskclock.DeskClock";
    private static final String CONTACTS = "com.android.contacts/com.android.contacts.activities.PeopleActivity";
    private static final String SETTINGS = "com.android.settings/com.android.settings.Settings";
    private static final String FILES = "com.android.documentsui/com.android.documentsui.LauncherActivity";
    private static final String CAMERA = "com.android.camera2/com.android.camera.CameraLauncher";
    private static final String FOLDER = "f:1733300000000", WIFI = "s:com.android.settings|wifi|Wi-Fi";
    private static final List<String> HOME = List.of(CLOCK, FOLDER, WIFI, CONTACTS, SETTINGS);
    private static final java.util.Map<String, List<String>> FOLDERS = java.util.Map.of("1733300000000", List.of(FILES, CAMERA));

    public static void testFirstDrawKeepsAppFavouritesOfARealHome() {
        eq(List.of(FOLDER, WIFI), Favourites.shown(HOME, Set.of(), k -> Entry.kind(k) != Entry.Kind.APP),
                "today's first draw (Layout.entryExists: the folder is saved, a shortcut always exists, no app known yet): the three apps dropped");
        List<String> first = Favourites.phaseOneKeys(HOME, FOLDERS);
        eq(List.of(CLOCK, FILES, CAMERA, CONTACTS, SETTINGS), first,
                "the first load reads the favourite apps and the folder's apps, in the favourites' order, no folder or shortcut key");
        eq(HOME, Favourites.shown(HOME, Set.of(), k -> Entry.kind(k) != Entry.Kind.APP || first.contains(k)),
                "spec 4 and 8: with those apps read, the first draw has all five favourites, so all five rows enter together");
    }

    public static void testPhaseOneKeysListsEachAppOnce() {
        List<String> favs = List.of(CAMERA, FOLDER, CAMERA);
        eq(List.of(CAMERA, FILES), Favourites.phaseOneKeys(favs, FOLDERS), "an app both a favourite and in a folder is read once, where it first appears");
    }

    public static void testPhaseOneKeysWithoutAppsIsEmpty() {
        eq(List.of(), Favourites.phaseOneKeys(List.of(), java.util.Map.of()), "no favourites: nothing to read first");
        eq(List.of(), Favourites.phaseOneKeys(List.of(FOLDER, WIFI), java.util.Map.of("1733300000000", List.of(WIFI))),
                "only a folder holding a shortcut, and a shortcut: no app to read");
        eq(List.of(), Favourites.phaseOneKeys(List.of("f:gone"), FOLDERS), "a favourite folder no longer saved: no apps, no failure");
    }

    // Favourites.mostUsed (issue 161): the badge preview's four apps, and the suggestions.

    public static void testMostUsedComeFirst() {
        java.util.Map<String, Integer> uses = java.util.Map.of("a", 1, "b", 40, "c", 10, "d", 30, "e", 20);
        eq(List.of("b", "d", "e", "c"), Favourites.mostUsed(List.of("a", "b", "c", "d", "e"), uses::get, 4), "the four most used, most used first");
    }

    public static void testEquallyUsedKeepTheirOrder() {
        eq(List.of("x", "y", "z"), Favourites.mostUsed(List.of("x", "y", "z"), k -> 5, 3), "all used 5 times: as listed");
        java.util.Map<String, Integer> uses = java.util.Map.of("p", 2, "q", 7, "r", 2);
        eq(List.of("q", "p", "r"), Favourites.mostUsed(List.of("p", "q", "r"), uses::get, 3), "p and r tie: p, listed first, stays first");
    }

    public static void testAskingForMoreThanThereAreGivesThemAll() {
        java.util.Map<String, Integer> uses = java.util.Map.of("a", 1, "b", 3);
        eq(List.of("b", "a"), Favourites.mostUsed(List.of("a", "b"), uses::get, 4), "two apps, four asked: both, most used first");
        eq(List.of(), Favourites.mostUsed(List.of(), k -> 0, 4), "no apps: none");
        eq(List.of(), Favourites.mostUsed(List.of("a", "b"), uses::get, 0), "none asked: none");
    }
}
