package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

public class BackupTest {
    /** Issue 293 G5: SettingsBackup untags, migrates, then validates each restored value in this order. */
    public static void testARestoredLabelScaleStaysWithinTheSettingsRange() {
        Object restored = Backup.older("label_scale", Backup.untag("i", 300));
        eq(150, restored, "restored label_scale=300 must clamp to the Settings maximum");
        yes(Backup.fits("label_scale", restored), "the clamped label scale is accepted by restore");
    }

    public static void testARestoredLabelScaleRespectsTheSettingsMinimum() {
        eq(60, Backup.older("label_scale", Backup.untag("i", 25)), "restored label_scale=25 must clamp to the Settings minimum");
    }

    public static void testARestoredColumnHeightStaysWithinTheSettingsRange() {
        eq(95, Backup.older("list_apps_h", Backup.untag("i", 100)), "restored list_apps_h=100 must clamp to the Settings maximum");
    }

    public static void testARestoredColumnHeightRespectsTheSettingsMinimum() {
        eq(20, Backup.older("list_apps_h", Backup.untag("i", 5)), "restored list_apps_h=5 must clamp to the Settings minimum");
    }

    public static void testRestoringValuesInsideTheSettingsRangesKeepsThem() {
        for (int value : new int[]{60, 100, 150}) eq(value, Backup.older("label_scale", value), "a reachable label scale stays");
        for (int value : new int[]{20, 50, 95}) eq(value, Backup.older("list_apps_h", value), "a reachable column height stays");
    }

    public static void testTheWidgetPanelSwitchTravelsAndRestoresAsABoolean() {
        String key = Preferences.WIDGET_PANEL_KEY;
        eq("b", Backup.typeOf(key), "the widget panel switch is a known boolean preference");
        yes(Backup.travels(key) && Backup.restorable(key), "both enabled and disabled survive backup and restore");
        for (boolean enabled : new boolean[]{false, true}) {
            yes(Backup.fits(key, enabled), "a boolean value is accepted");
            Object restored = Backup.untag(Backup.tag(enabled), enabled);
            eq(enabled, Preferences.widgetPanelEnabled(Map.of(key, restored)), "restored choice controls the panel");
        }
        yes(!Backup.fits(key, "false") && !Backup.fits(key, 0), "text and numbers are not a switch");
    }

    public static void testTheCalendarSectionLookTravelsInItsRanges() {
        for (String k : new String[]{EventList.BACKGROUND_KEY, EventList.ALPHA_KEY}) {
            eq("i", Backup.typeOf(k), k + " is a number");
            yes(Backup.restorable(k), k + " comes back from a file");
        }
        yes(Backup.fits(EventList.ALPHA_KEY, 0) && Backup.fits(EventList.ALPHA_KEY, 100), "opacity 0 and 100 are accepted");
        yes(!Backup.fits(EventList.ALPHA_KEY, 101) && !Backup.fits(EventList.ALPHA_KEY, -1), "opacity 101 and -1 are refused");
        yes(!Backup.fits(EventList.ALPHA_KEY, "50"), "opacity as text is refused");
    }

    /** Issue 252 D16b: the player's look travels as the Agenda's does: four numbers (colours), the opacity 0-100. */
    public static void testThePlayersLookTravelsInItsRanges() {
        for (String k : new String[]{MediaLayout.BACKGROUND_KEY, MediaLayout.ALPHA_KEY, MediaLayout.TEXT_KEY, MediaLayout.OUTLINE_KEY}) {
            eq("i", Backup.typeOf(k), k + " is a number");
            yes(Backup.restorable(k), k + " comes back from a file");
        }
        yes(Backup.fits(MediaLayout.ALPHA_KEY, 0) && Backup.fits(MediaLayout.ALPHA_KEY, 100), "opacity 0 and 100 are accepted");
        yes(!Backup.fits(MediaLayout.ALPHA_KEY, 101) && !Backup.fits(MediaLayout.ALPHA_KEY, -1), "opacity 101 and -1 are refused");
        yes(!Backup.fits(MediaLayout.ALPHA_KEY, "50"), "opacity as text is refused");
    }

    /**
     * Issue 268 point 13: the notification panel's look (Settings › Notifiche) travels as the Agenda's: background colour and
     * opacity 0-100, plus its text size 60-150 % as the app names'. Settings, not Customize: Customize's Undo leaves them alone.
     */
    public static void testTheNotificationPanelsLookTravelsInItsRanges() {
        for (String k : new String[]{"notif_bg", "notif_alpha", "notif_text"}) {
            eq("i", Backup.typeOf(k), k + " is a number");
            yes(Backup.restorable(k) && Backup.travels(k), k + " is written to a backup and comes back from it");
            yes(!Preferences.UNDO_KEYS.contains(k), k + " is a setting of Settings, not of Customize's Undo");
        }
        yes(Backup.fits("notif_bg", 0) && Backup.fits("notif_bg", 0xFFE01010), "Automatico (0) and a chosen colour come back");
        yes(Backup.fits("notif_alpha", 0) && Backup.fits("notif_alpha", 100), "opacity 0 and 100 are accepted");
        yes(!Backup.fits("notif_alpha", 101) && !Backup.fits("notif_alpha", -1), "opacity 101 and -1 are refused");
        yes(Backup.fits("notif_text", 60) && Backup.fits("notif_text", 150), "text size 60 % and 150 % are accepted");
        yes(!Backup.fits("notif_text", 55) && !Backup.fits("notif_text", 155), "text size 55 % and 155 % are refused");
        yes(!Backup.fits("notif_alpha", "50"), "opacity as text is refused");
    }

    public static void testTypesByKeyAndPrefix() {
        eq("set", Backup.typeOf("hidden"), "a set");
        eq("set", Backup.typeOf("unsuggested"), "apps explicitly removed from favourites travel as a set");
        eq("b", Backup.typeOf("notif_preview"), "the preview under favourites travels with the backup");
        eq("s", Backup.typeOf("rn:com.a/.Main"), "a renamed app");
        eq("s", Backup.typeOf("icon:f:12"), "a picked icon");
        eq("s", Backup.typeOf("folder:12"), "a folder");
        eq("s", Backup.typeOf("themed_shape"), "the tinted icon plate travels with the theme");
        eq("s", Backup.typeOf("icon_shape"), "an old backup's icon shape still comes back");
        for (String k : new String[]{"icon_glyph", "icon_container", "icon_fill", "icon_color"}) {
            eq("s", Backup.typeOf(k), k + " travels with the backup");
        }
        for (String k : IconLook.LEGACY) yes(Backup.restorable(k) && !Backup.travels(k), k + " is read from an old backup, never written to a new one");
        eq("i", Backup.typeOf("folder_bg"), "default folder background colour");
        eq("i", Backup.typeOf("folder_alpha"), "default folder background opacity");
        eq("i", Backup.typeOf("folder_cols"), "default folder columns");
        eq("i", Backup.typeOf("folder_icon"), "default size of the icons inside folders");
        eq("i", Backup.typeOf("m_line_x"), "line horizontal position");
        eq("i", Backup.typeOf("m_line_y"), "line vertical position");
        eq(null, Backup.typeOf("stack"), "this phone's widgets never come back");
        yes(Backup.restorable("fav") && !Backup.restorable("weather_json"), "only known keys come back");
    }

    public static void testValuesMustHaveTheirType() {
        yes(Backup.fits("clock24", true), "boolean");
        yes(!Backup.fits("clock24", "true"), "text for a switch");
        yes(Backup.fits("fab_y", 0.5f) && !Backup.fits("fab_y", 0.5d), "only a float");
        yes(!Backup.fits("fab_y", Float.NaN) && !Backup.fits("fab_y", Float.POSITIVE_INFINITY), "no NaN or infinity");
        yes(Backup.fits("hidden", Set.of("a")), "a set");
        yes(!Backup.fits("nope", 1), "unknown key");
    }

    public static void testNumbersStayInTheirRange() {
        yes(Backup.fits("accent", -4_000_000), "numbers without a range");
        assertSettingsRange("label_scale", Preferences.LABEL_SCALE_MIN, Preferences.LABEL_SCALE_MAX);
        yes(Backup.fits("fav_gap", 0) && Backup.fits("fav_gap", 32) && !Backup.fits("fav_gap", 33), "spacing between favourites");
    }

    public static void testColumnHeightValidationHasExactlyTheSettingsLimits() {
        assertSettingsRange("list_apps_h", Preferences.COLUMN_HEIGHT_MIN, Preferences.COLUMN_HEIGHT_MAX);
    }

    private static void assertSettingsRange(String key, int min, int max) {
        yes(Backup.fits(key, min) && Backup.fits(key, max), key + " accepts both Settings limits");
        yes(!Backup.fits(key, min - 1), key + " RANGES minimum must equal the Settings minimum " + min);
        yes(!Backup.fits(key, max + 1), key + " RANGES maximum must equal the Settings maximum " + max);
    }

    /** Every number the home screen sizes things by: key, lowest and highest value kept. */
    private static final Object[][] LIMITS = {
        {"icon_size", 20, 80},
        {"alpha_size", 10, 20}, {"label_scale", Preferences.LABEL_SCALE_MIN, Preferences.LABEL_SCALE_MAX}, {"clock_dp", 40, 160}, {"clock_dp_chosen", 40, 160},
        {"list_apps_h", Preferences.COLUMN_HEIGHT_MIN, Preferences.COLUMN_HEIGHT_MAX}, {"dim", 0, 95}, {"dim_home", 0, 95}, {"blur_home", 0, 100}, {"blur", 0, 100},
        {"fav_gap", 0, 32}, {"folder_alpha", 0, 100}, {"folder_cols", 1, 5},
        {"folder_icon", 20, 80}, {"m_clock_x", 0, 4000}, {"m_clock_y", 0, 4000}, {"m_alpha_y", 0, 4000}};

