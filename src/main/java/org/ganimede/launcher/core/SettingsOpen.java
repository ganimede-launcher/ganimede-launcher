package org.ganimede.launcher.core;

import java.util.Map;

/**
 * What Settings opens on when asked from elsewhere (issue 237): the page an intent names, and the row that flashes there
 * (three beats of the accent, about 1.5 s; marked meanwhile).
 */
public final class SettingsOpen {
    /** How long a row flashes, and stays marked (ms). */
    public static final int FLASH_MS = 1500;

    /**
     * The page to open for the name {@code requested}: itself when it is a settings page of {@code steps} (page name → its
     * wizard step, below 0 for a settings page); a wizard step, an unknown name or none: {@code first}.
     */
    public static String page(String requested, Map<String, Integer> steps, String first) {
        Integer step = requested == null ? null : steps.get(requested);
        return step != null && step < 0 ? requested : first;
    }

    /** Whether the flashed row is still marked {@code elapsedMs} after its flash began. */
    public static boolean marked(long elapsedMs) {
        return elapsedMs >= 0 && elapsedMs < FLASH_MS;
    }

    /** How strong the flash is at {@code t} of its time (0 to 1, clamped): three beats from nothing to full and back. */
    public static float beat(float t) {
        return (float) Math.abs(Math.sin(3 * Math.PI * Math.max(0, Math.min(1, t))));
    }

    /**
     * How long Settings wait to come back once Ganimede was chosen as the Home (issue 263). 0: at once, before the new Home's
     * first frame, the Home kept hidden, so Android shows one transition and never the Home (seen on API 35 and 36). Elsewhere
     * as before 263: the Home drawn, Settings back once Android's own go-home transition ended, or they land under it.
     * shortcut: API 34 has shell transitions too but was not seen; lower the gate once proven on an API 34 phone.
     */
    public static long afterRoleMs(int sdk) {
        return sdk >= 35 ? 0 : 700;
    }

    /** Whether the Home stays hidden on resume: only when Settings come back at once ({@link #afterRoleMs} 0). */
    public static boolean hidesHome(boolean backToSettings, int sdk) {
        return backToSettings && afterRoleMs(sdk) == 0;
    }

    /**
     * When the Home hidden at onResume ({@link #hidesHome}) shows again without being covered (issue 263; free-form windows,
     * split screen: no onStop): at the focus coming back after Settings took it. A focus lost before that resume does not
     * count (issue 267): the Home would show before Settings cover it. One per Home.
     */
    public static final class Focus {
        private boolean lost;

        /** At onResume; {@code hidden}: the Home was hidden for Settings coming back. */
        public void resumed(boolean hidden) { if (hidden) lost = false; }

        /** At onWindowFocusChanged; true: show the Home now. */
        public boolean focused(boolean hasFocus) {
            boolean show = hasFocus && lost;
            lost = !hasFocus;
            return show;
        }
    }

    private SettingsOpen() { }

    /**
     * Where a restore ends (issue 274): null, the settings page showing now built again; on a wizard step ({@code step} >= 0),
     * the whole setup, so the home-app step, or the wizard's end when Ganimede is the Home app already.
     */
    public static String afterRestore(int step, boolean home) {
        return step < 0 ? null : home ? "W_DONE" : "W_HOME";
    }
}
