package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

/** Issue 273: the Suggestions plugin's state, what a tap on its switch does, and the plugin kept out of the app list. */
public final class SearchPluginTest {
    public static void testSignedLikeGanimedeIsOk() {
        eq(SearchPlugin.State.OK, SearchPlugin.state(0), "SIGNATURE_MATCH");
    }

    public static void testAnUnknownPackageIsMissing() {
        eq(SearchPlugin.State.MISSING, SearchPlugin.state(-4), "SIGNATURE_UNKNOWN_PACKAGE: not installed");
    }

    public static void testAnyOtherAnswerIsForeign() {
        for (int s : new int[]{-3, -2, -1, 1, 99}) eq(SearchPlugin.State.FOREIGN, SearchPlugin.state(s), "checkSignatures " + s);
    }

    public static void testATapOnASwitchShownOnTurnsItOff() {
        for (SearchPlugin.State s : SearchPlugin.State.values())
            eq(SearchPlugin.Toggled.OFF, SearchPlugin.toggled(true, s), "on, plugin " + s + ": off at once, nothing asked");
    }

    public static void testATapOnASwitchShownOffDependsOnThePlugin() {
        eq(SearchPlugin.Toggled.GET, SearchPlugin.toggled(false, SearchPlugin.State.MISSING), "not installed: the download sheet");
        eq(SearchPlugin.Toggled.REFUSE, SearchPlugin.toggled(false, SearchPlugin.State.FOREIGN), "another signature: the error");
        eq(SearchPlugin.Toggled.CONFIRM, SearchPlugin.toggled(false, SearchPlugin.State.OK), "signed like Ganimede: the confirmation");
    }

    public static void testTheSwitchShowsOnOnlyWithTheChoiceAndThePlugin() {
        yes(SearchPlugin.shown(true, SearchPlugin.State.OK), "chosen, plugin signed like Ganimede");
        yes(!SearchPlugin.shown(true, SearchPlugin.State.MISSING), "chosen, plugin gone");
        yes(!SearchPlugin.shown(true, SearchPlugin.State.FOREIGN), "chosen, plugin of another signature");
        yes(!SearchPlugin.shown(false, SearchPlugin.State.OK), "not chosen");
    }

    public static void testGanimedeAndThePluginStayOutOfTheAppList() {
        yes(SearchPlugin.hidden("org.ganimede.launcher", "org.ganimede.launcher"), "Ganimede itself");
        yes(SearchPlugin.hidden("org.ganimede.suggestions", "org.ganimede.launcher"), "the plugin, with no launcher activity anyway");
    }

    public static void testOtherAppsStayInTheAppList() {
        yes(!SearchPlugin.hidden("org.fossify.gallery", "org.ganimede.launcher"), "an ordinary app");
        yes(!SearchPlugin.hidden("org.ganimede.suggestions.caller", "org.ganimede.launcher"), "a name that only starts like the plugin's");
    }

    public static void testThePluginVersionIsThreeNumbers() {
        yes(SearchPlugin.PLUGIN_VERSION.matches("\\d+\\.\\d+\\.\\d+"), "the release tag v<N.N.N>: " + SearchPlugin.PLUGIN_VERSION);
    }
    /** Rule 25: the approved default flow, before any photo engine was chosen. */
    public static void testCameraIsHiddenWithTheDefaultNone() {
        yes(!SearchPlugin.camera(true, SearchPlugin.State.OK, "None"), "installed and enabled, but no photo consent yet");
    }

    public static void testCameraNeedsAllThreeConditions() {
        for (String engine : new String[]{"Google Lens", "Bing", "TinEye"})
            for (SearchPlugin.State state : SearchPlugin.State.values())
                for (boolean enabled : new boolean[]{false, true})
                    eq(enabled && state == SearchPlugin.State.OK, SearchPlugin.camera(enabled, state, engine),
                            "enabled=" + enabled + ", signature=" + state + ", engine=" + engine);
    }

    public static void testCameraRefusesUnknownAndExcludedEngines() {
        for (String engine : new String[]{null, "", "None", "Yandex", "Google", "bing", "unknown"})
            yes(!SearchPlugin.camera(true, SearchPlugin.State.OK, engine), "no camera for " + engine);
    }

    public static void testPhotoEnginesAreOnlyTheApprovedFourInOrder() {
        eq(java.util.List.of("None", "Google Lens", "Bing", "TinEye"), java.util.Arrays.asList(SearchPlugin.PHOTO_ENGINES),
                "None first and default; never Yandex");
    }