    /** An Integer for a number setting; a table row of another type would make restore throw ClassCastException. */
    public static void testEveryLimitedSettingIsANumberWithItsOwnLimits() {
        for (Object[] row : LIMITS) {
            String k = (String) row[0];
            int lo = (Integer) row[1], hi = (Integer) row[2];
            eq("i", Backup.typeOf(k), k + " is read as a number");
            yes(Backup.fits(k, lo) && Backup.fits(k, hi), k + " keeps both edges " + lo + ".." + hi);
            yes(!Backup.fits(k, lo - 1) && !Backup.fits(k, hi + 1), k + " refuses just outside " + lo + ".." + hi);
        }
    }

    public static void testFolderLookNumbersStayInTheirRanges() {
        yes(Backup.fits("folder_bg", 0) && Backup.fits("folder_bg", 0xFFE01010),
                "automatic and explicit folder colours are integers");
        yes(!Backup.fits("folder_bg", "red"), "a folder colour is not text");
        yes(Backup.fits("folder_alpha", 0) && Backup.fits("folder_alpha", 100)
                && !Backup.fits("folder_alpha", -1) && !Backup.fits("folder_alpha", 101),
                "folder opacity is from zero to one hundred percent");
        yes(Backup.fits("folder_cols", 1) && Backup.fits("folder_cols", 5)
                && !Backup.fits("folder_cols", 0) && !Backup.fits("folder_cols", 6),
                "a folder has from one to five columns");
    }

    /**
     * Issue 197, Specifica 8: "Righe" goes up to the rows that fit the screen, no fixed 10, so a backup keeps them. A tablet in
     * portrait (window 1280 dp, usable 1230: L = 922 + 128 = 1050, less the 24 dp margin and about 100 fixed: 926 dp) with
     * 48 dp rows holds 19 rows; the restored phone cuts them to its own room (FolderLook.folderHeight).
     */
    public static void testFolderRowsTravelPastTheOldCapOfTen() {
        yes(Backup.fits("folder_rows", 0), "0, Automatico, comes back");
        yes(Backup.fits("folder_rows", 11), "11 rows, past the first round's 10, come back");
        yes(Backup.fits("folder_rows", 19), "a tablet's 19 rows come back");
        yes(!Backup.fits("folder_rows", -1), "a negative row count is refused");
    }

    public static void testWidgetPanelLookTravelsWithTheBackupInItsRanges() {
        eq("i", Backup.typeOf("panel_bg"), "the panel's background colour");
        eq("i", Backup.typeOf("panel_alpha"), "the panel's background opacity");
        yes(Backup.fits("panel_bg", 0) && Backup.fits("panel_bg", 0xFFE01010) && !Backup.fits("panel_bg", "red"),
                "automatic and explicit panel colours are integers");
        yes(Backup.fits("panel_alpha", 0) && Backup.fits("panel_alpha", 100)
                && !Backup.fits("panel_alpha", -1) && !Backup.fits("panel_alpha", 101),
                "panel opacity is from zero to one hundred percent");
        yes(Backup.restorable("panel_bg") && Backup.travels("panel_alpha"), "both come back from a file");
    }

    /** Issue 273: the Suggestions switch is this phone's consent: never in a file, a theme or Customize's undo. */
    public static void testTheSuggestionsSwitchNeverTravels() {
        yes(!Backup.travels("web_suggestions"), "not written to a backup file");
        yes(!Backup.restorable("web_suggestions"), "not taken from someone else's file");
        yes(!List.of(Preferences.THEME_KEYS).contains("web_suggestions"), "not in a pasted theme");
        yes(!Preferences.UNDO_KEYS.contains("web_suggestions"), "not undone by Customize");
    }

    public static void testARestoreKeepsThisPhonesSuggestionsSwitch() {
        eq(Map.of("web_suggestions", true), Backup.kept(Map.of("web_suggestions", true)), "the consent given on this phone stays");
        eq(Map.of(), Backup.kept(Map.of("web_suggestions", "true")), "a value that is not a switch is not carried over");
    }

    /** Issue 278 (S3): the photo engine sends photos to a non-free service once its dialog is accepted: this phone's consent, never in a file. */
    public static void testThePhotoEngineNeverTravels() {
        yes(!Backup.travels("photo_engine"), "not written to a backup file");
        yes(!Backup.restorable("photo_engine"), "not taken from a file: only the «Motore foto» dialog turns it on");
    }

    public static void testARestoreKeepsThisPhonesPhotoEngine() {
        eq(Map.of("photo_engine", "Google Lens"), Backup.kept(Map.of("photo_engine", "Google Lens")),
                "the engine accepted on this phone stays through the restore's clear()");
        eq(Map.of(), Backup.kept(Map.of("photo_engine", 3)), "a value that is not text is not carried over");
    }

    // Issue 278 (S4). API asked of the dev: Backup.kept(old, restored), this phone's own state kept through a restore of the
    // file's values; Backup.kept(old) is kept(old, old). The Suggestions switch stays on only while what is typed still goes
    // to the service its consent named (WebSuggest.source); no engine, on the phone or in the file, is DuckDuckGo.

    public static void testAFileSendingSearchesElsewhereTurnsSuggestionsOff() {
        Map<String, Object> kept = Backup.kept(Map.of("web_suggestions", true, "engine", "DuckDuckGo"), Map.of("engine", "Google"));
        yes(!Boolean.TRUE.equals(kept.get("web_suggestions")),
                "consent given for DuckDuckGo, the file brings Google: what is typed would go to Google unasked, so the switch is off");
    }

    public static void testAFileSendingSearchesToTheSamePlaceKeepsSuggestions() {
        eq(true, Backup.kept(Map.of("web_suggestions", true, "engine", "DuckDuckGo"), Map.of("engine", "Perplexity")).get("web_suggestions"),
                "Perplexity's suggestions come from DuckDuckGo, the service the consent named: the switch stays on");
        eq(true, Backup.kept(Map.of("web_suggestions", true, "engine", "DuckDuckGo"), Map.of("engine", "DuckDuckGo")).get("web_suggestions"),
                "the same engine in the file: the switch stays on");
    }

    public static void testAMissingEngineIsDuckDuckGo() {
        yes(!Boolean.TRUE.equals(Backup.kept(Map.of("web_suggestions", true, "engine", "Google"), Map.of()).get("web_suggestions")),
                "consent given for Google, a file without an engine: DuckDuckGo after the restore, so the switch is off");
        eq(true, Backup.kept(Map.of("web_suggestions", true), Map.of()).get("web_suggestions"),
                "no engine on the phone nor in the file: DuckDuckGo both times, the switch stays on");
    }

    // Issue 278 (S8). API asked of the dev: Backup.themeText(CharSequence), the text «Incolla tema» parses, or null: the clip
    // item's own text (ClipData.Item.getText, null for a link or a file; never coerceToText, which reads them whole).

    public static void testAThemeIsReadOnlyFromTheClipsText() {
        eq(null, Backup.themeText(null), "a clip of a link or a file has no text: no theme, nothing read from it");
        String theme = "{\"ganimede_theme\":1,\"accent\":-5711246}";
        eq(theme, Backup.themeText(theme), "a copied theme is parsed as it is");
    }

    public static void testAPastedThemeIsAtMost64KB() {
        String limit = "x".repeat(64 * 1024);
        eq(limit, Backup.themeText(limit), "65 536 characters, the size of the longest setting a file may hold: still read");
        eq(null, Backup.themeText(limit + "x"), "one more: no theme, the text is not parsed on the main thread");
    }

    /**
     * Issue 222: launch counts, weather and summary state live in the small file (LivePrefs), which a restore never
     * clears: kept() no longer has to carry them through the clear() of the settings file.
     */
    public static void testRestoreLeavesTheLiveFileAlone() {
        eq(Map.of(), Backup.kept(Map.of("use:com.a/.Main", 7)), "a launch count is not in the settings file to keep");
        eq(Map.of(), Backup.kept(Map.of("wx", "{\"t\":20}")), "nor the weather");
        eq(Map.of(), Backup.kept(Map.of("summary_last", 123L, "summary_count", 4, "summary_held", Set.of("k|5"))), "nor the summary's timing and held notifications");
        eq(Map.of("stack", "7,9", "asked:notif", true), Backup.kept(Map.of("stack", "7,9", "asked:notif", true)),
                "panel widgets and asked permissions are still in the settings file and still kept");
    }

    /** Specification 5: a backup file of today restores as it is, and one made after the split restores on today's version. */
    public static void testBackupFormatUnchangedByTheSplit() {
        for (String k : new String[]{"use:com.a/.Main", "use:com.b/.Main#10", "wx", "summary_last", "summary_count", "summary_held"}) {
            yes(LivePrefs.isLive(k), k + " lives in the small file");
            yes(!Backup.travels(k), k + " was never written to a backup file and is not now");
            yes(!Backup.restorable(k), k + " in a file (an old version writing it by mistake) is ignored, as today");
        }
    }

    public static void testColoursHaveNoRange() {
        yes(Backup.fits("alpha_tint", 0xFFE01010) && Backup.fits("alpha_tint", 0), "any colour");
    }

    public static void testRemovedHomeWidgetLayoutSettingsCannotReturnFromABackup() {
        for (String key : new String[]{"widget_below", "list_widget_x", "list_widget_y", "list_widget_h"})
            yes(!Backup.restorable(key) && !Backup.travels(key), key + " no longer controls the Home");
    }

