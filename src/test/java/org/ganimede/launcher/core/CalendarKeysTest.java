package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Issue 276 (N4, Specifica 1 and 8): the hidden calendars ("cal_hidden") are saved by account and name, not by the provider's
 * row id, which is only good on the phone that gave it. API asked of the dev, in core/CalendarKeys:
 * <ul>
 * <li>{@code String key(String account, String name)}: ACCOUNT_NAME and CALENDAR_DISPLAY_NAME (either may be null), joined
 * without ambiguity;</li>
 * <li>{@code Set<String> migrated(Set<String> hidden, Map<Long, String> keys)}: an old numeric id of a calendar on the phone
 * becomes its key, anything else stays; {@code keys} the phone's calendars, id to key;</li>
 * <li>{@code Set<Long> hiddenIds(Set<String> hidden, Map<Long, String> keys)}: the ids of the calendars to leave out.</li>
 * <li>{@code List<String> shown(List<String> accounts, List<String> names)}: the rows of "Calendari da mostrare", one per
 * calendar in the same order: its name, with its account too when another calendar has the same name (lot 276, item 4).</li>
 * </ul>
 * Invented accounts and names, no personal data.
 */
public class CalendarKeysTest {
    private static final String ME = "persona@example.org", OTHER = "altra@example.org";

    public static void testTheSameAccountAndNameGiveTheSameKeyOnAnyPhone() {
        Set<String> hidden = Set.of(CalendarKeys.key(ME, "Lavoro")); // hidden on the first phone, where it is calendar 3
        eq(Set.of(3L), CalendarKeys.hiddenIds(hidden, Map.of(3L, CalendarKeys.key(ME, "Lavoro"), 4L, CalendarKeys.key(ME, "Casa"))),
                "first phone: Lavoro, calendar 3, is hidden");
        eq(Set.of(17L), CalendarKeys.hiddenIds(hidden, Map.of(3L, CalendarKeys.key(ME, "Casa"), 17L, CalendarKeys.key(ME, "Lavoro"))),
                "restored on another phone, where Lavoro is calendar 17 and 3 is Casa: Lavoro is hidden, Casa is not");
        yes(!CalendarKeys.key(ME, "Lavoro").equals(CalendarKeys.key(OTHER, "Lavoro")), "another account's Lavoro: another key");
        yes(!CalendarKeys.key(ME, "Lavoro").equals(CalendarKeys.key(ME, "Casa")), "another name: another key");
        for (String sep : new String[]{"\n", "\t", "|", "/", ":", ";", ",", "#", "@", ".", " ", "\\", "\u0000", "\u001F", "⁣", "%"})
            yes(!CalendarKeys.key("x" + sep, "y").equals(CalendarKeys.key("x", sep + "y")),
                    "\"" + sep + "\" at the end of the account or at the start of the name: two keys");
    }

    public static void testACalendarWithoutANameHasAKeyOfItsOwn() {
        eq(CalendarKeys.key(ME, null), CalendarKeys.key(ME, null), "a calendar the provider gives no name keeps one key");
        yes(!CalendarKeys.key(ME, null).equals(CalendarKeys.key(ME, "null")), "no name is not the name \"null\"");
        yes(!CalendarKeys.key(null, "Lavoro").equals(CalendarKeys.key("null", "Lavoro")), "no account is not the account \"null\"");
    }

    public static void testAnOldNumericIdBecomesTheKeyOfItsCalendar() {
        Map<Long, String> phone = Map.of(3L, CalendarKeys.key(ME, "Lavoro"), 5L, CalendarKeys.key(ME, "Casa"));
        eq(Set.of(CalendarKeys.key(ME, "Lavoro"), "99"), CalendarKeys.migrated(Set.of("3", "99"), phone),
                "3 is Lavoro on this phone: its key; 99 is no calendar here: kept as it is");
        eq(Set.of(CalendarKeys.key(ME, "Casa")), CalendarKeys.migrated(Set.of(CalendarKeys.key(ME, "Casa")), phone),
                "a key already: unchanged");
        String looksLikeAnId = CalendarKeys.key("", "3");
        eq(Set.of(looksLikeAnId), CalendarKeys.migrated(Set.of(looksLikeAnId), phone),
                "the key of a calendar named \"3\" is never read as the old id 3");
        eq(Set.of(), CalendarKeys.migrated(Set.of(), phone), "nothing hidden: nothing");
    }

