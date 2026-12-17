package org.ganimede.launcher.core;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which settings a backup file or a pasted theme may bring back, and the values that are safe to keep. */
public final class Backup {
    public static final String WEATHER = "wx"; // the stored weather, never backed up
    /** The panel's widgets in a file: "stack" with each id as its provider (issue 274); never on the phone itself. */
    public static final String PANEL_WIDGETS = "panel_widgets";
    /** How many widgets the file could not hold (another profile's, or gone), said at the end of the restore. */
    public static final String WIDGETS_LEFT_OUT = "widgets_left_out";
    /** The file's widgets and the button's image (issue 274, point 6): past these the file is refused whole, the image alone. */
    private static final int MAX_WIDGETS = 64, MAX_PROVIDER = 256, MAX_HEIGHT_DP = 4000, MAX_IMAGE_BYTES = 256 * 1024, MAX_IMAGE_SIDE = 512;
    private static final java.util.regex.Pattern WIDGET = java.util.regex.Pattern.compile("([\\w.]+/[\\w.$]+)(?::(\\d{1,4}))?");
    /** The longest text a setting, or a pasted theme, may be. */
    private static final int MAX_TEXT = 64 * 1024;
    /** How deep the brackets of a file, a folder or a link list may open: org.json reads by recursion (issue 270). */
    private static final int MAX_DEPTH = 32;
    /** Numbers the home screen sizes things by: a value outside these could crash it or exhaust memory. */
    private static final Map<String, int[]> RANGES = new HashMap<>();
    /** The type each restorable setting is read as ("s" text, "b" switch, "i" number, "f", "l", "set"). */
    private static final Map<String, String> TYPES = new HashMap<>();

