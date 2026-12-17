package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class AppPrefsTest {
    /** Issue 293 G10: one cleanup removes owner-profile app entries and set members without mutating the input. */
    public static void testAnUninstalledAppLeavesTheHiddenAndChosenSets() {
        String main = "org.example.chat/org.example.chat.Main", other = "org.example.chat/org.example.chat.Other";
        String work = main + "#10", neighbour = "org.example.chat.extra/org.example.chat.extra.Main";
        Set<String> chosen = Set.of(main, other, work, neighbour);
        Map<String, Object> before = Map.of("hidden", chosen, "breaker_apps", chosen, "music_apps", chosen,
                "rn:" + main, "Chat", "use:" + main, 7, "icon:" + main, "builtin:arcticons|okay",
                "rn:" + work, "Work chat", "icon:" + work, "builtin:arcticons|okay", "label_scale", 100);
        Map<String, Object> after = AppPrefs.without(before, "org.example.chat");
        for (String key : List.of("hidden", "breaker_apps", "music_apps"))
            eq(Set.of(work, neighbour), after.get(key), key + " must lose every uninstalled owner activity, keeping work and other packages");
        eq(false, after.containsKey("rn:" + main) || after.containsKey("use:" + main) || after.containsKey("icon:" + main),
                "the same cleanup drops the app's rename, count and chosen icon");
        eq("Work chat", after.get("rn:" + work), "the work profile's rename stays");
        eq("builtin:arcticons|okay", after.get("icon:" + work), "the work profile's chosen icon stays");
        eq(100, after.get("label_scale"), "unrelated preferences stay");
        eq(chosen, before.get("hidden"), "cleanup never mutates a SharedPreferences-owned set");
    }

    public static void testOnlyTheRemovedPackagesCountRenamesAndIconsAreSelected() {
        Set<String> keys = Set.of("use:org.a/org.a.Main", "rn:org.a/org.a.Main", "use:org.a.b/org.a.b.Main", "rn:org.a/org.a.Other",
                "use:org.a/org.a.Main#10", "hidden", "icon:org.a/org.a.Main");
        eq(List.of("icon:org.a/org.a.Main", "rn:org.a/org.a.Main", "rn:org.a/org.a.Other", "use:org.a/org.a.Main"),
                AppPrefs.keysOf(keys, "org.a"),
                "all per-app keys of this package; not a longer package, the work profile or a global setting");
    }

    /** The picked-icon cleanup previously tested through IconSet.pickedKeysOf belongs to the same per-app cleanup. */
    public static void testAnUninstallDropsPickedIconsButKeepsOtherPackagesProfilesAndFolders() {
        Map<String, Object> before = Map.of(
                "icon:com.a/com.a.Main", "builtin:arcticons|okay",
                "icon:com.a/com.a.Other", "builtin:arcticons|okay",
                "icon:com.ab/com.ab.Main", "builtin:arcticons|okay",
                "icon:f:12", "builtin:arcticons|okay",
                "icon:com.a/com.a.Main#10", "builtin:arcticons|okay",
                "rn:com.a/com.a.Main", "Chat");
        eq(Map.of("icon:com.ab/com.ab.Main", "builtin:arcticons|okay",
                "icon:f:12", "builtin:arcticons|okay",
                "icon:com.a/com.a.Main#10", "builtin:arcticons|okay"),
                AppPrefs.without(before, "com.a"), "owner activities lose their icons and rename; the other entries stay");
    }
}
