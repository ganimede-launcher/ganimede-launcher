package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

/** The widget panel's frame from the design mock (design/genera-widget.py:47-48): 808 dp screen, panel at y=64, 690 high. */
public class PanelFrameTest {
    public static void testThePanelIs64DpFromTheTopAnd54DpAboveTheBottomAsInTheMock() {
        eq(690, 808 - PanelFrame.TOP_DP - PanelFrame.BOTTOM_GAP_DP, "808 - 64 - 54");
    }

    public static void testTheRoomForWidgetsIsThePanelMinusItsHeaderAndBar() {
        eq(554, PanelFrame.capacityDp(690, 72, 64), "690 - 72 - 64");
        eq(1, PanelFrame.capacityDp(100, 72, 64), "a page always holds at least 1 dp");
        eq(1, PanelFrame.capacityDp(0, 72, 64), "no panel height yet");
    }

    public static void testThePanelsLeftCornersAre28Dp() {
        eq(28, PanelFrame.CORNER_DP, "the mock's corner radius");
    }
}
