package org.ganimede.launcher.core;

/** The widget panel's frame from the design mock (808 dp screen, panel at y=64, 690 high), in dp. */
public final class PanelFrame {
    public static final int CORNER_DP = 28;
    /** The panel starts 64 dp from the top and ends 54 dp above the bottom, further in when a system bar needs more. */
    public static final int TOP_DP = 64, BOTTOM_GAP_DP = 54;

    /** The room for widgets: the panel minus its header and bar, never less than 1 dp. */
    public static int capacityDp(int panelDp, int headerDp, int barDp) {
        return Math.max(1, panelDp - headerDp - barDp);
    }

    private PanelFrame() {}
}
