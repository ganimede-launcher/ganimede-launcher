package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Issue 274, Specifica point 8: what the end of a restore lists as still to allow, with the logic of "Privacy e permessi"
 * (SettingsPerms.missing, brought to core). Expected API: Permissions.missing(Map<String, ?> prefs, Set<String> allowed, int sdk),
 * the English titles the Privacy page shows, in its order; {@code allowed} names what the phone allows now by those titles.
 */
public class PermissionsTest {
    private static final String HOME = "Default home app", NOTIFICATIONS = "Notification access",
            LOCK = "Accessibility (Quick Lock and button actions)", CONTACTS = "Contacts", POST = "Notifications permission",
            CALENDAR = "Calendar access";
    private static final Set<String> EVERYTHING = Set.of(HOME, NOTIFICATIONS, LOCK, CONTACTS, POST, CALENDAR);

    /** Every switch that needs a permission on: the user's restored Home with the next event shown. */
    private static Map<String, Object> allOn() {
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("quick_lock", true);
        prefs.put("contacts_search", true);
        prefs.put("breaker_apps", Set.of("org.ganimede.fixture/org.ganimede.fixture.Open"));
        prefs.put("event_preview", true);
        return prefs;
    }

    private static Set<String> allBut(String... missing) {
        Set<String> out = new java.util.HashSet<>(EVERYTHING);
        for (String m : missing) out.remove(m);
        return out;
    }

    /** Issue 290 D1: a restored button whose tap takes a screenshot needs accessibility, even with Quick Lock off. */
    public static void testAButtonScreenshotNeedsTheAccessibilityService() {
        eq(List.of(LOCK), Permissions.missing(Map.of("fab", true, "fab_tap", "screenshot", "quick_lock", false), allBut(LOCK), 35),
                "button on, tap = screenshot, Quick Lock off, accessibility not allowed: \"Accessibility\" is listed");
    }

    /** Issue 290 D1: each of the five actions Actions.run asks the service for, on any of the four gestures, lists it. */
    public static void testEveryServiceActionOnEveryButtonGestureListsAccessibility() {
        for (String gesture : List.of("fab_tap", "fab_double", "fab_triple", "fab_long"))
            for (String action : List.of("quick_settings", "screenshot", "lock", "recents", "power"))
                eq(List.of(LOCK), Permissions.missing(Map.of("fab", true, gesture, action, "quick_lock", false), allBut(LOCK), 35),
                        gesture + " = " + action + " with the button on lists accessibility");
    }

    /** Issue 290 D1: the button off, an action without the service, or the service allowed: nothing listed. */
    public static void testAButtonActionNeedsTheServiceOnlyWhenItUsesIt() {
        eq(List.of(), Permissions.missing(Map.of("fab", false, "fab_tap", "screenshot", "quick_lock", false), allBut(LOCK), 35),
                "a switched-off button needs nothing");
        eq(List.of(), Permissions.missing(Map.of("fab_tap", "screenshot", "quick_lock", false), allBut(LOCK), 35),
                "no \"fab\" saved: the button is off by default");
        for (String action : List.of("none", "popup", "shade", "media", "camera", "torch", "search"))
            eq(List.of(), Permissions.missing(Map.of("fab", true, "fab_tap", action, "quick_lock", false), allBut(LOCK), 35),
                    action + " needs no accessibility");
        eq(List.of(), Permissions.missing(Map.of("fab", true, "fab_tap", "screenshot", "quick_lock", false), EVERYTHING, 35),
                "accessibility already allowed is never listed");
    }

    public static void testAfterARestoreTheMissingAccessesAreListed() {
        eq(List.of(NOTIFICATIONS), Permissions.missing(allOn(), allBut(NOTIFICATIONS), 35),
                "no notification access (the badges need it): \"Notification access\" is listed");
        eq(List.of(CALENDAR), Permissions.missing(allOn(), allBut(CALENDAR), 35),
                "\"Show the next event\" on without the calendar permission: \"Calendar access\" is listed");
        eq(List.of(), Permissions.missing(allOn(), EVERYTHING, 35), "everything allowed: nothing listed, the message has no list");
    }

    public static void testANewPhoneListsEverythingInThePrivacyPagesOrder() {
        eq(List.of(HOME, NOTIFICATIONS, LOCK, CONTACTS, POST, CALENDAR), Permissions.missing(allOn(), Set.of(), 35),
                "a cleared phone after a restore: each access a switched-on feature needs, as the Privacy page orders them");
    }

    public static void testOnlyWhatASwitchedOnFeatureNeedsIsListed() {
        Map<String, Object> off = new HashMap<>(Map.of("quick_lock", false, "contacts_search", false, "breaker_apps", Set.of(),
                "event_preview", false));
        eq(List.of(HOME, NOTIFICATIONS), Permissions.missing(off, Set.of(), 35),
                "Quick Lock, contact search, break reminders and the next event off: only the home app and notification access");
        eq(List.of(HOME, NOTIFICATIONS, CALENDAR), Permissions.missing(Map.of(), Set.of(), 35),
                "nothing saved: the next event is on by default, so its calendar access is listed");
    }

    public static void testTheNotificationsPermissionExistsFromAndroid13() {
        eq(List.of(), Permissions.missing(allOn(), allBut(POST), 32), "Android 12: no notifications permission to ask for");
        eq(List.of(POST), Permissions.missing(allOn(), allBut(POST), 33), "Android 13: break reminders need it");
    }
}