    public static void testEveryDifferentPhotoEngineAsksForConsent() {
        for (String current : new String[]{"None", "Google Lens", "Bing", "TinEye", null, "old value"})
            for (String picked : new String[]{"Google Lens", "Bing", "TinEye"})
                eq(!picked.equals(current), SearchPlugin.confirms(current, picked), current + " -> " + picked);
    }

    public static void testNoneSameAndUnknownEngineNeedNoConfirmation() {
        for (String current : new String[]{"None", "Google Lens", "Bing", "TinEye"}) {
            yes(!SearchPlugin.confirms(current, current), "same engine is already consented");
            for (String picked : new String[]{"None", "Yandex", "unknown", "", null})
                yes(!SearchPlugin.confirms(current, picked), "no consent dialog for " + picked);
        }
    }

    public static void testOnlyAnotherAppsContentUriCanBeForwarded() {
        for (String authority : new String[]{"org.fossify.gallery", "org.ganimede.fixture.images", "0@org.fossify.gallery"})
            yes(SearchPlugin.forwardable("content", authority, "org.ganimede.launcher"), "forward only the received grant: " + authority);
        for (String scheme : new String[]{"file", "http", "https", "", null})
            yes(!SearchPlugin.forwardable(scheme, "org.fossify.gallery", "org.ganimede.launcher"), "refuse scheme " + scheme);
        for (String authority : new String[]{null, ""})
            yes(!SearchPlugin.forwardable("content", authority, "org.ganimede.launcher"), "an authority is required");
    }

    public static void testOwnContactsAndCalendarUrisNeverLeaveGanimede() {
        for (String authority : new String[]{"org.ganimede.launcher", "org.ganimede.launcher.files", "org.ganimede.launcher.notes",
                "com.android.contacts", "contacts", "com.android.calendar"})
            for (String user : new String[]{"", "0@", "10@"})
                yes(!SearchPlugin.forwardable("content", user + authority, "org.ganimede.launcher"), "refuse " + user + authority);
    }

    public static void testDefaultPhotoStyleHasExactlyTheTwelveAlwaysPresentKeys() {
        java.util.Map<String, Object> style = SearchPlugin.style(UiPalette.of(true), 0xFFA8D672, 0xFFA8D672, 0xFF1B1820,
                "it", Fonts.face("sans-serif"));
        eq(java.util.Set.of("scrim", "sheet", "card", "text", "ripple", "accent", "accentText", "onAccent",
                "lang", "fontFamily", "fontAxes", "fontWeight"), style.keySet(), "CONTRACT §3, no fontAsset for a system font");
        eq("", style.get("fontAxes"), "no variation settings on the default system font");
        eq("sans-serif", style.get("fontFamily"), "the chosen family");
        eq(400, style.get("fontWeight"), "integer weight");
    }

    public static void testAssetPhotoStyleHasAllThirteenKeysAndTheRealFace() {
        java.util.Map<String, Object> style = SearchPlugin.style(UiPalette.of(false), 0xFFA8D672, 0xFF426519, 0xFF1B1820,
                "it", Fonts.face("sans-serif-light"));
        eq(java.util.Set.of("scrim", "sheet", "card", "text", "ripple", "accent", "accentText", "onAccent",
                "lang", "fontFamily", "fontAsset", "fontAxes", "fontWeight"), style.keySet(), "closed thirteen-key list");
        eq("fonts/Roboto.ttf", style.get("fontAsset"), "asset in the caller's APK");
        eq("sans-serif-light", style.get("fontFamily"), "fallback family");
        eq("'wght' 300, 'wdth' 100", style.get("fontAxes"), "actual axes of the selected face");
        eq(300, style.get("fontWeight"), "actual weight");
        eq("it", style.get("lang"), "caller language");
        eq(0x99FFFFFF, style.get("scrim"), "day veil");
        eq(0xF5F6F2FB, style.get("sheet"), "day page");
        eq(0xCCFFFFFF, style.get("card"), "day card");
        eq(0xFF1B1820, style.get("text"), "day text");
        eq(0x33000000, style.get("ripple"), "day feedback");
        eq(0xFFA8D672, style.get("accent"), "raw accent");
        eq(0xFF426519, style.get("accentText"), "already computed readable accent");
        eq(0xFF1B1820, style.get("onAccent"), "already computed filled-button text");
    }

}
