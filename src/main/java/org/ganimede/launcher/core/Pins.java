package org.ganimede.launcher.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The shortcuts ("s:pkg|id|name") among home-screen entries, as Android's pinned set wants them: ids by package. */
public final class Pins {
    /** A restore made before Ganimede was the Home app: its shortcuts are pinned at the first start as Home (issue 274). */
    public static final String PENDING_KEY = "pins_after_restore";

    /**
     * Each package's whole pinned set: every shortcut id its entries name, in entry order, once each. Android replaces a
     * package's set at each pin, so a set of only some ids would unpin the others; what it does not have it ignores.
     */
    public static Map<String, List<String>> repin(List<String> entries) {
        Map<String, List<String>> out = new HashMap<>();
        for (String pkg : packages(entries)) out.put(pkg, new ArrayList<>(new LinkedHashSet<>(ids(entries, pkg))));
        return out;
    }

    /** The shortcut rows the system no longer has ({@code known}: its ids by package), shown grey; apps and folders never. */
    public static List<String> unavailable(List<String> entries, Map<String, Set<String>> known) {
        List<String> out = new ArrayList<>();
        for (String e : entries) {
            String[] p = Entry.shortcut(e);
            if (p.length == 3 && !known.getOrDefault(p[0], Set.of()).contains(p[1])) out.add(e);
        }
        return out;
    }

    /**
     * What a restore writes: the wait, Home app or not. As Home it pins at once and removes the wait only if every pin
     * succeeded ({@link #allPinned}); else the next start as Home pins again.
     */
    public static Map<String, Object> afterRestore(boolean home) {
        return Map.of(PENDING_KEY, true);
    }

    /** Whether the wait may go: every package's pinShortcuts succeeded (by package; none is none to pin). */
    public static boolean allPinned(Map<String, Boolean> byPackage) {
        return !byPackage.containsValue(false);
    }

    /** Whether this start, as Home or not, is the one that pins a restore's shortcuts. */
    public static boolean dueAtStart(Map<String, ?> prefs, boolean home) {
        return home && Boolean.TRUE.equals(prefs.get(PENDING_KEY));
    }

    /** The ids of the shortcuts of `pkg`, in entry order. */
    public static List<String> ids(List<String> entries, String pkg) {
        List<String> out = new ArrayList<>();
        for (String e : entries) {
            String[] p = Entry.shortcut(e);
            if (p.length == 3 && p[0].equals(pkg)) out.add(p[1]);
        }
        return out;
    }

    /** The packages that have a shortcut among the entries, each once. */
    public static List<String> packages(List<String> entries) {
        Set<String> out = new LinkedHashSet<>();
        for (String e : entries) {
            String[] p = Entry.shortcut(e);
            if (p.length == 3) out.add(p[0]);
        }
        return new ArrayList<>(out);
    }

    /** Gesture and button actions ("sc:pkg|id|name") as shortcut entries; other actions are dropped. */
    public static List<String> fromActions(Collection<String> actions) {
        List<String> out = new ArrayList<>();
        for (String a : actions) if (a.startsWith("sc:")) out.add("s:" + a.substring(3));
        return out;
    }

    /** The packages whose shortcut ids differ between the two entry lists, including those that dropped out. */
    public static List<String> changed(List<String> before, List<String> after) {
        Set<String> pkgs = new LinkedHashSet<>(packages(before));
        pkgs.addAll(packages(after));
        List<String> out = new ArrayList<>();
        for (String pkg : pkgs) if (!ids(before, pkg).equals(ids(after, pkg))) out.add(pkg);
        return out;
    }

    private Pins() {}
}
