package org.ganimede.launcher.core;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Per-app preferences and the owner-profile entries an uninstall removes from them. */
public final class AppPrefs {
    public static final List<String> TEXT_PREFIXES = List.of("rn:", "icon:");
    private static final List<String> APP_SETS = List.of("hidden", "breaker_apps", "music_apps");

    /** The keys of the owner's own profile that belong to the activities of this package, sorted; another profile's keys end in "#serial". */
    public static List<String> keysOf(Collection<String> keys, String pkg) {
        return keys.stream().filter(k -> {
            int colon = k.indexOf(':');
            return colon >= 0 && (k.startsWith("use:") || TEXT_PREFIXES.contains(k.substring(0, colon + 1)))
                    && belongsTo(k.substring(colon + 1), pkg);
        }).sorted().collect(java.util.stream.Collectors.toList());
    }

    public static Map<String, Object> without(Map<String, ?> prefs, String pkg) {
        Map<String, Object> kept = new HashMap<>(prefs);
        for (String key : keysOf(prefs.keySet(), pkg)) kept.remove(key);
        for (String key : APP_SETS) if (prefs.get(key) instanceof Set<?> apps) {
            Set<?> remaining = new HashSet<>(apps);
            remaining.removeIf(app -> app instanceof String s && belongsTo(s, pkg));
            kept.put(key, remaining);
        }
        return kept;
    }

    private static boolean belongsTo(String key, String pkg) {
        return key.startsWith(pkg + "/") && key.indexOf('#') < 0;
    }

    private AppPrefs() {}
}