    public static void testTextIsAtMost64KB() {
        yes(Backup.fits("fav", "x".repeat(64 * 1024)), "the limit");
        yes(!Backup.fits("fav", "x".repeat(64 * 1024 + 1)) && !Backup.fits("rn:a/.B", "x".repeat(70_000)), "past it");
    }

    public static void testIconModelKeepsListedValues() {
        yes(!Backup.fits("icon_glyph", "cutout"), "Cutout was removed: a theme from someone else can't bring it");
        yes(Backup.fits("icon_container", "circle") && Backup.fits("icon_fill", "soft") && Backup.fits("icon_color", "text"), "listed values");
        yes(!Backup.fits("icon_color", "soft") && !Backup.fits("icon_container", "hexagon"), "unlisted values");
    }

    /** An old backup made on the Classic home: its Classic keys are skipped before they are read, so no value of theirs can fail the restore. */
    public static void testAnOldClassicBackupsClassicSettingsAreDiscarded() {
        for (String k : Preferences.CLASSIC_KEYS)
            yes(!Backup.restorable(k) && !Backup.travels(k), k + " does not come back from a file and is not written to one");
        yes(Backup.restorable("fav") && Backup.restorable("icon_size") && Backup.restorable("folder:1"), "the List's settings still do");
    }

    /** A backup made before the status bar option was removed: its key is skipped, the rest comes back, and it is not written to a new file. */
    public static void testTheRemovedHideStatusBarKeyIsSkipped() {
        yes(!Backup.restorable("hide_status_bar") && !Backup.travels("hide_status_bar"), "not restored from an old file, not written to a new one");
        yes(Backup.restorable("rotate"), "the settings beside it still travel");
    }

    /**
     * Issue 245, points b and h: a file may hold the two new choices on black; an old file's Colori is still read, so that it
     * reaches the upgrade that makes it Predefinita; a value no version wrote is refused.
     */
    public static void testButtonIconTakesTheIdentityChoices() {
        for (String today : new String[]{"default", "gray", "gray_black", "colour_black", "custom"})
            yes(Backup.fits("fab_icon", today), today + ": a choice of today comes back from a file");
        yes(Backup.fits("fab_icon", "colour"), "an old file's Colori is read, for the upgrade to make it Predefinita");
        for (String never : new String[]{"", "grey", "gray-black", "something-new"})
            yes(!Backup.fits("fab_icon", never), "“" + never + "” was written by no version: refused");
    }

    public static void testThisPhonesOwnStateSurvivesARestore() {
        Map<String, Object> old = new HashMap<>();
        old.put("stack", "7,9");
        old.put("wx", "{\"t\":20}");
        old.put("summary_last", 123L);
        old.put("summary_count", 4);
        old.put("asked:notif", true);
        old.put("fav", "a/.A");
        old.put("folder:1", "{}");
        old.put("onboarded", true);
        eq(Map.of("stack", "7,9", "asked:notif", true),
                Backup.kept(old), "panel widgets and asked permissions stay; weather and summary timing are in the small file (issue 222); the rest comes from the file");
        Map<String, Object> wrong = new HashMap<>();
        wrong.put("stack", 7);
        wrong.put("wx", true);
        wrong.put("summary_last", 1);
        wrong.put("summary_count", 1L);
        wrong.put("asked:notif", "yes");
        eq(Map.of(), Backup.kept(wrong), "a value of the wrong type is not carried over");
    }

    public static void testPanelWidgetsAndWeatherStayOffTheBackupAndFoldersAreReplaced() {
        yes(!Backup.travels("stack") && !Backup.travels("wx"), "panel widget ids and weather are not written to a backup");
        yes(Backup.travels("folder:3"), "folders are written (restore drops their widget ids)");
        yes(!Backup.kept(Map.of("folder:3", "{\"widgets\":[4]}")).containsKey("folder:3"), "this phone's folder is replaced by the file's");
        eq(List.of(4), Backup.folderWidgetIds(List.of(List.of("4"))), "and its widgets are freed");
    }

    /** Was the shell step "restore keeps this phone's stack": pages and heights, exactly as the panel stores them. */
    public static void testPanelPagesAndHeightsStayOnThisPhoneThroughARestore() {
        String stored = WidgetPages.serialize(WidgetPages.parse("101:180,103|102"));
        eq("101:180,103|102", stored, "the panel's stored form: pages by |, heights by :");
        eq(Map.of("stack", stored), Backup.kept(Map.of("stack", stored, "fav", "a/.A")), "pages and heights come through a restore untouched");
        yes(!Backup.restorable("stack") && !Backup.restorable("stack:2"), "and a file cannot bring a stack in");
    }

    public static void testFabYOutOfRangeRejected() {
        yes(Backup.fits("fab_y", 0f) && Backup.fits("fab_y", 0.5f) && Backup.fits("fab_y", 1f), "0 to 1 of the screen height");
        yes(!Backup.fits("fab_y", 1e9f) && !Backup.fits("fab_y", -0.1f) && !Backup.fits("fab_y", 1.01f), "off the screen");
    }

    public static void testIconKeyOnlyForIconPacks() {
        yes(Backup.fits("icon:f:12", "com.pack.icons|ic_phone_2"), "pack|drawable");
        yes(!Backup.fits("icon:f:12", "ic_phone") && !Backup.fits("icon:f:12", "|x") && !Backup.fits("icon:f:12", "com.a|"),
                "both halves are needed");
        yes(!Backup.fits("icon:f:12", "../x|y") && !Backup.fits("icon:f:12", "com.a|b|c") && !Backup.fits("icon:f:12", "com.a|b c"),
                "a package and a drawable name, nothing else");
    }

    /** Issue 081: an icon picked from the built-in set ("builtin:arcticons|name") travels in the backup like any other. */
    public static void testBuiltinIconPickRestored() {
        yes(Backup.fits("icon:f:12", "builtin:arcticons|okay"), "built-in set|name");
        yes(!Backup.fits("icon:f:12", "builtin:other|okay") && !Backup.fits("icon:f:12", "builtin:arcticons|a b"),
                "only the built-in set's own id, and a plain name");
    }

    public static void testOnlyRestorableSettingsAreWritten() {
        yes(!Backup.travels("asked:android.permission.X") && !Backup.travels("pending_widget_1") && !Backup.travels("icon_pack_loaded")
                && !Backup.travels("return_to_settings") && !Backup.travels("summary_last") && !Backup.travels("summary_count"),
                "this phone's bookkeeping stays home");
        yes(Backup.travels("fab_y"), "settings travel");
    }

    /** Every name of the real built-in set restores as a picked icon: a name outside \w would be dropped from a backup. */
    public static void testEveryBuiltInIconNameRestores() {
        for (String n : IconSetTest.load("src/main/assets/icons.bin").names())
            yes(Backup.fits("icon:f:12", "builtin:arcticons|" + n), "built-in icon name: " + n);
    }

    /** Issue 087: "Category icons" is a switch that travels with the backup. */
    public static void testCategoryIconsSwitchTravels() {
        eq("b", Backup.typeOf("icon_category"), "a switch");
        yes(Backup.travels("icon_category") && Backup.fits("icon_category", false) && !Backup.fits("icon_category", "x"),
                "false restores, a non-boolean is dropped");
        yes(Preferences.UNDO_KEYS.contains("icon_category"), "Customize's Undo takes it back like icon_pack");
    }

    /** Issue 249 spec 7: "Swipe down on the right for quick settings" is a switch that travels with the backup, off or on. */
    public static void testQuickSettingsSwipeSwitchTravelsAsABoolean() {
        String key = "swipe_quick_settings";
        eq("b", Backup.typeOf(key), "the quick settings swipe is a known boolean preference");
        yes(Backup.travels(key) && Backup.restorable(key), "it is written to a backup and comes back from one");
        for (boolean on : new boolean[]{false, true}) {
            yes(Backup.fits(key, on), on + " is accepted");
            Object restored = Backup.untag(Backup.tag(on), on);
            yes(Backup.fits(key, restored), on + " read back from the file is still a switch");
            eq(on, restored, on + " comes back as the same boolean");
        }
        yes(!Backup.fits(key, "true") && !Backup.fits(key, 1), "text and numbers are not a switch");
    }

    /** T3: the trust boundary of a backup file, decided in core. */
    public static void testOnlyOurFileOfVersionOneOrOlderIsAccepted() {
        yes(Backup.accepts("ganimede-launcher", 1) && Backup.accepts("ganimede-launcher", 0), "ours");
        yes(!Backup.accepts("other", 1) && !Backup.accepts(null, 1) && !Backup.accepts("ganimede-launcher", 2), "another app or a newer file");
    }

    public static void testTagsDecideTheTypeOfEachValue() {
        eq(true, Backup.untag("b", true), "switch");
        eq(12, Backup.untag("i", 12), "int");
        eq(7L, Backup.untag("l", 7), "long");
        eq(0.5f, Backup.untag("f", 0.5), "float, from the double JSON holds");
        eq("x", Backup.untag("s", "x"), "text");
        eq("zzz", Backup.untag("zzz", "zzz"), "an unknown tag is text");
        eq(Set.of("a", "b"), Backup.untag("set", List.of("a", "b")), "set");
        eq(12, Backup.untag("i", "12"), "a number written as text, as org.json reads it");
        eq(true, Backup.untag("b", "TRUE"), "a switch written as text");
        eq(false, Backup.untag("b", "false"), "a switch written as text, off");
        eq(12, Backup.untag("i", 12.9), "a fractional number keeps its whole part");
        eq(Integer.MAX_VALUE, Backup.untag("i", 1e99), "a huge number saturates; fits() then refuses it for a limited key");
        yes(!Backup.fits("icon_size", Integer.MAX_VALUE), "so a saturated number never reaches a limited setting");
        for (String bad : new String[]{"yes", "1", ""}) {
            boolean refused = false;
            try { Backup.untag("b", bad); } catch (RuntimeException e) { refused = true; }
            yes(refused, "'" + bad + "' is not a switch");
        }
        boolean threw = false;
        try { Backup.untag("i", "twelve"); } catch (RuntimeException e) { threw = true; }
        yes(threw, "a value that is not its type fails the restore");
        eq("set", Backup.tag(Set.of("a")), "tag set");
        eq("b", Backup.tag(false), "tag b");
        eq("i", Backup.tag(1), "tag i");
        eq("l", Backup.tag(1L), "tag l");
        eq("f", Backup.tag(1f), "tag f");
        eq("s", Backup.tag("x"), "tag s");
    }

