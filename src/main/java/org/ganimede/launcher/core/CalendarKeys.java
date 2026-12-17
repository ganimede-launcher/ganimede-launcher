package org.ganimede.launcher.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The hidden calendars ("cal_hidden") by account and name, the same on any phone (issue 276), not by the provider's row id,
 * which is good only on the phone that gave it.
 */
public final class CalendarKeys {
    /**
     * ACCOUNT_NAME and CALENDAR_DISPLAY_NAME (either may be null), each as its length and text, hashed (Safe.sha256): never two
     * calendars' key, never a number, and no account (an e-mail address) readable in the prefs or the backup file.
     */
    public static String key(String account, String name) {
        return Safe.sha256(part(account) + part(name));
    }

    private static String part(String s) {
        return s == null ? "-" : s.length() + ":" + s;
    }

    /** The hidden ones with an old id of a calendar on the phone ({@code keys}: id to key) as its key; anything else as it is. */
    public static Set<String> migrated(Set<String> hidden, Map<Long, String> keys) {
        Set<String> out = new HashSet<>();
        for (String h : hidden) {
            String key = null;
            try { key = keys.get(Long.valueOf(h)); } catch (NumberFormatException aKeyAlready) { /* kept */ }
            out.add(key == null ? h : key);
        }
        return out;
    }

    /** The ids of the phone's calendars ({@code keys}: id to key) to leave out: every one whose key is hidden. */
    public static Set<Long> hiddenIds(Set<String> hidden, Map<Long, String> keys) {
        Set<Long> out = new HashSet<>();
        keys.forEach((id, key) -> { if (hidden.contains(key)) out.add(id); });
        return out;
    }

    /** The rows of a list of calendars ({@code accounts} and {@code names} in the same order): the name, and the account too when another calendar has that name. */
    public static List<String> shown(List<String> accounts, List<String> names) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i), account = accounts.get(i);
            out.add(account != null && names.indexOf(name) != names.lastIndexOf(name) ? name + " · " + account : name);
        }
        return out;
    }

    private CalendarKeys() {}
}
