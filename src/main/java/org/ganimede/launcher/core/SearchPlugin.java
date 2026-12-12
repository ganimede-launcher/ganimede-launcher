package org.ganimede.launcher.core;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The Ganimede Suggestions plugin as Ganimede sees it (issue 273, suggestions/CONTRACT.md): installed, signed like it, switched on. */
public final class SearchPlugin {
    public static final String[] PHOTO_ENGINES = {"None", "Google Lens", "Bing", "TinEye"};

    public static boolean camera(boolean pref, State state, String engine) {
        return shown(pref, state) && Arrays.asList(PHOTO_ENGINES).indexOf(engine) > 0;
    }

    public static boolean confirms(String current, String picked) {
        return Arrays.asList(PHOTO_ENGINES).indexOf(picked) > 0 && !picked.equals(current);
    }

    public static boolean forwardable(String scheme, String authority, String own) {
        if (!"content".equals(scheme) || authority == null || own == null) return false;
        String host = authority.substring(authority.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
        String caller = own.toLowerCase(Locale.ROOT);
        return !host.isEmpty() && !host.equals(caller) && !host.startsWith(caller + ".")
                && !host.equals("com.android.contacts") && !host.equals("contacts") && !host.equals("com.android.calendar");
    }

    /** CONTRACT §3: pure values, copied into the Intent's style Bundle by the Android shell. */
    public static Map<String, Object> style(UiPalette palette, int accent, int accentText, int onAccent,
                                            String lang, Fonts.Face face) {
        Map<String, Object> style = new HashMap<>(Map.of("scrim", palette.scrim, "sheet", palette.sheet,
                "card", palette.card, "text", palette.text, "ripple", palette.ripple,
                "accent", accent, "accentText", accentText, "onAccent", onAccent));
        style.put("lang", lang);
        style.put("fontFamily", face.family());
        style.put("fontWeight", face.weight());
        style.put("fontAxes", face.asset() == null ? "" : face.axes());
        if (face.asset() != null) style.put("fontAsset", face.asset());
        return style;
    }

    public static final String PLUGIN = "org.ganimede.suggestions";
    public static final String GROUP = "t.me/ganimede_launcher";
    /** The plugin's release Ganimede links to (decision 33). */
    public static final String PLUGIN_VERSION = "0.0.1";

    public static final String GITHUB = "https://github.com/ganimede-launcher/ganimede-suggestions/releases/tag/v" + PLUGIN_VERSION;

    /** The plugin from PackageManager.checkSignatures(own package, plugin): signed like Ganimede, not installed, or another key. */
    public enum State { OK, MISSING, FOREIGN }

    /** What a tap on the Suggestions switch does: turn it off, offer the download, refuse the plugin, or ask first. */
    public enum Toggled { OFF, GET, REFUSE, CONFIRM }

    public static State state(int signatures) { return signatures == 0 ? State.OK : signatures == -4 ? State.MISSING : State.FOREIGN; }

    /** {@code on}: what the switch shows before the tap. */
    public static Toggled toggled(boolean on, State state) { return on ? Toggled.OFF : state == State.MISSING ? Toggled.GET
            : state == State.FOREIGN ? Toggled.REFUSE : Toggled.CONFIRM; }

    /** Whether the switch shows on: the saved choice, only while the plugin is signed like Ganimede. */
    public static boolean shown(boolean pref, State state) { return pref && state == State.OK; }

    /** Whether a package stays out of the app list: Ganimede ({@code own}) and the plugin. */
    public static boolean hidden(String pkg, String own) { return PLUGIN.equals(pkg) || own.equals(pkg); }

    private SearchPlugin() {}
}
