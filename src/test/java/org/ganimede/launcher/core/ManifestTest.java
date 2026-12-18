package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Home activity as the manifest declares it (the tests run from the module's directory). */
public class ManifestTest {
    /** Issue 287: Settings opt into the system's Back callback (the predictive preview) as the Home does. */
    public static void testSettingsUseTheBackCallback() throws IOException {
        eq("true", attr(activity(".SettingsActivity"), "enableOnBackInvokedCallback"),
                "SettingsActivity opts into the system Back callback");
    }

    /** The opening tag of the activity with this android:name (".MainActivity"). */
    private static String activity(String name) throws IOException {
        Matcher m = Pattern.compile("<activity\\s[^>]*android:name=\"" + Pattern.quote(name) + "\"[^>]*>").matcher(manifest());
        if (!m.find()) throw new AssertionError(name + " is declared in the manifest");
        return m.group();
    }

    /** The value of android:{name} in an opening tag, or null when it is absent. */
    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("android:" + name + "=\"([^\"]*)\"").matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    /** MainActivity's android:configChanges, as a set of names. */
    private static Set<String> homeConfigChanges() throws IOException {
        String c = attr(activity(".MainActivity"), "configChanges");
        return c != null ? new TreeSet<>(Set.of(c.split("\\|"))) : Set.of();
    }

    /**
     * Issue 220: a SIM change (mcc, mnc), a keyboard or d-pad (navigation) and a fold or window resize (smallestScreenSize)
     * do not destroy and rebuild the Home; language, font size and display size still do (they are not listed).
     */
    public static void testHomeSurvivesSimNavigationAndScreenChanges() throws IOException {
        Set<String> have = homeConfigChanges();
        Set<String> missing = new TreeSet<>(Set.of("mcc", "mnc", "navigation", "smallestScreenSize",
                "orientation", "screenSize", "screenLayout", "keyboard", "keyboardHidden", "uiMode"));
        missing.removeAll(have);
        eq(Set.of(), missing, "configChanges MainActivity handles itself");
        Set<String> rebuilt = new TreeSet<>(have);
        rebuilt.retainAll(Set.of("locale", "layoutDirection", "fontScale", "density", "fontWeightAdjustment"));
        eq(Set.of(), rebuilt, "changes that must still rebuild the Home");
    }

    private static String manifest() throws IOException {
        return Files.readString(Path.of("src/main/AndroidManifest.xml"), StandardCharsets.UTF_8);
    }

    /**
     * Issue 233 (was the e2e 20-appicon upgrade step): one app-drawer entry, the .IconDefault alias enabled in the
     * manifest, so an upgrade from any older build (which had IconGray/IconColour) leaves exactly one; MainActivity is HOME.
     */
    public static void testTheOnlyLauncherEntryIsTheEnabledDefaultAlias() throws IOException {
        String xml = manifest();
        Matcher m = Pattern.compile("(?s)<(activity|activity-alias)\\s[^>]*?(/>|>.*?</\\1>)").matcher(xml);
        Set<String> launchers = new TreeSet<>(), homes = new TreeSet<>();
        while (m.find()) {
            Matcher n = Pattern.compile("android:name=\"([^\"]*)\"").matcher(m.group());
            n.find();
            String component = m.group(1) + " " + n.group(1);
            if (m.group().contains("android.intent.category.LAUNCHER"))
                launchers.add(component + (m.group().contains("android:enabled=\"true\"") ? " enabled" : ""));
            if (m.group().contains("android.intent.category.HOME")) homes.add(component);
        }
        eq(Set.of("activity-alias .IconDefault enabled"), launchers, "the components with a LAUNCHER intent-filter");
        eq(Set.of("activity .MainActivity"), homes, "the components with a HOME intent-filter");
        eq(false, xml.contains("IconGray") || xml.contains("IconColour"), "IconGray or IconColour still declared");
    }

    /** Issue 233: after an upgrade, UpgradeReceiver (MY_PACKAGE_REPLACED, not exported) puts the launcher alias back. */
    public static void testTheUpgradeReceiverHearsOnlyOurOwnReplacement() throws IOException {
        Matcher m = Pattern.compile("(?s)<receiver\\s[^>]*android:name=\"\\.UpgradeReceiver\"[^>]*>.*?</receiver>").matcher(manifest());
        if (!m.find()) throw new AssertionError("UpgradeReceiver is declared with an intent-filter");
        eq(true, m.group().contains("android:exported=\"false\""), "UpgradeReceiver is not exported");
        eq(true, m.group().contains("android.intent.action.MY_PACKAGE_REPLACED"), "UpgradeReceiver hears MY_PACKAGE_REPLACED");
    }

    /**
     * Issue 235, kept in JUnit by issue 242 (rule 27): the system starts the "Add to home screen" choice with
     * NEW_TASK | CLEAR_TASK. With the Home's task affinity that cleared the HOME task and opened the choice in it, under the
     * page that asked (Firefox, Chrome): focused, yet nothing seen. PinActivity needs an affinity of its own. An activity
     * without android:taskAffinity takes the application's, else the package name, org.ganimede.launcher.
     */
    public static void testThePinChoiceHasATaskAffinityOtherThanTheHomes() throws IOException {
        Matcher app = Pattern.compile("<application\\s[^>]*>").matcher(manifest());
        if (!app.find()) throw new AssertionError("the manifest has an application element");
        String pkg = Objects.requireNonNullElse(attr(app.group(), "taskAffinity"), "org.ganimede.launcher");
        String home = Objects.requireNonNullElse(attr(activity(".MainActivity"), "taskAffinity"), pkg);
        String pin = Objects.requireNonNullElse(attr(activity(".PinActivity"), "taskAffinity"), pkg);
        eq(false, pin.equals(home), "PinActivity's task affinity (" + pin + ") is the Home's");
    }
}
