package org.ganimede.launcher.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a switched-on feature needs allowed and is not: the "Privacy e permessi" summary and the end of a restore (issue 274). */
public final class Permissions {
    /** The titles, in English as T translates them, in the Privacy page's order. */
    public static final String HOME = "Default home app", NOTIFICATIONS = "Notification access",
            LOCK = "Accessibility (Quick Lock and button actions)", CONTACTS = "Contacts", POST = "Notifications permission",
            CALENDAR = "Calendar access";

    /** The titles of what {@code prefs} switch on that is not among {@code allowed}, on Android {@code sdk}. */
    public static List<String> missing(Map<String, ?> prefs, Set<String> allowed, int sdk) {
        List<String> out = new ArrayList<>();
        Object breaks = prefs.get("breaker_apps");
        Map<String, Boolean> needed = new java.util.LinkedHashMap<>();
        needed.put(HOME, true);
        needed.put(NOTIFICATIONS, true); // the badges, previews, media player and summary
        needed.put(LOCK, on(prefs, "quick_lock", false));
        needed.put(CONTACTS, on(prefs, "contacts_search", false));
        needed.put(POST, sdk >= 33 && breaks instanceof Set<?> s && !s.isEmpty());
        needed.put(CALENDAR, on(prefs, "event_preview", true));
        needed.forEach((title, need) -> { if (need && !allowed.contains(title)) out.add(title); });
        return out;
    }

    private static boolean on(Map<String, ?> prefs, String key, boolean fallback) {
        return prefs.get(key) instanceof Boolean b ? b : fallback;
    }

    private Permissions() {}
}
