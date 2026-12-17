package org.ganimede.launcher;

import org.ganimede.launcher.core.Backup;
import org.ganimede.launcher.core.Pins;
import org.ganimede.launcher.core.WidgetPages;
import org.ganimede.launcher.core.Preferences;
import org.ganimede.launcher.core.LimitedInputStream;
import org.ganimede.launcher.core.Safe;

import android.appwidget.AppWidgetHost;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Serializes settings and safely replaces them from a backup chosen by the user. */
final class SettingsBackup {
    private final Context context;
    private final SharedPreferences prefs;

    /** context: the application's, since the work outlives the screen that starts it. */
    SettingsBackup(Context context, SharedPreferences prefs) {
        this.context = context.getApplicationContext();
        this.prefs = prefs;
    }

    /** Writes the backup to a file chosen by the user; called on a background thread. */
    void save(Uri uri) throws Exception {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
            out.write(create().toString(1).getBytes(StandardCharsets.UTF_8));
        }
    }

    private JSONObject create() throws Exception {
        Map<String, ?> all = prefs.getAll();
        List<Integer> ids = widgetIds(all, true);
        Map<Integer, String> providers = RestoredWidgets.providers(context, prefs, ids);
        JSONObject vals = new JSONObject();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            Object v = e.getValue();
            String k = e.getKey();
            if (!Backup.travels(k)) continue;
            if (k.startsWith("folder:") && (v = portableFolder(String.valueOf(v), providers)) == null) continue;
            vals.put(k, tagged(v));
        }
        vals.put(Backup.PANEL_WIDGETS, tagged(Backup.widgetsToFile(prefs.getString("stack", ""), providers))); // written even when empty
        List<String> stored = new ArrayList<>();
        for (int id : ids) stored.add(String.valueOf(id));
        vals.put(Backup.WIDGETS_LEFT_OUT, tagged(Backup.leftOut(String.join(",", stored), providers))); // another profile's, said at the restore
        JSONObject file = new JSONObject().put("app", "ganimede-launcher").put("version", 1).put("values", vals);
        Map<String, String> images = Backup.images(prefs.getString("fab_icon", ""), ButtonIcon.bytes(context));
        if (!images.isEmpty()) file.put("images", new JSONObject(images));
        return file;
    }

    private static JSONObject tagged(Object v) throws Exception {
        return new JSONObject().put("t", Backup.tag(v)).put("v", v instanceof Set ? new JSONArray((Set<?>) v)
                : v instanceof Float ? (Object) ((Float) v).doubleValue() : v);
    }

    /**
     * Replaces the settings with a backup file's; called on a background thread. The file's widgets are bound again by provider
     * (RestoredWidgets); returns how many could not be, their app not being on this phone.
     */
    int restore(Uri uri) throws Exception {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            byte[] b = LimitedInputStream.readAll(in, 4 << 20); // a real backup is a few KB, a few hundred with the button's image
            JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
            if (!Backup.accepts(o.optString("app", null), o.optInt("version"))) throw new Exception("not ours");
            JSONObject vals = o.getJSONObject("values");
            Map<String, Object> restored = new HashMap<>();
            for (Iterator<String> it = vals.keys(); it.hasNext(); ) {
                String k = it.next();
                if (!Backup.restorable(k)) continue; // only Ganimede's own settings come back from a file
                JSONObject t = vals.getJSONObject(k);
                Object raw = t.get("v");
                if (raw instanceof JSONArray) {
                    List<Object> items = new ArrayList<>();
                    for (int i = 0; i < ((JSONArray) raw).length(); i++) items.add(((JSONArray) raw).getString(i));
                    raw = items;
                }
                Object v = Backup.older(k, Backup.untag(t.getString("t"), raw));
                if (!Backup.fits(k, v)) continue; // a wrong type, size or depth would crash the home screen: left out, before any parse
                if (v instanceof String) v = safeLinks(k, (String) v);
                if (v == null) continue; // a link that may not come back
                if (k.equals("hidden") && v instanceof Set<?> keys) v = Backup.appKeys(keys); // shown by key while the app is not here
                if (k.startsWith("rn:") && (v = Backup.name((String) v)) == null) continue; // nothing printable: the app keeps its own name
                if (k.startsWith("folder:") && (v = portableFolder((String) v, null)) == null) continue; // an old file may still hold the other phone's ids
                restored.put(k, v);
            }
            Map<String, List<String>> folderProviders = new HashMap<>();
            for (Map.Entry<String, Object> f : restored.entrySet())
                if (f.getKey().startsWith("folder:")) folderProviders.put(f.getKey(), Layout.strings(new JSONObject((String) f.getValue()).optJSONArray("providers")));
            String panelWidgets = (String) restored.get(Backup.PANEL_WIDGETS);
            // refused whole, before anything here changes
            if (!Backup.withinLimits(restored) || !Backup.widgetsWithinLimits(panelWidgets, new ArrayList<>(folderProviders.values()))) throw new Exception("too big");
            java.util.Set<String> inFile = new java.util.HashSet<>();
            for (Iterator<String> it = vals.keys(); it.hasNext(); ) inFile.add(it.next());
            for (Map.Entry<String, Object> d : Preferences.oldDefaults(inFile).entrySet()) restored.putIfAbsent(d.getKey(), d.getValue()); // an old file's icons stay as they were
            Map<String, String> images = new HashMap<>();
            JSONObject fileImages = o.optJSONObject("images");
            if (fileImages != null) for (Iterator<String> it = fileImages.keys(); it.hasNext(); ) { String k = it.next(); images.put(k, fileImages.optString(k)); }
            byte[] before = ButtonIcon.bytes(context), buttonImage = Backup.buttonImage(restored, images, before != null).png();
            Map<String, ?> old = prefs.getAll();
            Backup.Panel panel = Backup.panel(old.get("stack") instanceof String s ? s : null, restored);
            List<Integer> freed = widgetIds(old, false);
            freed.addAll(panel.freed());
            Map<String, Object> values = Backup.kept(old, restored); // this phone's own state, then the file's settings
            values.putAll(restored);
            values.remove(Backup.PANEL_WIDGETS); // the file's forms: the phone keeps ids, in "stack", and counts nothing
            Object leftOut = values.remove(Backup.WIDGETS_LEFT_OUT);
            int[] skipped = {leftOut instanceof Integer n ? n : 0};
            Map<Integer, String> waiting = new java.util.LinkedHashMap<>(); // the file's widgets, each under a new id
            boolean home = context.getSystemService(LauncherApps.class).hasShortcutHostPermission();
            AppWidgetHost host = new AppWidgetHost(context, 1024);
            try { // all or nothing: a failure leaves this phone's image and no id taken for the file
                if (buttonImage != null) ButtonIcon.restore(context, buttonImage); // before the Home can read "custom" without it
                String stack = panelWidgets == null ? panel.stack() : Backup.widgetsFromFile(panelWidgets, RestoredWidgets.allocate(context,
                        WidgetPages.ids(WidgetPages.parse(panelWidgets)), waiting, skipped));
                if (stack != null) values.put("stack", stack);
                for (Map.Entry<String, List<String>> f : folderProviders.entrySet()) {
                    String fromFile = String.join(",", f.getValue());
                    String ids = Backup.widgetsFromFile(fromFile, RestoredWidgets.allocate(context, WidgetPages.ids(WidgetPages.parse(fromFile)), waiting, skipped));
                    JSONObject folder = new JSONObject((String) values.get(f.getKey()));
                    folder.remove("providers");
                    if (!ids.isEmpty()) folder.put("widgets", new JSONArray(ids.split(",")));
                    values.put(f.getKey(), folder.toString());
                }
                // a kept panel's placeholders keep waiting (an old file), then the file's widgets, bound once the settings are saved
                String keptWaiting = Backup.stillWaiting(old.get(RestoredWidgets.KEY) instanceof String w ? w : "", panel.stack());
                String fileWaiting = RestoredWidgets.stored(waiting);
                values.put(RestoredWidgets.KEY, keptWaiting.isEmpty() || fileWaiting.isEmpty() ? keptWaiting + fileWaiting : keptWaiting + "\n" + fileWaiting);
                values.putAll(Pins.afterRestore(home));
                SharedPreferences.Editor e = prefs.edit().clear();
                for (Map.Entry<String, Object> value : values.entrySet()) Prefs.put(e, value.getKey(), value.getValue());
                if (!e.putBoolean("onboarded", true).commit()) throw new Exception("could not save");
            } catch (Exception failed) {
                SharedPreferences.Editor back = prefs.edit().clear(); // a failed commit() keeps its values in memory: the phone's own again
                for (Map.Entry<String, ?> value : old.entrySet()) Prefs.put(back, value.getKey(), value.getValue());
                back.commit();
                for (int wid : waiting.keySet()) host.deleteAppWidgetId(wid);
                if (buttonImage != null) ButtonIcon.restore(context, before); // null: there was none
                throw failed;
            }
            Prefs.prepare(prefs);
            T.refresh(prefs); // Android 8–10 do not consistently report a cleared preference to the language listener
            // Only now can old widget ids be freed: until commit succeeded, the old preferences still referred to them.
            for (int wid : freed) host.deleteAppWidgetId(wid);
            if (RestoredWidgets.bind(context, prefs) >= 0) prefs.edit().putBoolean(RestoredWidgets.ASK_KEY, true).apply(); // the Home asks once
            // only the Home app may pin; else, or if a pin fails, at the next start as Home
            if (home && new Layout(context, prefs).repin()) prefs.edit().remove(Pins.PENDING_KEY).apply();
            return skipped[0];
        }
    }

    /** The widget ids these settings hold: every folder's, the panel's too when {@code panel} (a broken folder has none). */
    private static List<Integer> widgetIds(Map<String, ?> settings, boolean panel) {
        List<List<String>> lists = new ArrayList<>();
        for (Map.Entry<String, ?> f : settings.entrySet()) {
            if (!f.getKey().startsWith("folder:") || !(f.getValue() instanceof String)) continue;
            try {
                lists.add(Layout.strings(new JSONObject((String) f.getValue()).optJSONArray("widgets")));
            } catch (Exception broken) { lists.add(null); }
        }
        if (panel && settings.get("stack") instanceof String stack) lists.add(WidgetPages.ids(WidgetPages.parse(stack)));
        return Backup.folderWidgetIds(lists);
    }

    /**
     * A folder without its widget ids (they belong to one phone: elsewhere they point at nothing or the wrong widget), with its
     * widgets' {@code providers} instead when given (a backup), and with its name as {@link Backup#name} keeps it; null if broken.
     */
    private static String portableFolder(String json, Map<Integer, String> providers) {
        try {
            JSONObject f = new JSONObject(json);
            if (providers != null) {
                String widgets = Backup.widgetsToFile(String.join(",", Layout.strings(f.optJSONArray("widgets"))), providers);
                if (!widgets.isEmpty()) f.put("providers", new JSONArray(widgets.split(",")));
            }
            f.remove("widgets");
            String name = Backup.name(f.optString("name"));
            if (name == null) f.remove("name"); else f.put("name", name);
            return f.toString();
        } catch (Exception | StackOverflowError broken) { return null; } // deeply nested JSON overflows the parser's stack
    }

    /** Returns restored text after rejecting links which must not travel between phones. */
    private static String safeLinks(String k, String v) {
        if (k.equals("custom_shortcuts")) {
            JSONArray in = Sunflower.links(v), out = new JSONArray();
            for (int i = 0; i < in.length(); i++) {
                JSONObject o = in.optJSONObject(i);
                if (o != null && Safe.restorableLink(o.optString("uri"))) out.put(o);
            }
            return out.toString();
        }
        return Backup.fabLinkTravels(k, v);
    }
}