    static {
        int[][] r = {{Preferences.LABEL_SCALE_MIN, Preferences.LABEL_SCALE_MAX},
                {Preferences.COLUMN_HEIGHT_MIN, Preferences.COLUMN_HEIGHT_MAX}, {0, 95}, {0, 95}, {0, 100}, {0, 100}, {0, 32}};
        String[] k = {"label_scale", "list_apps_h", "dim", "dim_home", "blur_home", "blur", "fav_gap"};
        for (int i = 0; i < k.length; i++) RANGES.put(k[i], r[i]);
        RANGES.put(FolderLook.ALPHA_KEY, new int[]{0, 100});
        RANGES.put(WIDGETS_LEFT_OUT, new int[]{0, MAX_WIDGETS});
        RANGES.put(WidgetPages.ALPHA_KEY, new int[]{0, 100});
        RANGES.put(EventList.ALPHA_KEY, new int[]{0, 100});
        RANGES.put(MediaLayout.ALPHA_KEY, new int[]{0, 100});
        RANGES.put(Inbox.ALPHA_KEY, new int[]{0, 100});
        RANGES.put(Inbox.TEXT_KEY, new int[]{FolderLook.LABEL_MIN, FolderLook.LABEL_MAX});
        RANGES.put(FolderLook.COLUMNS_KEY, new int[]{1, 5});
        RANGES.put(FolderLook.ICON_KEY, new int[]{Bricks.ICON_MIN, Bricks.ICON_MAX});
        RANGES.put(FolderLook.LABEL_KEY, new int[]{0, FolderLook.LABEL_MAX});
        // Rows up to what the saving screen held (48 dp rows: fewer than 100 on any); the restoring one cuts them to its own
        RANGES.put(FolderLook.ROWS_KEY, new int[]{0, 100});
        // Where Customize puts each part (dp in the Home area, on any phone up to a tablet) and its sizes.
        for (Bricks.Spec s : Bricks.of()) {
            RANGES.put(s.kx(), new int[]{0, 4000});
            RANGES.put(s.ky(), new int[]{0, 4000});
            RANGES.put(s.ksize(), new int[]{s.smin(), s.smax()});
            TYPES.put(s.kx(), "i");
            TYPES.put(s.ky(), "i");
        }
        for (String place : new String[]{ButtonPlace.X, ButtonPlace.Y}) { // the button's place, as the parts' (issue 229)
            RANGES.put(place, new int[]{0, 4000});
            TYPES.put(place, "i");
        }
        RANGES.put(Bricks.CLOCK_CHOSEN, RANGES.get(Bricks.find("clock").ksize()));
        TYPES.put(Bricks.CLOCK_CHOSEN, "i");
        RANGES.put(IconLook.SIZE_KEY, new int[]{Bricks.ICON_MIN, Bricks.ICON_MAX});
        RANGES.put(ButtonSize.KEY, new int[]{ButtonSize.MIN, ButtonSize.MAX});
        String[] t = {
            "fav", "s", PANEL_WIDGETS, "s", WIDGETS_LEFT_OUT, "i", "hidden", "set", "unsuggested", "set", "custom_shortcuts", "s",
            "clock_style", "s", "clock24", "b", "font", "s", "text_color", "s", "accent", "i", "icon_shape", "s", "themed_shape", "s",
            FolderLook.BACKGROUND_KEY, "i", FolderLook.ALPHA_KEY, "i", FolderLook.COLUMNS_KEY, "i", FolderLook.ICON_KEY, "i",
            FolderLook.LABEL_KEY, "i", FolderLook.ROWS_KEY, "i",
            WidgetPages.BACKGROUND_KEY, "i", WidgetPages.ALPHA_KEY, "i",
            EventList.BACKGROUND_KEY, "i", EventList.ALPHA_KEY, "i",
            MediaLayout.BACKGROUND_KEY, "i", MediaLayout.ALPHA_KEY, "i", MediaLayout.TEXT_KEY, "i", MediaLayout.OUTLINE_KEY, "i",
            Inbox.BACKGROUND_KEY, "i", Inbox.ALPHA_KEY, "i", Inbox.TEXT_KEY, "i",
            Preferences.WIDGET_PANEL_KEY, "b",
            BadgeLook.SHAPE_KEY, "s", BadgeLook.BUBBLE_KEY, "i", BadgeLook.TEXT_KEY, "i", BadgeLook.BY_COUNT_KEY, "b", BadgeLook.BANDS_KEY, "s",
            "icon_size", "i", "icon_pack", "s", "icon_category", "b", "hide_labels", "b", "icon_glyph", "s", "icon_container", "s", "icon_fill", "s", "icon_color", "s",
            "label_scale", "i", "show_date", "b",
            "show_battery", "b", "show_weather", "b", "alpha_home", "b", "alpha_tint", "i", "alpha_size", "i",
            "line_size", "i", "media_size", "i", "event_size", "i", "clock_dp", "i", "left_handed", "b",
            "m_placed", "b", "m_media_centred", "b",
            "fab", "b", "fab_icon", "s", "fab_tap", "s", "fab_double", "s", "fab_triple", "s", "fab_long", "s", "fab_left", "b",
            "fab_y", "f", ButtonSize.KEY, "i", "dim", "i", "dim_home", "i", "blur_home", "i", "blur_on", "b", "blur", "i", "rotate", "b", "fahrenheit", "b", "wx_tap", "s", "agenda", "b",
            "event_preview", "b", "cal_hidden", "set", "media_player", "b", "music_on_headset", "b",
            "music_hearing_aids", "b", "music_apps", "set", "suggest", "b", "smart_sort", "b", "swipe_search", "b", "swipe_quick_settings", "b",
            "contacts_search", "b", "search_shortcuts", "b", "search_settings", "b", "engine", "s",
            "quick_lock", "b", "haptics", "b", "notif_preview", "b", "summary", "b", "summary_skip_chats", "b", "summary_silent", "b",
            "summary_apps", "set", "breaker_min", "i", "breaker_apps", "set", "lang", "s", "onboarded", "b",
            "list_apps_h", "i", "fav_gap", "i"};
        for (int i = 0; i < t.length; i += 2) TYPES.put(t[i], t[i + 1]);
    }

