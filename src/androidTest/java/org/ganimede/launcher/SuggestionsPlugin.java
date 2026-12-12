package org.ganimede.launcher;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The e2e test plugin (e2e/suggestions, issue 273) as each test wants it: absent, signed like Ganimede, or the foreign build
 * signed with another key. tools/instrument.sh puts both APKs in /data/local/tmp and removes the plugin before and after the
 * run; each test sets its own state here.
 */
final class SuggestionsPlugin {
    static final String PKG = "org.ganimede.suggestions";
    private static final String SAME = "/data/local/tmp/ganimede-suggestions.apk",
            FOREIGN = "/data/local/tmp/ganimede-suggestions-foreign.apk";

    /** Not installed. */
    static void absent() {
        Shell.run("pm uninstall " + PKG);
        assertFalse("the plugin is still installed", installed());
    }

    /** Installed, signed like Ganimede: the permission is granted and checkSignatures matches. */
    static void same() { install(SAME); }

    /** Installed with another key: Android lets Ganimede in (normal permission), only checkSignatures refuses it. */
    static void foreign() { install(FOREIGN); }

    private static void install(String apk) {
        absent();
        String out = Shell.run("pm install " + apk);
        assertTrue("pm install " + apk + ": " + out, out.contains("Success"));
    }

    private static boolean installed() {
        return Shell.run("pm list packages " + PKG).lines().anyMatch(l -> l.trim().equals("package:" + PKG));
    }

    private SuggestionsPlugin() {}
}