    public static void testOnlyLinksThatMayTravelComeBack() {
        eq("link:Docs|https://x.org", Backup.fabLinkTravels("fab_tap", "link:Docs|https://x.org"), "a web link");
        eq(null, Backup.fabLinkTravels("fab_tap", "link:Docs|content://x/1"), "a content: link");
        eq(null, Backup.fabLinkTravels("fab_long", "link:no-separator"), "no uri part");
        eq("app:org.x", Backup.fabLinkTravels("fab_tap", "app:org.x"), "not a link at all");
        eq("link:a|content://x", Backup.fabLinkTravels("other", "link:a|content://x"), "only the fab keys");
    }

    private static Map<String, Object> roundTrip(Map<String, Object> original) {
        Map<String, Object> restored = new HashMap<>(Backup.kept(Map.of()));
        original.forEach((key, value) -> {
            if (Backup.travels(key) && Backup.restorable(key) && Backup.fits(key, value)) restored.put(key, value);
        });
        return restored;
    }

    /** Issue 184: an old backup's layout does not come back (the parts start again); its sizes come back inside today's limits. */
    public static void testAnOldBackupsLayoutIsLeftOutAndItsSizesClamped() {
        for (String k : Preferences.OLD_LAYOUT_KEYS) yes(!Backup.restorable(k), k + " is not restored");
        eq(20, Backup.older("alpha_size", 24), "the alphabet went up to 24 sp, now to 20");
        eq(12, Backup.older("alpha_size", 12), "a size inside the limits stays");
        eq(32, Backup.older("icon_size", 32), "icons 32 stay 32");
        Map<String, Object> restored = roundTrip(Map.of("m_clock_x", 24, "m_clock_y", 240, "clock_dp", 72));
        eq(Map.of("m_clock_x", 24, "m_clock_y", 240, "clock_dp", 72), restored, "a Magnets backup brings its places back");
    }

    /** Review 184 D12: a place from a file lands on the 4 dp grid, as the editor keeps it. */
    public static void testAPlaceFromAFileLandsOnTheGrid() {
        eq(8, Backup.older("m_clock_x", 7), "7 dp is 8");
        eq(240, Backup.older("m_line_y", 240), "a place on the grid stays");
    }

    /** Review 184 D6: an old file kept the icons at the old default when it had no icon size: they stay 56. */
    public static void testAnOldFileWithoutIconSizeKeepsTheOldDefault() {
        eq(Map.of("icon_size", 56), Preferences.oldDefaults(Set.of("clock_offset", "fav")), "an old layout key: an old file");
        eq(Map.of(), Preferences.oldDefaults(Set.of("clock_offset", "icon_size")), "its own size wins");
        eq(Map.of(), Preferences.oldDefaults(Set.of("m_placed", "fav")), "a Magneti file has its own");
    }

    /**
     * Issue 250 (D2): the mark of the centred player's update (m_media_centred) travels with the places it belongs to, as
     * m_placed: a new file brings it back, so its player's x is not centred a second time; an old file has none, and its x is
     * updated as on an update. A switch: on and off only.
     */
    public static void testTheCentredPlayersMarkTravelsWithThePlaces() {
        yes(Backup.travels("m_media_centred") && Backup.restorable("m_media_centred"), "written to a backup and read back");
        eq("b", Backup.typeOf("m_media_centred"), "a switch, as m_placed");
        yes(Backup.fits("m_media_centred", true) && Backup.fits("m_media_centred", false), "on and off both come back");
        yes(!Backup.fits("m_media_centred", "true") && !Backup.fits("m_media_centred", 1), "text or a number is refused");
    }

    /**
     * Issue 200, Specifica 8: the wallpaper blur ("blur_home", %), the blur switch ("blur_on") and its strength ("blur", %)
     * travel with a backup like "dim"/"dim_home" and come back with the type the app reads (the percentages' 0..100 is in LIMITS).
     */
    public static void testTheBlurSettingsTravelAndComeBackWithTheirType() {
        for (String k : new String[]{"blur_home", "blur_on", "blur"})
            yes(Backup.travels(k) && Backup.restorable(k), k + " is written to a backup and read back");
        eq("b", Backup.typeOf("blur_on"), "the blur switch is a switch");
        yes(Backup.fits("blur_on", true) && Backup.fits("blur_on", false), "on and off both come back");
        yes(!Backup.fits("blur_on", "true") && !Backup.fits("blur_on", 1), "text or a number is not the blur switch");
        yes(!Backup.fits("blur", "50") && !Backup.fits("blur_home", 50f), "a percentage as text or a fraction is refused");
    }
    /**
     * Issue 229: the button's place in dp travels like the parts' places (m_<id>_x / _y, 0 to 4000 dp: any phone up to a
     * tablet; the restoring Home brings it inside its own 4 dp edge), and an old file's side and fraction still come back.
     */
    public static void testTheButtonsPlaceTravelsInDpAndAnOldOneStillRestores() {
        for (String k : new String[]{"m_fab_x", "m_fab_y"}) {
            yes(Backup.travels(k), k + " goes into the backup");
            eq("i", Backup.typeOf(k), k + " is read back as whole dp");
            yes(Backup.fits(k, 0) && Backup.fits(k, 336) && Backup.fits(k, 4000), k + " from 0 to 4000 dp comes back");
            yes(!Backup.fits(k, -4) && !Backup.fits(k, 4001), k + " outside any Home area is refused");
            yes(!Backup.fits(k, Float.NaN) && !Backup.fits(k, 336f), k + " as NaN or a fraction is refused");
        }
        eq(Map.of("m_fab_x", 152, "m_fab_y", 372), roundTrip(Map.of("m_fab_x", 152, "m_fab_y", 372)), "a new file brings the place back");
        Map<String, Object> old = roundTrip(Map.of("fab_left", true, "fab_y", .5f));
        eq(Map.of("fab_left", true, "fab_y", .5f), old, "an old file still brings its side and fraction back");
        eq(new Magnets.Box(Magnets.BUTTON, 16, 372, 60, 60), ButtonPlace.place(old, List.of(), new Magnets.Area(400, 800),
                        new ButtonPlace.Window(0, 800, false)),
                "and the Home draws it as an old place: 16 dp from the left, .5 x 740 = 370, 372 on the grid");
    }

    // ---- issue 237: a folder's widgets are stored as "id" or "id:height"

    public static void testFolderWidgetIdsAreFreedWhateverTheirSavedHeight() {
        eq(List.of(12, 34), Backup.folderWidgetIds(List.of(List.of("12:200", "34"))),
                "a resized widget (12:200) is freed by a restore as a plain one (optInt read it as -1 and left it bound)");
        eq(List.of(12, 34, 9), Backup.folderWidgetIds(java.util.Arrays.asList(List.of("12:200", "34"), null, List.of("abc", "-1", "9"))),
                "a broken folder (null) is skipped, \"abc\" is no id, a negative one is no widget");
        eq(List.of(), Backup.folderWidgetIds(List.of()), "no folders: nothing to free");
    }

    // ---- issue 269: a file over any quantity limit is refused whole, as a broken one (the configuration stays). The limits
    // (issue's «Tetti»): 2048 keys per prefix rn:, icon:, folder:; a key of 512 characters; a set of 2048 entries; fav of
    // 1024 rows. Expected API: Backup.withinLimits(Map<String, ?> restored), asked once on the values a restore would keep.

    private static final String[] PREFIXES = {"rn:", "icon:", "folder:"};

    /** A value of the kind a restore keeps under this prefix: a name, a "pack|drawable", a folder. */
    private static Object valueOf(String prefix) {
        return prefix.equals("icon:") ? "com.pack.icons|ic_phone" : prefix.equals("folder:") ? "{\"name\":\"work\"}" : "Posta";
    }