    /** The prefixes of per-app and per-folder keys (a rename, a picked icon, a folder): one key per entry. */
    private static final String[] PER_ENTRY = java.util.stream.Stream.concat(AppPrefs.TEXT_PREFIXES.stream(),
            java.util.stream.Stream.of("folder:")).toArray(String[]::new);

    /** The type a setting must have; per-app and per-folder keys by their prefix; null for one we don't know. */
    public static String typeOf(String k) {
        for (String p : PER_ENTRY) if (k.startsWith(p)) return "s";
        return TYPES.get(k);
    }

    /**
     * Whether a restore's values stay far inside any real Home (issue 269): past one of these limits the file is refused
     * whole, as a broken one, or every start of the Home would be slow until its data is cleared.
     */
    public static boolean withinLimits(Map<String, ?> restored) {
        int[] keys = new int[PER_ENTRY.length];
        for (Map.Entry<String, ?> e : restored.entrySet()) {
            String k = e.getKey();
            if (k.length() > 512 || e.getValue() instanceof Set<?> s && s.size() > 2048) return false;
            if (k.equals("fav") && e.getValue() instanceof String v && v.split("\n").length > 1024) return false; // rows as Layout reads them
            for (int i = 0; i < PER_ENTRY.length; i++) if (k.startsWith(PER_ENTRY[i]) && ++keys[i] > 2048) return false;
        }
        return true;
    }

    /**
     * An app's rename or a folder's name from a file, as the screen may show it: at most 64 characters, cut rather than
     * refused (the Rename dialog has no cap); null when nothing printable is left (the app keeps its own, the folder its default).
     */
    public static String name(String fromFile) {
        String n = Safe.printable(fromFile, 64);
        return n.isEmpty() ? null : n;
    }

    /**
     * The hidden apps from a file, as Settings › Hidden apps shows one not on this phone, by its key: an entry with a control
     * or direction character, or longer than a key may be ({@link #withinLimits}), names no app and is left out.
     */
    public static Set<String> appKeys(Set<?> fromFile) {
        Set<String> keys = new HashSet<>();
        for (Object o : fromFile) if (o instanceof String k && Safe.printable(k, 512).equals(k)) keys.add(k);
        return keys;
    }

