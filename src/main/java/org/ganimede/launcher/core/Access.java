package org.ganimede.launcher.core;

/** The decisions of asking for a runtime permission and of explaining a special access. */
public final class Access {
    /** What a tap on a permission row does now. */
    public enum Step { GRANTED, ASK, APP_INFO }

    private Access() {}

    /** Android stops asking after two refusals (no rationale any more, though one was already recorded): then App info. */
    public static Step next(boolean granted, boolean rationale, boolean askedBefore) {
        return granted ? Step.GRANTED : !rationale && askedBefore ? Step.APP_INFO : Step.ASK;
    }

    /**
     * Only a real refusal counts: a window closed with Back is reported as denied but leaves the rationale off. So does Android
     * when it no longer asks, with no window at all; the second such answer in a row counts, or the taps would stay dead.
     */
    public static boolean records(boolean granted, boolean rationaleAfter, boolean unansweredBefore) {
        return !granted && (rationaleAfter || unansweredBefore);
    }
}