    /** n distinct keys of one prefix: apps "com.app<i>/.Main" for rn: and icon:, folder ids for folder:. */
    private static Map<String, Object> many(String prefix, int n) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i < n; i++)
            out.put(prefix + (prefix.equals("folder:") ? String.valueOf(1733300000000L + i) : "com.app" + i + "/.Main"), valueOf(prefix));
        return out;
    }

    public static void testEachOfRnIconAndFolderKeepsUpTo2048Keys() {
        Map<String, Object> full = new HashMap<>(Map.of("icon_size", 32, "icon_pack", "com.pack.icons", "icon_category", true,
                "folder_cols", 4, "folder_alpha", 80));
        for (String p : PREFIXES) full.putAll(many(p, 2048));
        yes(Backup.withinLimits(full), "2048 renames, 2048 picked icons and 2048 folders, each prefix at its own limit, with icon_size"
                + " and folder_cols beside them (not icon: or folder: keys): the file comes back");
        for (String p : PREFIXES) {
            Map<String, Object> over = new HashMap<>(full);
            over.putAll(many(p, 2049));
            yes(!Backup.withinLimits(over), "2049 keys starting with " + p + ": the whole file is refused");
        }
    }

    public static void testAKeyIsAtMost512Characters() {
        for (String p : PREFIXES) {
            String at = p + "a".repeat(512 - p.length());
            yes(Backup.withinLimits(Map.of(at, valueOf(p))), "a " + p + " key of 512 characters comes back");
            yes(!Backup.withinLimits(Map.of(at + "a", valueOf(p))), "a " + p + " key of 513 characters: the whole file is refused");
        }
    }

    /** n app entries, as the sets of apps hold them. */
    private static Set<String> apps(int n) {
        Set<String> out = new java.util.HashSet<>();
        for (int i = 0; i < n; i++) out.add("com.app" + i + "/.Main");
        return out;
    }

    public static void testASetHoldsAtMost2048Entries() {
        for (String k : new String[]{"hidden", "summary_apps"}) {
            yes(Backup.withinLimits(Map.of(k, apps(2048))), k + " with 2048 entries comes back");
            yes(!Backup.withinLimits(Map.of(k, apps(2049))), k + " with 2049 entries: the whole file is refused");
        }
    }

    /** n favourites, one per line as Layout stores them; pinned shortcuts ("s:pkg|id|label"), which the Home keeps without asking. */
    private static String favourites(int n) {
        List<String> rows = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) rows.add("s:com.app|id" + i + "|Shortcut " + i);
        return String.join("\n", rows);
    }

    public static void testFavouritesHoldAtMost1024Rows() {
        yes(Backup.fits("fav", favourites(1025)), "1025 rows pass the check of one value (64 KB of text): only the row limit refuses them");
        yes(Backup.withinLimits(Map.of("fav", favourites(1024))), "1024 favourites, one per line: the file comes back");
        yes(!Backup.withinLimits(Map.of("fav", favourites(1025))), "1025 favourites: the whole file is refused");
    }

    /** Rule 25: the issue's test Home (5 favourites, a folder, a picked icon, a rename; no personal data) is far inside every limit. */
    public static void testTheTestHomeIsInsideTheLimits() {
        yes(Backup.withinLimits(LivePrefsTest.SETTINGS), "a real-sized backup comes back whole");
    }

    // ---- issue 269 round 2, defect 3 (with 270 point 2): an app's rename (rn:) and a folder's name come back from a file as
    // Safe.printable shows them, at most 64 characters: cut, not refused (the person's own long rename, which the Rename
    // dialog does not cap, comes back shortened); nothing printable left: no name (the app keeps its own, the folder its
    // default). Expected API: Backup.name(String fromFile), asked by the restore for each rn: value (null: the key is left out)
    // and by portableFolder for each folder's "name" (null: no name).

    public static void testARestoredNameLosesDirectionMarksAndControls() {
        eq("Posta", Backup.name("‮Posta‬"), "a right-to-left override around a rename: removed, the letters stay in their order");
        eq("Mail", Backup.name("⁧Mail⁩‏"), "an isolate and a direction mark: removed");
        eq("Banca finta", Backup.name("Banca\nfinta"), "a line break inside a name: a space, the row stays one line");
    }

    public static void testARestoredNameIsCutAt64Characters() {
        String at = "a".repeat(64);
        eq(at, Backup.name(at), "a name of 64 characters comes back whole");
        eq(at, Backup.name(at + "b"), "65 characters: cut to the first 64, the name is kept");
        yes(Backup.fits("rn:com.a/.Main", "a".repeat(64 * 1024)), "64 KB of name pass the check of one value");
        eq(at, Backup.name("a".repeat(64 * 1024)), "so 64 KB comes back as 64 characters, not measured and sorted on every row");
    }

    public static void testANameWithNothingPrintableComesBackAsNoName() {
        eq(null, Backup.name("‮‬‏"), "only direction marks: no name, the app keeps its own");
        eq(null, Backup.name(" \n\t "), "only spaces and controls: no name");
        eq(null, Backup.name(""), "an empty name: no name");
    }

    public static void testARealNameComesBackAsItIs() {
        eq("Posta", Backup.name("Posta"), "the test Home's rename (LivePrefsTest.SETTINGS, rule 25)");
        eq("work", Backup.name("work"), "the test Home's folder name");
        eq("Città e più", Backup.name("Città e più"), "accents and inner spaces stay");
        eq("بريد", Backup.name("بريد"), "a right-to-left name: its letters are not direction marks, it stays");
    }

    // ---- issue 270, defect 2 (what 269 left): the hidden apps come back from a file as Settings › Hidden apps shows an app
    // that is not on this phone, by its key ("package/class", "#serial" for another profile's). An entry with a control or
    // direction character, or longer than a key may be (512, withinLimits), names no app: left out, the others stay. Not cut
    // to 64 like a name: a real key is often longer and would no longer name its app. Expected API: Backup.appKeys(Set<String>
    // fromFile) -> the entries kept, asked by the restore for "hidden".

    public static void testHiddenAppsFromAFileKeepTheirKeysWhole() {
        String longKey = "org.example.messages/org.example.messages.ui.conversations.ConversationListActivity";
        Set<String> real = Set.of("com.a/.Main", "com.b/.Main#10", longKey, "org.example/org.example.Outer$Inner");
        eq(real, Backup.appKeys(real), "the keys the Home writes, an 84-character one and a nested class included, come back as they are");
    }

    public static void testAHiddenEntryThatIsNoAppKeyIsLeftOut() {
        Set<String> file = Set.of("com.a/.Main", "‮com.evil/.Main", "com.c/.Main\n", "com.d/.‏Main", "com.e/.M" + "a".repeat(512));
        eq(Set.of("com.a/.Main"), Backup.appKeys(file),
                "a right-to-left override, a line break, a direction mark, 513+ characters: left out; the real key stays");
    }

    // ---- issue 270, defect 1: a folder ("folder:*") and the links ("custom_shortcuts") are JSON that org.json reads by
    // recursion; text nested deep enough throws StackOverflowError, which no catch (Exception) stops, on the restore's thread
    // or later on the Home's. A restore refuses these values when their brackets ({ and [, outside JSON strings) open more
    // than 32 deep, before any parse (the whole file is parsed on the file thread, whose catch takes StackOverflowError: lot
    // 270-267, defect 4). Expected API: Backup.shallow(String json), true when no bracket opens past depth 32, itself without
    // recursion; Backup.fits refuses a deeper folder or link list.

    /** n arrays, one inside the other, closed. */
    private static String nested(int n) {
        return "[".repeat(n) + "]".repeat(n);
    }

    public static void testTextNested32DeepIsShallowEnough() {
        yes(Backup.shallow(nested(32)), "32 arrays one inside the other: the deepest a value may go");
        yes(Backup.shallow("{\"apps\":" + nested(31) + "}"), "an object around 31 nested arrays: 32 deep, it comes back");
    }

    public static void testTextNested33DeepIsRefused() {
        yes(!Backup.shallow(nested(33)), "33 nested arrays: refused");
        yes(!Backup.shallow("{\"apps\":" + nested(32) + "}"), "an object around 32 nested arrays: 33 deep, refused");
        yes(!Backup.shallow("[".repeat(1_000_000)), "a million brackets never closed (1 MB, under the file's 4 MB cap): refused, with no stack overflow of its own");
    }

    public static void testBracketsInsideAJsonStringAreText() {
        yes(Backup.shallow("{\"name\":\"" + "[".repeat(40) + "\",\"apps\":[]}"), "a folder named with 40 brackets: letters of a string, not depth");
        yes(Backup.shallow("{\"name\":\"a\\\"" + "{".repeat(40) + "\",\"apps\":[]}"), "an escaped quote does not end the name: the braces after it stay text");
    }

    public static void testTheTestHomeIsShallow() {
        String folder = (String) LivePrefsTest.SETTINGS.get("folder:1733300000000");
        yes(Backup.shallow(folder), "the test Home's folder (rule 25)");
        yes(Backup.shallow("[{\"name\":\"Wiki\",\"uri\":\"https://it.wikipedia.org/wiki/%s\"}]"), "a link list as Settings writes it");
        String file = "{\"app\":\"ganimede-launcher\",\"version\":1,\"values\":{\"folder:1733300000000\":{\"t\":\"s\",\"v\":"
                + "\"" + folder.replace("\"", "\\\"") + "\"},\"hidden\":{\"t\":\"set\",\"v\":[\"com.a/.Main\"]}},"
                + "\"images\":{\"fab_icon\":\"iVBORw0KGgo=\"}}";
        yes(Backup.shallow(file), "a whole backup file as SettingsBackup writes it: 4 deep");
    }

    public static void testADeepFolderOrLinkListDoesNotFit() {
        yes(!Backup.fits("folder:1", "{\"apps\":" + nested(32) + "}"), "a folder 33 deep: left out of the restore, before anything parses it");
        yes(!Backup.fits("custom_shortcuts", nested(33)), "a link list 33 deep: left out, before anything parses it");
        yes(Backup.fits("folder:1", (String) LivePrefsTest.SETTINGS.get("folder:1733300000000")), "the test Home's folder fits");
        yes(Backup.fits("rn:com.a/.Main", "[".repeat(40)), "a rename is plain text, never parsed: its brackets are letters");
    }

    // ---- lot 270-267, defects 1 and 3 (platform, reviewer): Android's org.json is lenient, so a hostile file can hide depth from
    // a scan that knows only double-quoted strings. It reads '...' as a string, skips /* */, // and # comments, and reads an
    // unquoted word (up to one of {}[]/\:,=;# and blanks) as a string, a " inside it included. A " that org.json reads as
    // text opens a string for the scan, and the brackets after it look like letters. Backup.shallow stays the fast refusal (the
    // catches in Layout, Sunflower and SettingsBackup.portableFolder are the guarantee, BackupNestingFlow): it must never say
    // shallow for text org.json reads deeper than 32. Our own files are strict JSON, so refusing any such trick is fine.

    public static void testDepthHiddenBehindASingleQuotedQuoteIsRefused() {
        yes(!Backup.shallow("['\"'," + nested(40) + "]"), "['\"', then 40 nested arrays: org.json reads '\"' as a string, so the arrays are 41 deep: refused");
    }

    public static void testDepthHiddenBehindACommentIsRefused() {
        yes(!Backup.shallow("/*\"*/" + nested(40)), "a /* \" */ comment, then 40 nested arrays: org.json skips the comment: refused");
        yes(!Backup.shallow("//\"\n" + nested(40)), "a // \" comment line, then 40 nested arrays: refused");
        yes(!Backup.shallow("#\"\n" + nested(40)), "a # \" comment line, then 40 nested arrays: refused");
    }

    public static void testDepthHiddenBehindAnUnquotedWordIsRefused() {
        yes(!Backup.shallow("[a\"," + nested(40) + "]"), "[a\", then 40 nested arrays: org.json reads a\" as one unquoted string: 41 deep, refused");
    }

    public static void testAFolderOrLinkListHidingItsDepthDoesNotFit() {
        yes(!Backup.fits("folder:1", "{\"name\":'\"',\"apps\":" + nested(40) + "}"), "a folder named '\"' with apps 40 deep: left out of the restore");
        yes(!Backup.fits("custom_shortcuts", "[{\"name\":'\"'}," + nested(40) + "]"), "a link list with a link named '\"' and a list 40 deep: left out");
    }

    public static void testAWaitingMoveNeitherTravelsNorOutlivesARestore() {
        String k = Preferences.PENDING_MOVE_KEY;
        yes(!Backup.travels(k), k + ": a move waiting for the panel is never written to a backup file");
        yes(!Backup.restorable(k), k + ": nor read from one");
        yes(!Backup.kept(Map.of(k, new Preferences.WaitingMove("wid", "12").stored())).containsKey(k),
                k + ": a restore drops it, as it frees the folder's widget it names");
    }


    // ---- issue 274: the widgets (provider, height, place; never an id) and the button's own image travel in the file.
    // Expected API (Specifica approvata, points 1-6), in core so the decisions are tested here:
    //   "panel_widgets": a value like "stack" with providers for ids, type "s", travels, fits;
    //   Backup.widgetsToFile(String stored, Map<Integer, String> providers): stored widgets ("id[:height]", "," and "|") with each
    //     id as its provider (ComponentName.flattenToShortString()); an id with no provider (work profile, gone) left out.
    //     A folder's "widgets" go through it as one page: String.join(",", widgets), the result split on "," for "providers".
    //   Backup.widgetsFromFile(String fromFile, List<Integer> ids): each provider, in order, as the id bound for it.
    //   Backup.widgetsWithinLimits(String panelWidgets, List<List<String>> folderProviders): the raw values, before any parsing.
    //   Backup.panel(String oldStack, Map<String, ?> restored) -> Backup.Panel(String stack, List<Integer> freed).
    //   Backup.images(String fabIcon, byte[] fabIconFile) -> Map<String, String>, the file's "images" (base64).
    //   Backup.buttonImage(Map<String, Object> values, Map<String, String> images, boolean imageOnPhone) -> Backup.ButtonImage(values,
    //     byte[] png); imageOnPhone: fab-icon.png exists on this phone (user, 12/12, lot defect 11).

    private static final String FIXTURE = "org.ganimede.fixture/.";
    private static final String FEED = FIXTURE + "FeedWidget", CHOICE = FIXTURE + "ChoiceWidget", WIDE = FIXTURE + "WideWidget",
            FIXED = FIXTURE + "FixedWidget";

    /**
     * Rule 25: the user's real Home, from their backup "semplice" (12/12) with every personal value replaced by a neutral one
     * of the same shape: 5 folders (4 among the favourites, one further down) and the button's pop-up (folder:button), the
     * button with its own image, square badges coloured by count without a bubble colour, and the panel of the user's
     * screenshot: 2 pages, the first one tall list widget. Apps, shortcuts and widgets are the e2e fixture's.
     */
    static final Map<String, Object> USERS_HOME = new HashMap<>();
    /** This phone's widget ids in that Home and their providers, as AppWidgetManager names them. */
    static final Map<Integer, String> USERS_PROVIDERS = Map.of(12, FEED, 15, CHOICE, 13, WIDE, 14, FIXED);
    /** The panel: the tall feed (648 dp, as tall as the screenshot's) alone on page 1, a widget at its natural height on page 2. */
    static final String USERS_STACK = "12:648|15";
    /** The widgets of the folder holding one (the WideWidget, resized) and of the button's pop-up (the FixedWidget, natural). */
    static final List<String> USERS_FOLDER_WIDGETS = List.of("13:200"), USERS_BUTTON_WIDGETS = List.of("14");

    static {
        String app = "\"" + FIXTURE + "Open\"", mono = "\"" + FIXTURE + "Mono\"";
        USERS_HOME.put("fav", FIXTURE + "Open\n" + FIXTURE + "Mono\nf:1001\nf:1002\nf:1003\nf:1004\n" + FIXTURE + "TwoTone\ns:fixture-shortcut\nf:1005");
        for (int f = 1001; f <= 1004; f++)
            USERS_HOME.put("folder:" + f, "{\"name\":\"Cartella " + (f - 1000) + "\",\"where\":\"fav\",\"apps\":[" + app + "," + mono + "]}");
        USERS_HOME.put("folder:1005", "{\"name\":\"Cartella 5\",\"apps\":[" + app + "]}");
        USERS_HOME.put("folder:button", "{\"name\":\"Pulsante\",\"apps\":[" + app + "," + mono + "]}");
        USERS_HOME.put("stack", USERS_STACK);
        USERS_HOME.put("fab", true);
        USERS_HOME.put("fab_icon", "custom");
        USERS_HOME.put("fab_tap", "popup");
        USERS_HOME.put("fab_double", "torch");
        USERS_HOME.put(ButtonSize.KEY, 56);
        USERS_HOME.put(BadgeLook.SHAPE_KEY, "square");
        USERS_HOME.put(BadgeLook.BY_COUNT_KEY, true);
        USERS_HOME.put(BadgeLook.BUBBLE_KEY, 0);
        USERS_HOME.put("accent", -986896);
        USERS_HOME.put("clock_style", "basic");
        USERS_HOME.put("font", "sans-serif-condensed");
        USERS_HOME.put("folder_cols", 3);
        USERS_HOME.put("folder_icon", 60);
        USERS_HOME.put("folder_bg", 1);
        USERS_HOME.put("folder_alpha", 45);
        USERS_HOME.put(WidgetPages.ALPHA_KEY, 64);
        USERS_HOME.put(WidgetPages.BACKGROUND_KEY, 0);
        USERS_HOME.put("icon_size", 40);
        USERS_HOME.put("label_scale", 80);
        USERS_HOME.put("blur_on", true);
        USERS_HOME.put("blur", 8);
        USERS_HOME.put("dim", 60);
        USERS_HOME.put("event_preview", false);
        USERS_HOME.put("contacts_search", true);
        USERS_HOME.put("lang", "it");
        USERS_HOME.put("onboarded", true);
        USERS_HOME.put("m_placed", true);
        USERS_HOME.put("m_fab_x", 312);
        USERS_HOME.put("m_fab_y", 788);
    }

    /** Rule 25, the first test of issue 274: the user's Home written to a file and read back keeps every widget in its place. */
    public static void testTheUsersRealHomeKeepsItsWidgetsThroughAFile() {
        for (Map.Entry<String, Object> e : USERS_HOME.entrySet())
            if (Backup.travels(e.getKey())) yes(Backup.fits(e.getKey(), e.getValue()), e.getKey() + " of the user's Home comes back from the file");
        yes(!Backup.travels("stack"), "the panel's ids are still not written (issue 005)");
        eq("s", Backup.typeOf("panel_widgets"), "the panel's widgets are a text value of the file");
        yes(Backup.travels("panel_widgets") && Backup.restorable("panel_widgets"), "panel_widgets is written to the file and read back");

        String panel = Backup.widgetsToFile(USERS_STACK, USERS_PROVIDERS);
        eq(FEED + ":648|" + CHOICE, panel, "the file's panel: the feed at 648 dp alone on page 1, page 2's widget at its natural height");
        yes(Backup.fits("panel_widgets", panel), "and that value comes back from the file");
        String folder = Backup.widgetsToFile(String.join(",", USERS_FOLDER_WIDGETS), USERS_PROVIDERS);
        String button = Backup.widgetsToFile(String.join(",", USERS_BUTTON_WIDGETS), USERS_PROVIDERS);
        eq(WIDE + ":200", folder, "the folder's \"providers\": the WideWidget with its 200 dp");
        eq(FIXED, button, "the button pop-up's \"providers\": the FixedWidget at its natural height");
        for (String written : new String[]{panel, folder, button})
            for (String entry : written.split("[,|]"))
                yes(WidgetPages.appWidgetId(entry) < 0, "no AppWidget id in the file (issue 005): " + entry);
        yes(Backup.widgetsWithinLimits(panel, List.of(List.of(folder), List.of(button))), "the user's widgets are far inside the limits");

        // Read back on a cleared phone: the host binds each provider in the file's order and gives it a new id.
        eq(List.of(FEED, CHOICE), WidgetPages.ids(WidgetPages.parse(panel)), "the providers to bind, in the panel's order");
        eq("21:648|22", Backup.widgetsFromFile(panel, List.of(21, 22)), "the same pages, order and heights with the new ids");
        eq("23:200", Backup.widgetsFromFile(folder, List.of(23)), "the folder gets its widget back with its height");
        eq("24", Backup.widgetsFromFile(button, List.of(24)), "the button's pop-up gets its widget back");
    }

    /** Point 2: a widget of another profile (work), or one whose provider is gone, has no provider: left out, never written as an id. */
    public static void testAWidgetWithoutAProviderIsLeftOutOfTheFile() {
        eq(FEED + ":648", Backup.widgetsToFile("12:648|99", USERS_PROVIDERS), "id 99 (work profile) is not written; its page, now empty, goes");
        eq("", Backup.widgetsToFile("", USERS_PROVIDERS), "an empty panel is written as an empty value");
        eq("", Backup.widgetsToFile("99,98", USERS_PROVIDERS), "a panel of only work widgets is written empty");
    }

    /** Point 6: at most 64 widgets in the whole file; a provider "package/class" of at most 256 characters; heights 0-4000 dp. */
    public static void testAWidgetFromAFileIsAProviderWithinTheLimits() {
        List<String> forty = java.util.Collections.nCopies(40, FEED), twentyFour = java.util.Collections.nCopies(24, WIDE);
        yes(Backup.widgetsWithinLimits(String.join(",", forty), List.of(twentyFour)), "40 in the panel and 24 in a folder: 64, the limit, come back");
        yes(!Backup.widgetsWithinLimits(String.join(",", forty) + "|" + FEED, List.of(twentyFour)), "65 widgets: the whole file is refused");
        yes(!Backup.widgetsWithinLimits("", List.of(java.util.Collections.nCopies(65, WIDE))), "65 widgets all in folders: refused too");

        String pkg = "org.example.", cls = "/.W";
        String at256 = pkg + "a".repeat(256 - pkg.length() - cls.length()) + cls;
        eq(256, at256.length(), "fixture: a provider of 256 characters");
        yes(Backup.widgetsWithinLimits(at256, List.of()), "a provider of 256 characters comes back");
        yes(!Backup.widgetsWithinLimits("a" + at256, List.of()), "257 characters: the whole file is refused");
        yes(!Backup.widgetsWithinLimits("org.example.Widget", List.of()), "no \"/\": not a provider, refused");
        yes(!Backup.widgetsWithinLimits("1234", List.of()), "only digits, an old file's AppWidget id: refused");
        yes(!Backup.widgetsWithinLimits("1234:200", List.of()), "an old id with a height: refused");
        yes(!Backup.widgetsWithinLimits("", List.of(List.of("1234"))), "an old id among a folder's providers: refused");
        yes(!Backup.widgetsWithinLimits("org.example/.W;rm", List.of()), "a character no class name has: refused");
        yes(Backup.widgetsWithinLimits("org.example/org.example.Outer$Inner", List.of()), "a nested class ($) is a real provider");

        yes(Backup.widgetsWithinLimits(FEED + ":0," + FEED + ":4000", List.of()), "heights 0 (natural) and 4000 dp come back");
        yes(!Backup.widgetsWithinLimits(FEED + ":-1", List.of()), "height -1: refused");
        yes(!Backup.widgetsWithinLimits(FEED + ":4001", List.of()), "height 4001: refused");
        yes(!Backup.widgetsWithinLimits(FEED + ":abc", List.of()), "a height that is not a number: refused");
        yes(!Backup.widgetsWithinLimits("", List.of(List.of(WIDE + ":4001"))), "a folder widget 4001 dp tall: refused");

        yes(Backup.widgetsWithinLimits(null, List.of()), "an old file, without panel_widgets and folders without providers, comes back");
        yes(Backup.widgetsWithinLimits("", List.of()), "an empty panel comes back");
        yes(!List.of(Preferences.THEME_KEYS).contains("panel_widgets"), "a pasted theme never brings widgets");
    }

    /** Point 4: an old file leaves this phone's panel alone; a file with panel_widgets replaces it and frees the old ids. */
    public static void testAnOldFileWithoutPanelWidgetsKeepsThePhonesPanel() {
        Backup.Panel old = Backup.panel("101:180,103|102", Map.of("fav", "a/.A"));
        eq("101:180,103|102", old.stack(), "a file without panel_widgets: the panel stays as it is, as today");
        eq(List.of(), old.freed(), "and none of its widgets is freed");

        Backup.Panel emptied = Backup.panel("101:180,103|102", Map.of("panel_widgets", ""));
        eq("", emptied.stack(), "a file with an empty panel_widgets: the panel is emptied");
        eq(List.of(101, 103, 102), emptied.freed(), "and its old ids are given back, to be freed after the commit");

        Backup.Panel replaced = Backup.panel("7", Map.of("panel_widgets", FEED + ":648"));
        eq("", replaced.stack(), "a file with widgets: nothing of the old panel stays until the file's are bound");
        eq(List.of(7), replaced.freed(), "the old widget is freed");
        eq(List.of(), Backup.panel(null, Map.of("panel_widgets", "")).freed(), "a phone with no panel: nothing to free");
    }

    /**
     * The issuer's bug (SettingsBackup.java:91-98, :107-108): a restore frees this phone's folder widgets, so even on the same
     * phone they were lost. With "providers" in the file, a file made on this phone gives the folder and the button's pop-up
     * their widgets back, in order and with their heights, under the ids bound for them.
     */
    public static void testARestoreOnTheSamePhoneGivesTheFoldersTheirWidgetsBack() {
        Map<Integer, String> providers = Map.of(13, WIDE, 16, CHOICE, 14, FIXED);
        String folder = Backup.widgetsToFile("13:200,16", providers), button = Backup.widgetsToFile("14", providers);
        eq(WIDE + ":200," + CHOICE, folder, "a folder's two widgets in the file, in order, the first resized");
        eq(List.of(13, 16, 14), Backup.folderWidgetIds(List.of(List.of("13:200", "16"), List.of("14"))), "the phone's old ids are freed, as today");
        eq("31:200,32", Backup.widgetsFromFile(folder, List.of(31, 32)), "the folder has its two widgets again");
        eq("33", Backup.widgetsFromFile(button, List.of(33)), "the button's pop-up has its widget again");
    }

    /** Point 5: the button's own image goes in the file's "images" (base64) and comes back as the same bytes. */
    public static void testTheButtonImageTravelsInTheFile() throws IOException {
        byte[] png = png(192, 192, false);
        Map<String, String> images = Backup.images("custom", png);
        eq(Set.of("fab_icon"), images.keySet(), "the file's \"images\" holds the button's image");
        yes(Arrays.equals(png, Base64.getDecoder().decode(images.get("fab_icon"))), "images.fab_icon is fab-icon.png's bytes in base64");
        eq(Map.of(), Backup.images("gray", png), "a drawn choice: no image in the file");
        eq(Map.of(), Backup.images("custom", null), "custom without fab-icon.png on this phone: no image in the file");

        Map<String, Object> values = new HashMap<>(Map.of("fab_icon", "custom", "fab_tap", "popup"));
        Backup.ButtonImage back = Backup.buttonImage(new HashMap<>(values), images, false);
        yes(back.png() != null && Arrays.equals(png, back.png()), "the restore gives back the same bytes to write to fab-icon.png");
        eq(values, back.values(), "fab_icon stays custom and the other values are untouched");
    }

    /** Point 5: an image from a file is a PNG of at most 256 KB and 512x512, its size read before decoding; refused: Predefinita. */
    public static void testAButtonImageFromAFileIsCheckedBeforeUse() throws IOException {
        Map<String, Object> file = new HashMap<>(Map.of("fab_icon", "custom", "fab_tap", "popup", BadgeLook.SHAPE_KEY, "square", "fav", "a/.A"));
        Map<String, Object> asDefault = new HashMap<>(file);
        asDefault.put("fab_icon", "default");
        byte[] small = png(192, 192, false);
        Map<String, byte[]> refused = new java.util.LinkedHashMap<>();
        refused.put("text, not a PNG", "not an image at all".getBytes(StandardCharsets.UTF_8));
        refused.put("a GIF", "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1));
        refused.put("only the PNG signature", Arrays.copyOf(small, 8));
        refused.put("a PNG cut inside its header", Arrays.copyOf(small, 20));
        byte[] noise = png(512, 512, true);
        yes(noise.length > 256 * 1024, "fixture: 512x512 of noise is over 256 KB (" + noise.length + " bytes)");
        refused.put("a PNG over 256 KB (512x512 of noise)", noise);
        refused.put("a PNG of 513x512", png(513, 512, false));
        refused.put("a PNG of 512x513", png(512, 513, false));
        refused.put("a header declaring 100000x100000 (a decompression bomb)", withSize(small, 100_000, 100_000));
        refused.put("a header declaring 0x192", withSize(small, 0, 192));
        refused.put("a header declaring a negative width", withSize(small, -1, 192));
        refused.put("a PNG one byte over 256 KB", padded(small, 256 * 1024 + 1));
        for (Map.Entry<String, byte[]> bad : refused.entrySet()) {
            Backup.ButtonImage back = Backup.buttonImage(new HashMap<>(file), Map.of("fab_icon", Base64.getEncoder().encodeToString(bad.getValue())), false);
            eq(null, back.png(), bad.getKey() + ": refused, nothing written to fab-icon.png");
            eq(asDefault, back.values(), bad.getKey() + ": fab_icon comes back as default, the other values as in the file");
        }
        eq(asDefault, Backup.buttonImage(new HashMap<>(file), Map.of("fab_icon", "@@@ not base64 @@@"), false).values(), "text that is not base64: default");
        eq(asDefault, Backup.buttonImage(new HashMap<>(file), Map.of(), false).values(), "custom without an image in the file (an old file), no fab-icon.png on this phone: default");

        byte[] edge = padded(small, 256 * 1024);
        eq(256 * 1024, edge.length, "fixture: a PNG of exactly 256 KB");
        yes(ImageIO.read(new java.io.ByteArrayInputStream(edge)) != null, "fixture: grown by a text chunk, still a PNG that decodes");
        yes(Arrays.equals(edge, Backup.buttonImage(new HashMap<>(file), Map.of("fab_icon", Base64.getEncoder().encodeToString(edge)), false).png()),
                "a PNG of exactly 256 KB comes back");
        byte[] largest = png(512, 512, false);
        yes(Arrays.equals(largest, Backup.buttonImage(new HashMap<>(file), Map.of("fab_icon", Base64.getEncoder().encodeToString(largest)), false).png()),
                "a PNG of 512x512 comes back");
    }

    /**
     * Review defect 5: the Specifica refuses an image that does not decode, only fab_icon back to default. A file whose header
     * is right but whose image is not there passed: written as fab-icon.png, "custom" kept, and nothing shown on the button.
     */
    public static void testAButtonImageWithARightHeaderButNoImageIsRefused() throws IOException {
        Map<String, Object> file = new HashMap<>(Map.of("fab_icon", "custom", "fab_tap", "popup", "fav", "a/.A"));
        Map<String, Object> asDefault = new HashMap<>(file);
        asDefault.put("fab_icon", "default");
        byte[] small = png(192, 192, false);
        byte[] fake = ByteBuffer.allocate(24).put(Arrays.copyOf(small, 8)).putInt(13).put("IHDR".getBytes(StandardCharsets.US_ASCII))
                .putInt(192).putInt(192).array();
        byte[] wrongCrc = small.clone();
        wrongCrc[29] ^= 0x01; // IHDR's CRC, right after its 13 bytes
        Map<String, byte[]> refused = new java.util.LinkedHashMap<>();
        refused.put("24 bytes: the signature, IHDR and its size, nothing else", fake);
        refused.put("the signature and a whole IHDR with its CRC, no IDAT and no IEND", Arrays.copyOf(small, 33));
        refused.put("a PNG without its IEND", Arrays.copyOf(small, small.length - 12));
        refused.put("a PNG whose IHDR CRC is wrong", wrongCrc);
        for (Map.Entry<String, byte[]> bad : refused.entrySet()) {
            Backup.ButtonImage back = Backup.buttonImage(new HashMap<>(file), Map.of("fab_icon", Base64.getEncoder().encodeToString(bad.getValue())), false);
            eq(null, back.png(), bad.getKey() + ": refused, nothing written to fab-icon.png");
            eq(asDefault, back.values(), bad.getKey() + ": only fab_icon comes back as default, the other values as in the file");
        }
    }

    /** Point 9, a guard green today: the user's badge look passes fits and travels; badges lost after a restore are a permission. */
    public static void testTheRealHomesBadgeLookComesBack() {
        for (String k : new String[]{BadgeLook.SHAPE_KEY, BadgeLook.BY_COUNT_KEY, BadgeLook.BUBBLE_KEY}) {
            yes(Backup.travels(k), k + " is written to the file");
            Object v = USERS_HOME.get(k);
            yes(Backup.fits(k, Backup.untag(Backup.tag(v), v)), k + " = " + v + " of the user's file comes back");
        }
        BadgeLook back = BadgeLook.read(USERS_HOME);
        eq("square", back.shape(), "square badges");
        eq(true, back.byCount(), "coloured by the number of notifications");
        eq(0, back.bubble(), "the bubble's colour Automatic");
    }

    // ---- issue 274, the lot's single list of defects (rule 22). Expected API:
    //   Backup.WIDGETS_LEFT_OUT ("widgets_left_out", type "i", 0-64, travels): how many widgets the file could not hold;
    //   Backup.leftOut(String stored, Map<Integer, String> providers): the widgets widgetsToFile leaves out (work profile, gone);
    //   Backup.stillWaiting(String waiting, String stack): the "id:provider" lines of widgets_waiting whose id the stack keeps.

    /**
     * Lot defect 3: Specifica point 2, a work-profile widget is not saved and is counted as not restored. Today widgetsToFile
     * drops it and nothing counts it: on the same phone it disappears from the panel without a word. The count travels in
     * the file, so the final message says it on this phone and on a new one.
     */
    public static void testAWorkProfileWidgetIsCountedAsNotRestored() {
        eq(1, Backup.leftOut("12:648|15|99", Map.of(12, FEED, 15, CHOICE)), "id 99 (work profile, no provider) is the one left out");
        eq(0, Backup.leftOut(USERS_STACK, USERS_PROVIDERS), "the user's panel: every widget has its provider, none left out");
        eq(0, Backup.leftOut("", USERS_PROVIDERS), "an empty panel: none");
        eq(2, Backup.leftOut("99,98", USERS_PROVIDERS), "a panel of only work widgets: both");
        yes(Backup.travels(Backup.WIDGETS_LEFT_OUT) && Backup.restorable(Backup.WIDGETS_LEFT_OUT), "the count is written and read back");
        eq("i", Backup.typeOf(Backup.WIDGETS_LEFT_OUT), "as a number");
        yes(Backup.fits(Backup.WIDGETS_LEFT_OUT, 0) && Backup.fits(Backup.WIDGETS_LEFT_OUT, 64), "0 to 64, the file's widget limit");
        yes(!Backup.fits(Backup.WIDGETS_LEFT_OUT, -1) && !Backup.fits(Backup.WIDGETS_LEFT_OUT, 65), "-1 and 65: left out of the restore");
        yes(!List.of(Preferences.THEME_KEYS).contains(Backup.WIDGETS_LEFT_OUT), "a pasted theme never brings it");
    }

    /**
     * Lot defect 5: an old file without panel_widgets keeps this phone's panel (point 4), so the widgets of it still waiting
     * as placeholders (a refused bind, a setup not done) must keep waiting: their widgets_waiting lines stay. Today the
     * restore writes only the file's new waits and the placeholders become ids with no widget, pruned.
     */
    public static void testAnOldFileKeepsThePanelsWidgetsStillWaiting() {
        String waiting = "31:org.ganimede.fixture/.SetupWidget\n32:org.ganimede.fixture/.FeedWidget";
        Backup.Panel kept = Backup.panel("31|40:300", Map.of("fav", "a/.A"));
        eq("31:org.ganimede.fixture/.SetupWidget", Backup.stillWaiting(waiting, kept.stack()),
                "the panel's placeholder 31 keeps waiting; 32 was a folder's, whose widgets an old file replaces");
        eq(waiting, Backup.stillWaiting(waiting, "31,32"), "both in the kept panel: both lines stay, in their order");
        eq("", Backup.stillWaiting(waiting, Backup.panel("31|40:300", Map.of(Backup.PANEL_WIDGETS, "")).stack()),
                "a file with panel_widgets replaces the panel: none of its waits stays");
        eq("", Backup.stillWaiting("", "31"), "nothing was waiting: nothing");
    }

    /**
     * Lot defect 11, user 12/12: an old backup with fab_icon = custom and no image restored on a phone where fab-icon.png
     * still exists keeps "custom" with that image (nothing to write); on a phone without the file it is "default".
     */
    public static void testAnOldFileWithCustomAndNoImageKeepsThePhonesOwnImage() {
        Map<String, Object> file = new HashMap<>(Map.of("fab_icon", "custom", "fab_tap", "popup"));
        Backup.ButtonImage here = Backup.buttonImage(new HashMap<>(file), Map.of(), true);
        eq(file, here.values(), "fab-icon.png is on this phone: fab_icon stays custom, the other values as in the file");
        eq(null, here.png(), "and the phone's own image is left as it is: nothing to write");
        Map<String, Object> asDefault = new HashMap<>(file);
        asDefault.put("fab_icon", "default");
        eq(asDefault, Backup.buttonImage(new HashMap<>(file), Map.of(), false).values(), "no fab-icon.png on this phone: default");
    }

    /** A real PNG (javax.imageio), of one colour or of seeded noise that does not compress. */
    private static byte[] png(int width, int height, boolean noise) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Random random = new Random(274);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) image.setRGB(x, y, noise ? random.nextInt() : 0xFF3060A0);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        yes(ImageIO.write(image, "png", out), "fixture: javax.imageio writes PNG");
        return out.toByteArray();
    }

    /** The PNG with its header (IHDR, right after the 8-byte signature) declaring another size, its CRC correct. */
    private static byte[] withSize(byte[] png, int width, int height) {
        byte[] out = png.clone();
        ByteBuffer.wrap(out, 16, 8).putInt(width).putInt(height);
        CRC32 crc = new CRC32();
        crc.update(out, 12, 17); // "IHDR" and its 13 bytes
        ByteBuffer.wrap(out, 29, 4).putInt((int) crc.getValue());
        return out;
    }

    /** The PNG grown to {@code size} bytes by a text chunk before IEND (its last 12 bytes): still a valid PNG. */
    private static byte[] padded(byte[] png, int size) {
        int data = size - png.length - 12;
        byte[] text = new byte[data];
        Arrays.fill(text, (byte) 'a');
        text[1] = 0; // keyword "a", then the text
        byte[] type = "tEXt".getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(type);
        crc.update(text);
        ByteBuffer out = ByteBuffer.allocate(size);
        out.put(png, 0, png.length - 12).putInt(data).put(type).put(text).putInt((int) crc.getValue()).put(png, png.length - 12, 12);
        return out.array();
    }
}