    /**
     * Whether text is strict enough JSON that no bracket ({ or [, outside strings) opens deeper than 32: org.json reads by
     * recursion, and a deeper text throws StackOverflowError. Android's org.json is lenient ('...' strings, comments, unquoted
     * words a " may sit in), which could hide brackets from this scan: such text is refused, our own files never hold it. The
     * fast refusal only; the guarantee is the catch of StackOverflowError where the text is parsed. Read in a loop, never by recursion.
     */
    public static boolean shallow(String json) {
        int depth = 0;
        boolean inString = false;
        char prev = '['; // the start, where a value may open as after a bracket
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (c == '\\') i++; // the escaped character is text
                else if (c == '"') inString = false;
                continue;
            }
            if (c == '\'' || c == '/' || c == '#') return false; // a lenient string or comment
            if (c == '"' && "{[,:".indexOf(prev) < 0) return false; // inside an unquoted word: not where a string opens
            if (c == '"') inString = true;
            else if ((c == '{' || c == '[') && ++depth > MAX_DEPTH) return false;
            else if (c == '}' || c == ']') depth--;
            if (!Character.isWhitespace(c)) prev = c;
        }
        return true;
    }

    /** Only Ganimede's own settings come back from a file. */
    public static boolean restorable(String k) {
        return typeOf(k) != null;
    }

    /** An older version's value brought into today's range where that is all it takes: a part's size from wider limits (issue 184). */
    public static Object older(String k, Object v) {
        if (!(v instanceof Integer)) return v;
        if (k.equals("label_scale")) return Math.max(Preferences.LABEL_SCALE_MIN, Math.min(Preferences.LABEL_SCALE_MAX, (Integer) v));
        if (k.equals("list_apps_h")) return Math.max(Preferences.COLUMN_HEIGHT_MIN, Math.min(Preferences.COLUMN_HEIGHT_MAX, (Integer) v));
        for (Bricks.Spec s : Bricks.of()) {
            if (s.ksize().equals(k)) return Bricks.clampSize(s, (Integer) v);
            if (s.kx().equals(k) || s.ky().equals(k)) return Magnets.round((Integer) v); // places are on the 4 dp grid
        }
        return v;
    }

    /** Whether a value is safe to keep: the type the app reads it as, inside the limits above. */
    public static boolean fits(String k, Object v) {
        String t = typeOf(k);
        boolean typed = t != null && (t.equals("s") ? v instanceof String : t.equals("b") ? v instanceof Boolean
                : t.equals("i") ? v instanceof Integer : t.equals("f") ? v instanceof Float
                : t.equals("l") ? v instanceof Long : v instanceof Set);
        if (!typed) return false; // unknown key or wrong type: the screen that reads it would crash
        int[] r = RANGES.get(k);
        if (r != null && ((Integer) v < r[0] || (Integer) v > r[1])) return false;
        if (v instanceof Float && !(((Float) v) >= 0 && ((Float) v) <= 1)) return false; // fab_y, a fraction of the height; rejects NaN too
        if (k.startsWith("icon:") && !((String) v).matches("([\\w.]+|" + IconSet.PACK + ")\\|\\w+")) return false; // "pack|drawable", as the picker saves it
        if (v instanceof String && ((String) v).length() > MAX_TEXT) return false; // a real setting is far smaller
        if ((k.startsWith("folder:") || k.equals("custom_shortcuts")) && !shallow((String) v)) return false; // read as JSON
        if (v instanceof String && !IconLook.allows(k, (String) v)) return false; // e.g. the removed "cutout"
        if (v instanceof String && !BadgeLook.allows(k, (String) v)) return false; // a shape or bands the badge can't draw
        return !k.equals("fab_icon") || List.of(Preferences.BUTTON_ICONS).contains(v) || Preferences.removedButtonIcon(v); // an old file's Colori reaches the upgrade
    }

    /** {@link #kept(Map, Map)} with the search engine unchanged. */
    public static Map<String, Object> kept(Map<String, ?> old) {
        return kept(old, old);
    }

    /**
     * This phone's own state in the settings file, kept through a restore of the file's values ({@code restored}): List
     * widget ids, permissions asked and the consents given here, the photo engine and the Suggestions switch, this one only
     * while what is typed still goes to the service it was given for (issue 278). Launch counts, weather and summary state
     * live in the small file ({@link LivePrefs}), which a restore does not clear.
     */
    public static Map<String, Object> kept(Map<String, ?> old, Map<String, ?> restored) {
        Map<String, Object> keep = new HashMap<>();
        for (String k : old.keySet()) {
            Object v = old.get(k);
            if ((k.equals("stack") || k.equals("photo_engine")) && v instanceof String || k.startsWith("asked:") && v instanceof Boolean
                    || k.equals("web_suggestions") && v instanceof Boolean on && !WebSuggest.asksAgain(on, engine(old), engine(restored)))
                keep.put(k, v);
        }
        return keep;
    }

    private static String engine(Map<String, ?> settings) {
        return settings.get("engine") instanceof String e ? e : null;
    }

    /**
     * The text «Paste theme» parses: the clip item's own text (null for a link or a file, never read whole) up to the
     * longest setting a file may hold ({@link #fits}); else null, nothing parsed.
     */
    public static String themeText(CharSequence clip) {
        return clip == null || clip.length() > MAX_TEXT ? null : clip.toString();
    }

    /** Only a Ganimede file of this format version or older may be restored. */
    public static boolean accepts(String app, int version) { return "ganimede-launcher".equals(app) && version <= 1; }

    /** A file value read as its tag says (what org.json would coerce); an unknown tag is text. Throws if raw is not that type. */
    public static Object untag(String t, Object raw) {
        switch (t) {
            case "set": {
                Set<String> s = new HashSet<>();
                for (Object o : (List<?>) raw) s.add(String.valueOf(o));
                return s;
            }
            case "b":
                if (raw instanceof Boolean) return raw;
                if ("true".equalsIgnoreCase(String.valueOf(raw))) return true;
                if ("false".equalsIgnoreCase(String.valueOf(raw))) return false;
                throw new IllegalArgumentException("not a switch: " + raw);
            case "i": return (int) number(raw);
            case "l": return (long) number(raw);
            case "f": return (float) number(raw);
            default: return String.valueOf(raw);
        }
    }

    private static double number(Object raw) {
        return raw instanceof Number ? ((Number) raw).doubleValue() : Double.parseDouble(String.valueOf(raw));
    }

    /** The tag a value is written with; text for anything else. */
    public static String tag(Object v) {
        return v instanceof Set ? "set" : v instanceof Boolean ? "b" : v instanceof Integer ? "i"
                : v instanceof Long ? "l" : v instanceof Float ? "f" : "s";
    }

    /** A fab key's value as it may come back from a file: a link only with a travelling uri (else null). */
    public static String fabLinkTravels(String key, String v) {
        if (!key.startsWith("fab_") || !v.startsWith("link:")) return v;
        String[] parts = v.substring(5).split("\\|", 2);
        return parts.length == 2 && Safe.restorableLink(parts[1]) ? v : null;
    }

    /** The widget ids of this phone's folders from their saved entries ("id" or "id:height"; null: a broken folder, skipped; no id or negative: not a widget). */
    public static List<Integer> folderWidgetIds(List<List<String>> folders) {
        List<Integer> ids = new ArrayList<>();
        for (List<String> f : folders)
            if (f != null) for (String entry : f) { int id = WidgetPages.appWidgetId(entry); if (id >= 0) ids.add(id); }
        return ids;
    }

    /** Stored widgets ("id[:height]", "," and "|") with each id as its provider; an id without one (work profile, gone) left out. */
    public static String widgetsToFile(String stored, Map<Integer, String> providers) {
        return WidgetPages.mapIds(stored, id -> providers.get(WidgetPages.appWidgetId(id)));
    }

    /** How many of the stored widgets {@link #widgetsToFile} leaves out: no provider here (work profile, gone). */
    public static int leftOut(String stored, Map<Integer, String> providers) {
        int out = 0;
        for (String id : WidgetPages.ids(WidgetPages.parse(stored))) if (!providers.containsKey(WidgetPages.appWidgetId(id))) out++;
        return out;
    }

    /** The "id:provider" lines of the widgets still waiting whose id the kept {@code stack} holds, in their order. */
    public static String stillWaiting(String waiting, String stack) {
        Set<String> kept = new HashSet<>(WidgetPages.ids(WidgetPages.parse(stack)));
        List<String> out = new ArrayList<>();
        for (String line : waiting.split("\n")) if (!line.isEmpty() && kept.contains(String.valueOf(WidgetPages.appWidgetId(line)))) out.add(line);
        return String.join("\n", out);
    }

    /** A file's widgets with each provider, in order, as the id bound for it; an id below 0 (not bound) leaves it out. */
    public static String widgetsFromFile(String fromFile, List<Integer> ids) {
        java.util.Iterator<Integer> next = ids.iterator();
        return WidgetPages.mapIds(fromFile, provider -> {
            int id = next.hasNext() ? next.next() : -1;
            return id < 0 ? null : String.valueOf(id);
        });
    }

    /** Whether a file's widgets (the panel's, each folder's "providers") are at most 64, each "package/class[:height]" within limits. */
    public static boolean widgetsWithinLimits(String panelWidgets, List<List<String>> folderProviders) {
        List<String> all = new ArrayList<>();
        if (panelWidgets != null && !panelWidgets.isEmpty()) all.addAll(List.of(panelWidgets.split("[,|]")));
        for (List<String> f : folderProviders) all.addAll(f);
        if (all.size() > MAX_WIDGETS) return false;
        for (String w : all) {
            java.util.regex.Matcher m = WIDGET.matcher(w);
            if (!m.matches() || m.group(1).length() > MAX_PROVIDER || m.group(2) != null && Integer.parseInt(m.group(2)) > MAX_HEIGHT_DP) return false;
        }
        return true;
    }

    /** The panel after a restore, and the old ids to free once the file's settings are saved. */
    public record Panel(String stack, List<Integer> freed) {}

    /** A file with the panel's widgets replaces this phone's (bound again afterwards); an older file leaves it as it is. */
    public static Panel panel(String oldStack, Map<String, ?> restored) {
        if (!restored.containsKey(PANEL_WIDGETS)) return new Panel(oldStack, List.of());
        return new Panel("", folderWidgetIds(List.of(WidgetPages.ids(WidgetPages.parse(oldStack)))));
    }

    /** The file's "images": the button's own image (fab-icon.png's bytes, base64) when it is chosen and on this phone. */
    public static Map<String, String> images(String fabIcon, byte[] fabIconFile) {
        return "custom".equals(fabIcon) && fabIconFile != null ? Map.of("fab_icon", Base64.getEncoder().encodeToString(fabIconFile)) : Map.of();
    }

    /** The restored values and the button's image to write (null: none). */
    public record ButtonImage(Map<String, Object> values, byte[] png) {}

    /**
     * The button's own image from a file, checked (point 5); refused, or missing with no fab-icon.png on this phone
     * ({@code imageOnPhone}), the button comes back as Predefinita. An old file without it keeps this phone's image.
     */
    public static ButtonImage buttonImage(Map<String, Object> values, Map<String, String> images, boolean imageOnPhone) {
        if (!"custom".equals(values.get("fab_icon")) || imageOnPhone && !images.containsKey("fab_icon")) return new ButtonImage(values, null);
        byte[] png = null;
        try {
            String text = images.get("fab_icon");
            if (text != null) png = Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException notBase64) { /* refused below */ }
        if (png == null || !smallPng(png)) {
            values.put("fab_icon", "default");
            return new ButtonImage(values, null);
        }
        return new ButtonImage(values, png);
    }

    /**
     * A whole PNG of at most 256 KB, read before anything decodes it: every chunk inside the file with its CRC, IHDR first and
     * declaring at most 512x512, an IDAT, and IEND as the last bytes.
     */
    private static boolean smallPng(byte[] b) {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length > MAX_IMAGE_BYTES || b.length < 8 || !java.util.Arrays.equals(java.util.Arrays.copyOf(b, 8), signature)) return false;
        java.nio.ByteBuffer in = java.nio.ByteBuffer.wrap(b);
        in.position(8);
        boolean image = false;
        while (in.remaining() >= 12) { // length, type, data, CRC of type and data
            int length = in.getInt(), type = in.position();
            if (length < 0 || length > in.remaining() - 8) return false;
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(b, type, 4 + length);
            if ((int) crc.getValue() != in.getInt(type + 4 + length)) return false;
            String name = new String(b, type, 4, java.nio.charset.StandardCharsets.US_ASCII);
            if (type == 12 && (!name.equals("IHDR") || length != 13)) return false;
            image |= name.equals("IDAT");
            in.position(type + 4 + length + 4);
            if (name.equals("IEND")) {
                int width = in.getInt(16), height = in.getInt(20);
                return image && !in.hasRemaining() && width > 0 && height > 0 && width <= MAX_IMAGE_SIDE && height <= MAX_IMAGE_SIDE;
            }
        }
        return false;
    }

    /** Written to a backup file: what a restore reads back, minus the old icon keys (read from an old file only). */
    public static boolean travels(String k) { return restorable(k) && !List.of(IconLook.LEGACY).contains(k); }

    private Backup() {}
}
