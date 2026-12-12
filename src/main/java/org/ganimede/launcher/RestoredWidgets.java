package org.ganimede.launcher;

import org.ganimede.launcher.core.WidgetPages;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The widgets a backup brought back by provider (issue 274, point 3), the way AppWidgetHost restores: each gets a new id; those
 * Android does not let Ganimede bind without asking, or that need their own setup, wait as placeholders for a tap. The wait
 * ("id:provider" lines in {@link #KEY}) is this phone's: it outlives a recreated Home and never goes in a file.
 */
final class RestoredWidgets {
    static final String KEY = "widgets_waiting", ASK_KEY = "widgets_bind_ask";

    private RestoredWidgets() {}

    /** The widgets waiting, by id: the provider each was restored for, in the file's order. */
    static Map<Integer, String> waiting(SharedPreferences prefs) {
        Map<Integer, String> out = new LinkedHashMap<>();
        for (String line : prefs.getString(KEY, "").split("\n"))
            if (WidgetPages.appWidgetId(line) >= 0) out.put(WidgetPages.appWidgetId(line), line.substring(line.indexOf(':') + 1));
        return out;
    }

    static String stored(Map<Integer, String> waiting) {
        List<String> lines = new ArrayList<>();
        waiting.forEach((id, provider) -> lines.add(id + ":" + provider));
        return String.join("\n", lines);
    }

    /** The provider of this phone's main profile that {@code flat} names ("package/class"), as the system lists it; null if none. */
    static AppWidgetProviderInfo installed(Context c, String flat) {
        return find(AppWidgetManager.getInstance(c).getInstalledProvidersForProfile(Process.myUserHandle()), flat);
    }

    private static AppWidgetProviderInfo find(List<AppWidgetProviderInfo> installed, String flat) {
        ComponentName provider = ComponentName.unflattenFromString(flat);
        for (AppWidgetProviderInfo info : installed) if (info.provider.equals(provider)) return info;
        return null;
    }

    /**
     * For one rebuild, each widget id's provider: the bound one, else the installed one it waits to be bound to; null if neither.
     * The waits and the installed providers are read once, here, not once per widget.
     */
    static IntFunction<AppWidgetProviderInfo> infos(Context c) {
        AppWidgetManager awm = AppWidgetManager.getInstance(c);
        Map<Integer, String> waiting = waiting(Prefs.of(c));
        List<AppWidgetProviderInfo> installed = waiting.isEmpty() ? List.of() : awm.getInstalledProvidersForProfile(Process.myUserHandle());
        return id -> {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            String provider = info == null ? waiting.get(id) : null;
            return provider == null ? info : find(installed, provider);
        };
    }

    /** A widget that must be set up before it shows (configure without configuration_optional), as Launcher3 decides. */
    static boolean needsSetup(AppWidgetProviderInfo info) {
        return info.configure != null && (Build.VERSION.SDK_INT < 31
                || (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) == 0);
    }

    /** This phone's providers ("package/class") of its widgets by id: the main profile's bound ones and those still waiting. */
    static Map<Integer, String> providers(Context c, SharedPreferences prefs, List<Integer> ids) {
        AppWidgetManager awm = AppWidgetManager.getInstance(c);
        Map<Integer, String> out = waiting(prefs);
        for (int id : ids) {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            if (info != null && Process.myUserHandle().equals(info.getProfile())) out.put(id, info.provider.flattenToShortString());
        }
        return out;
    }

    /** A new id for each provider installed here, in order, added to {@code waiting}; -1 for one that is not, counted in {@code skipped}. */
    static List<Integer> allocate(Context c, List<String> providers, Map<Integer, String> waiting, int[] skipped) {
        AppWidgetHost host = new AppWidgetHost(c, 1024);
        List<AppWidgetProviderInfo> installed = AppWidgetManager.getInstance(c).getInstalledProvidersForProfile(Process.myUserHandle());
        List<Integer> ids = new ArrayList<>();
        for (String provider : providers) {
            if (find(installed, provider) == null) {
                ids.add(-1);
                skipped[0]++;
                continue;
            }
            int id = host.allocateAppWidgetId();
            waiting.put(id, provider);
            ids.add(id);
        }
        return ids;
    }

    /**
     * Binds the waiting widgets Android allows without asking, in order; bound and needing no setup they stop waiting. Returns the
     * first one Android refused (it and the rest wait for its window), or -1.
     */
    static int bind(Context c, SharedPreferences prefs) {
        AppWidgetManager awm = AppWidgetManager.getInstance(c);
        Map<Integer, String> waiting = waiting(prefs);
        int refused = -1;
        for (Iterator<Map.Entry<Integer, String>> it = waiting.entrySet().iterator(); it.hasNext() && refused < 0; ) {
            Map.Entry<Integer, String> w = it.next();
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(w.getKey());
            if (info == null) try { // only a provider the system lists: point 7
                ComponentName provider = ComponentName.unflattenFromString(w.getValue());
                if (provider == null || !awm.bindAppWidgetIdIfAllowed(w.getKey(), Process.myUserHandle(), provider, null)) refused = w.getKey();
                else info = awm.getAppWidgetInfo(w.getKey());
            } catch (RuntimeException gone) { /* its app went away meanwhile: it waits, and a tap says it can't open */ }
            if (info != null && !needsSetup(info)) it.remove();
        }
        prefs.edit().putString(KEY, stored(waiting)).apply();
        return refused;
    }

    /** The widget {@code id} is set up: it no longer waits. Returns whether it was waiting. */
    static boolean done(SharedPreferences prefs, int id) {
        Map<Integer, String> waiting = waiting(prefs);
        if (waiting.remove(id) == null) return false;
        prefs.edit().putString(KEY, stored(waiting)).apply();
        return true;
    }
}
