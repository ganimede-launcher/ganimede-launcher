package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

public class AccessTest {
    public static void testAGrantedPermissionAsksNothing() {
        eq(Access.Step.GRANTED, Access.next(true, false, true), "already granted");
    }

    public static void testTheFirstTapAsksAndTheTapAfterABackStillAsks() {
        eq(Access.Step.ASK, Access.next(false, false, false), "never asked: ask");
        yes(!Access.records(false, false, false), "a window closed with Back is not recorded, so asked stays false and no rationale shows");
        eq(Access.Step.ASK, Access.next(false, false, false), "after Back: the next tap asks again, not App info");
    }

    public static void testARealRefusalIsRecordedAndASecondOneSendsToAppInfo() {
        yes(Access.records(false, true, false), "denied with the rationale on: a real refusal");
        eq(Access.Step.ASK, Access.next(false, true, true), "asked before but the rationale is on: ask again");
        eq(Access.Step.APP_INFO, Access.next(false, false, true), "asked before, no rationale: Android stopped asking");
    }

    public static void testBackAndGrantsAreNotRecorded() {
        yes(!Access.records(false, false, false), "closed with Back: denied but no rationale");
        yes(!Access.records(true, true, false), "granted: nothing to record");
    }

    public static void testTwoRefusalsWithoutAWindowInARowAreARefusal() {
        yes(!Access.records(false, false, false), "the first may be Back");
        yes(Access.records(false, false, true), "the second in a row: Android no longer asks (refused before this was recorded, or by policy)");
        eq(Access.Step.APP_INFO, Access.next(false, false, true), "so the next tap opens App info");
        yes(!Access.records(true, false, true), "granted: nothing to record");
    }
}