    public static void testAHiddenKeyHidesEveryCalendarWithThatAccountAndName() {
        Map<Long, String> phone = Map.of(3L, CalendarKeys.key(ME, "Lavoro"), 17L, CalendarKeys.key(ME, "Lavoro"),
                5L, CalendarKeys.key(ME, "Casa"), 8L, CalendarKeys.key(OTHER, "Lavoro"));
        eq(Set.of(3L, 17L), CalendarKeys.hiddenIds(Set.of(CalendarKeys.key(ME, "Lavoro")), phone),
                "both of the account's calendars named Lavoro are left out; Casa and the other account's Lavoro are shown");
        eq(Set.of(), CalendarKeys.hiddenIds(Set.of(), phone), "nothing hidden: every calendar shown");
        eq(Set.of(), CalendarKeys.hiddenIds(Set.of("99"), phone), "an old id of no calendar here hides nothing");
    }

    /**
     * Lot 276, item 1: "cal_hidden" (in the prefs and in the backup file) never holds an account name (an e-mail address) or
     * a calendar's name readable. The key is the lowercase hex SHA-256 of the UTF-8 bytes of the account and the name, each
     * as length:text ("-" for none): the same bytes on any phone give the same key. Expected values from sha256sum.
     */
    public static void testTheKeyIsTheSha256OfAccountAndNameWithNeitherReadable() {
        String key = CalendarKeys.key(ME, "Lavoro");
        eq("4c9d70b06e5b4ae00fa60a2eaa6315848428f7471eeeb8a27a78fc71af8c5720", key,
                "the key of persona@example.org's Lavoro: SHA-256 of \"19:persona@example.org6:Lavoro\", the same on any phone");
        eq("1cf72864ce600bee096ee1d61d275285df4c42c3be7533e302e673779be5d9e7", CalendarKeys.key(ME, "Città"),
                "a name past ASCII is hashed as its UTF-8 bytes, as on any phone whatever its default charset");
        eq("af52f18c3a4ad0a91659f25a437fcb312c2d8947ac4cd6ab85f9d172225eb910", CalendarKeys.key(ME, null),
                "a calendar without a name: SHA-256 of \"19:persona@example.org-\"");
        yes(key.matches("[0-9a-f]{64}"), "the key is 64 lowercase hex digits: " + key);
        for (String part : new String[]{ME, "persona", "example.org", "Lavoro"})
            yes(!key.contains(part), "the key does not show \"" + part + "\": " + key);
    }

    /** Lot 276, item 4: two calendars with the same name on two accounts are told apart in "Calendari da mostrare". */
    public static void testARepeatedNameShowsItsAccount() {
        List<String> rows = CalendarKeys.shown(List.of(ME, OTHER, ME), List.of("Lavoro", "Lavoro", "Casa"));
        eq(3, rows.size(), "one row per calendar");
        yes(rows.get(0).contains("Lavoro") && rows.get(0).contains(ME), "the first Lavoro says its name and its account: " + rows.get(0));
        yes(rows.get(1).contains("Lavoro") && rows.get(1).contains(OTHER), "the other account's Lavoro says its name and its account: " + rows.get(1));
        yes(!rows.get(0).equals(rows.get(1)), "the two Lavoro rows differ: " + rows);
        eq("Casa", rows.get(2), "a name nobody else has: the name alone");
        eq(List.of("Lavoro", "Casa"), CalendarKeys.shown(List.of(ME, OTHER), List.of("Lavoro", "Casa")), "no name repeated: the names alone");
    }
}
