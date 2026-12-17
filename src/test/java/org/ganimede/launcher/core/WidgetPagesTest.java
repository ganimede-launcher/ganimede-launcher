package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;
import static org.ganimede.launcher.Expect.yes;

import java.util.List;
import java.util.Map;

public class WidgetPagesTest {
    public static void testReorderOfASpilledPageReplacesOnlyItsSavedSlotsAndKeepsHeights() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1:60,2,3:90|4:40");
        List<List<WidgetPages.Widget>> shown = WidgetPages.spill(saved, Map.of("2", 100), 160);
        eq("1:60,2|3:90|4:40", WidgetPages.serialize(shown), "saved page 1,2,3 is shown as [1,2][3]");
        List<WidgetPages.Widget> before = shown.get(0);
        List<WidgetPages.Widget> after = WidgetPages.reorderAt(List.of(before), "1", 150, Map.of("2", 100)).get(0);
        eq("2,1:60,3:90|4:40", WidgetPages.serialize(WidgetPages.reorderShownPage(saved, before, after)),
                "the visible reorder keeps the overflow widget and the saved page boundary");
        eq("1:60,2,3:90|4:40", WidgetPages.serialize(saved), "merging does not mutate the saved model");
        eq("1:60,2|3:90|4:40", WidgetPages.serialize(shown), "merging does not mutate the displayed model");
    }

    public static void testDropBelowTheSecondWidgetReordersOnlyItsPageAndKeepsHeights() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1:80,2:160|3:90");
        eq("2:160,1:80|3:90", WidgetPages.serialize(WidgetPages.reorderAt(saved, "1", 230, Map.of())),
                "a release below the second widget inserts after it, with both chosen heights");
        eq("1:80,2:160|3:90", WidgetPages.serialize(saved), "the input model is unchanged");
    }

    public static void testDropAboveTheFirstWidgetMovesUpUsingNaturalHeights() {
        eq("2,1,3|4", WidgetPages.serialize(WidgetPages.reorderAt(WidgetPages.parse("1,2,3|4"), "2", 10,
                Map.of("1", 200, "2", 40, "3", 100, "4", 90))),
                "natural heights locate the first midpoint at 100; release at 10 inserts before it");
    }

    public static void testDropPositionUsesChosenHeightBeforeNaturalHeightAndTheSourceSpace() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1:80,2:200,3");
        Map<String, Integer> natural = Map.of("1", 300, "2", 20, "3", 100);
        eq("1:80,2:200,3", WidgetPages.serialize(WidgetPages.reorderAt(saved, "1", 179, natural)),
                "before the true midpoint the first widget stays above the second");
        eq("2:200,1:80,3", WidgetPages.serialize(WidgetPages.reorderAt(saved, "1", 181, natural)),
                "the second midpoint is 80 + 200/2 = 180 in the pre-drop layout, not 90 or 100");
        eq("1:80,2:200,3", WidgetPages.serialize(saved), "reordering never mutates the source");
    }

    public static void testDropInTheMiddleUsesUnequalNaturalHeights() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1,2,3|4");
        Map<String, Integer> natural = Map.of("1", 60, "2", 200, "3", 100, "4", 90);
        eq("1,3,2|4", WidgetPages.serialize(WidgetPages.reorderAt(saved, "3", 159, natural)),
                "the second midpoint is 60 + 200/2 = 160, so 159 inserts before it");
        eq("1,2,3|4", WidgetPages.serialize(WidgetPages.reorderAt(saved, "3", 161, natural)),
                "after that midpoint the source keeps its last slot");
    }

    public static void testDropAtAMidpointInsertsAfterAndClampsToThePageEnds() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1:80,2:200,3:100");
        eq("2:200,1:80,3:100", WidgetPages.serialize(WidgetPages.reorderAt(saved, "1", 180, Map.of())),
                "an exact midpoint belongs to the slot after that widget");
        eq("3:100,1:80,2:200", WidgetPages.serialize(WidgetPages.reorderAt(saved, "3", -100, Map.of())),
                "above content means first in this page");
        eq("2:200,3:100,1:80", WidgetPages.serialize(WidgetPages.reorderAt(saved, "1", 10000, Map.of())),
                "below content means last in this page, not another page");
    }

    public static void testStoredPagesAndOptionalHeightsRoundTrip() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.parse("12:180,13|14");
        eq("12:180,13|14", WidgetPages.serialize(pages), "pages and the chosen height");
        eq(180, pages.get(0).get(0).height, "the chosen height");
        eq(0, pages.get(0).get(1).height, "a widget starts at its natural height");
        eq("13", pages.get(0).get(1).id, "the natural-height widget id");
    }

    public static void testAnOldStackIsOnePageAndIsNotMigrated() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.parse("1,2,3,4");
        eq(1, pages.size(), "one old page");
        eq("1,2,3,4", WidgetPages.serialize(pages), "the old value stays byte-for-byte the same");
    }

    public static void testTargetsNameAStackPageOrAFolder() {
        eq(0, WidgetPages.pageOf("stack"), "the first page");
        eq(0, WidgetPages.pageOf("stack:1"), "the first numbered page");
        eq(2, WidgetPages.pageOf("stack:3"), "the third page");
        eq(-1, WidgetPages.pageOf("f3"), "a folder");
        eq(-1, WidgetPages.pageOf("button"), "the button pop-up is a folder too");
    }

    public static void testHostileTargetsAndStoredPiecesDoNotThrow() {
        eq(-1, WidgetPages.pageOf(null), "a missing target");
        eq(-1, WidgetPages.pageOf("stack:"), "a missing page number");
        eq(-1, WidgetPages.pageOf("stack:abc"), "a non-numeric page");
        eq(-1, WidgetPages.pageOf("stack:-1"), "a negative page");
        eq(-1, WidgetPages.pageOf("stack:0"), "page zero is not a target");
        eq("1|2,3,4|5:200", WidgetPages.serialize(WidgetPages.parse("1,,|:180,2:,3:no,4:-2||5:200")),
                "empty pieces disappear and malformed heights become natural");
        eq("", WidgetPages.serialize(WidgetPages.parse(null)), "a missing stack is empty");
    }

    public static void testAddRemoveAndMoveDeleteEmptyPages() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.parse("1,2|3");
        pages = WidgetPages.add(pages, 1, "4", Map.of(), 1000);
        eq("1,2|3,4", WidgetPages.serialize(pages), "added to the requested page");
        pages = WidgetPages.remove(pages, "1");
        eq("2|3,4", WidgetPages.serialize(pages), "removed from a non-empty page");
        pages = WidgetPages.remove(pages, "2");
        eq("3,4", WidgetPages.serialize(pages), "the empty page disappears");
    }

    public static void testAddKeepsANaturalHeightWidgetOnTheRequestedPageWhenItFits() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.add(WidgetPages.parse("1|3"), 0, "2",
                Map.of("1", 60, "2", 40, "3", 30), 100);
        eq("1,2|3", WidgetPages.serialize(pages), "the exact remaining capacity belongs to the requested page");
        eq(0, pages.get(0).get(1).height, "a newly added widget always keeps its natural height");
    }

    public static void testAddSavesANewPageImmediatelyAfterTheRequestedOneWhenItDoesNotFit() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.add(WidgetPages.parse("1:80,2|3"), 0, "4",
                Map.of("1", 10, "2", 20, "3", 30, "4", 30), 100);
        eq("1:80,2|4|3", WidgetPages.serialize(pages),
                "the chosen height counts and the later saved page moves after the new one");
        eq("5|6", WidgetPages.serialize(WidgetPages.add(WidgetPages.parse("5"), 9, "6",
                Map.of("5", 20, "6", 500), 100)), "a missing target still becomes the last page");
    }

    public static void testSpillNeverCutsWidgetsAndAnOversizedOneStaysAlone() {
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse("1,2,3|4");
        Map<String, Integer> heights = Map.of("1", 80, "2", 130, "3", 70, "4", 500);
        eq("1|2,3|4", WidgetPages.serialize(WidgetPages.spill(saved, heights, 200)),
                "overflow moves whole widgets and does not cross a saved page boundary");
        eq("1|4|2", WidgetPages.serialize(WidgetPages.spill(WidgetPages.parse("1,4,2"), heights, 200)),
                "a widget taller than the page occupies a page by itself without being cut");
    }

    public static void testRotationOnlyChangesTheDisplayedCopy() {
        String stack = "1:120,2|3,4:90";
        List<List<WidgetPages.Widget>> saved = WidgetPages.parse(stack);
        Map<String, Integer> heights = Map.of("1", 60, "2", 100, "3", 80, "4", 90);
        eq("1:120|2|3|4:90", WidgetPages.serialize(WidgetPages.spill(saved, heights, 130)),
                "a smaller screen spills widgets only for display");
        eq(stack, WidgetPages.serialize(WidgetPages.spill(saved, heights, 300)),
                "the original capacity restores the original pages");
        eq(stack, WidgetPages.serialize(saved), "spill never changes the stored model");
    }

    public static void testReleasingTheHandleSavesTheHeightOfThatWidgetOnly() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.resize(WidgetPages.parse("1,2:90|3"), "1", 140);
        eq("1:140,2:90|3", WidgetPages.serialize(pages), "the chosen height joins the stored widget");
        eq("1,2:90|3", WidgetPages.serialize(WidgetPages.resize(pages, "1", 0)), "zero is the natural height again");
        eq("1:140,2:90|3", WidgetPages.serialize(WidgetPages.resize(pages, "9", 50)), "an unknown widget changes nothing");
    }

    public static void testHandleHeightGoesInFourDpStepsAndStopsAtThePageBottom() {
        eq(100, WidgetPages.handleHeight(101, 0, 300), "a step is 4 dp");
        eq(104, WidgetPages.handleHeight(103, 0, 300), "the nearest step");
        eq(220, WidgetPages.handleHeight(500, 80, 300), "the bottom of the page, below the other widgets, stops it");
        eq(299, WidgetPages.handleHeight(500, 1, 300), "the bottom is a stop even off the 4 dp grid");
    }

    public static void testTheHandleNeverLeavesAWidgetSmallerThanAFingerCanPress() {
        eq(48, WidgetPages.handleHeight(-50, 0, 300), "a negative request stops at 48 dp, the handle's own height");
        eq(48, WidgetPages.handleHeight(4, 0, 300), "the old one-step minimum of 4 dp is gone");
        eq(48, WidgetPages.handleHeight(20, 100, 300), "room is not the limit when the request is below 48 dp");
        eq(60, WidgetPages.handleHeight(500, 240, 300), "the page bottom still caps a taller request, when the room is 48 dp or more");
    }

    public static void testAStackTargetIsNeverAFolder() {
        yes(WidgetPages.isStack("stack"), "the first page");
        yes(WidgetPages.isStack("stack:3"), "a numbered page");
        yes(WidgetPages.isStack("stack:0"), "page zero is still the stack: it must not become a folder");
        yes(WidgetPages.isStack("stack:abc"), "a damaged page number is still the stack");
        yes(WidgetPages.isStack("stack:"), "a missing page number is still the stack");
        yes(!WidgetPages.isStack("f3"), "a folder");
        yes(!WidgetPages.isStack("button"), "the button pop-up");
        yes(!WidgetPages.isStack(null), "a missing target");
    }

    public static void testAWidgetTallerThanThePageIsDrawnAtThePageHeightOnly() {
        eq(300, WidgetPages.shownHeight(300, 700), "a widget that fits is drawn as it is");
        eq(700, WidgetPages.shownHeight(900, 700), "a taller one is drawn at the page height");
        eq(700, WidgetPages.shownHeight(700, 700), "exactly the page height is not cut");
        eq(900, WidgetPages.shownHeight(900, 0), "a page not laid out yet (capacity 0) changes nothing");
    }

    public static void testWidgetsWhoseProviderIsGoneLeaveTheStackAndEmptyPagesWithThem() {
        List<List<WidgetPages.Widget>> pages = WidgetPages.parse("1,2|3|4:90");
        eq("2|4:90", WidgetPages.serialize(WidgetPages.keepOnly(pages, java.util.Set.of("2", "4"))),
                "gone ids leave, a page left empty disappears, a chosen height stays");
        eq("", WidgetPages.serialize(WidgetPages.keepOnly(pages, java.util.Set.of())), "no provider left, no page");
        eq("1,2|3|4:90", WidgetPages.serialize(WidgetPages.keepOnly(pages, java.util.Set.of("1", "2", "3", "4"))),
                "all present: nothing changes");
    }

    /**
     * Issue 274, lot defect 1: a restored widget waiting for Android's bind window (refused, or allowed without "always") or
     * for its own setup has no AppWidgetProviderInfo yet, but it is not gone: it stays in the stack, as a placeholder, with
     * its height. Expected API: WidgetPages.keepOnly(pages, Set<String> present, Set<Integer> waiting).
     */
    public static void testAWidgetWaitingForItsBindOrSetupStaysInTheStack() {
        List<List<WidgetPages.Widget>> restored = WidgetPages.parse("21:648|22");
        eq("21:648|22", WidgetPages.serialize(WidgetPages.keepOnly(restored, java.util.Set.of(), java.util.Set.of(21, 22))),
                "both restored widgets wait for the bind Android refused: the panel keeps them, pages and the feed's 648 dp too");
        eq("21:648", WidgetPages.serialize(WidgetPages.keepOnly(restored, java.util.Set.of(), java.util.Set.of(21))),
                "one waiting, the other gone (its app removed): only the gone one leaves, with its page");
        eq("21:648|22", WidgetPages.serialize(WidgetPages.keepOnly(restored, java.util.Set.of("22"), java.util.Set.of(21))),
                "one bound, one still waiting: both stay");
        eq("", WidgetPages.serialize(WidgetPages.keepOnly(restored, java.util.Set.of(), java.util.Set.of())),
                "nothing bound and nothing waiting: the panel is empty, as before");
    }

    // shownPageOf(shown, id): the index, in the pages spill() returns, of the page that holds the widget; -1 when none does.

    public static void testAWidgetAddedWhereItFitsIsShownOnThePageItWasAddedTo() {
        Map<String, Integer> heights = Map.of("1", 100, "2", 100, "3", 50, "9", 100);
        List<List<WidgetPages.Widget>> added = WidgetPages.add(WidgetPages.parse("1,2|3"), 0, "9", heights, 400);
        eq(0, WidgetPages.shownPageOf(WidgetPages.spill(added, heights, 400), "9"), "it fits the first page: the first page is shown");
    }

    public static void testAWidgetThatStartedAPageOfItsOwnIsShownOnThatNewPage() {
        Map<String, Integer> heights = Map.of("1", 100, "2", 100, "3", 50, "9", 100);
        List<List<WidgetPages.Widget>> added = WidgetPages.add(WidgetPages.parse("1,2|3"), 0, "9", heights, 250);
        eq(1, WidgetPages.shownPageOf(WidgetPages.spill(added, heights, 250), "9"), "it did not fit: its own page, the second one");
        eq(2, WidgetPages.shownPageOf(WidgetPages.spill(added, heights, 250), "3"), "the old second page moved one on");
    }

    public static void testAWidgetThatTheDisplaySpillsOntoAFollowingPageIsShownThere() {
        Map<String, Integer> heights = Map.of("1", 100, "2", 100, "9", 100);
        List<List<WidgetPages.Widget>> added = WidgetPages.parse("1,2,9"); // saved together on page 1, as an old add would
        eq(1, WidgetPages.shownPageOf(WidgetPages.spill(added, heights, 250), "9"), "saved on page 1, displayed on page 2");
    }

    public static void testAWidgetThatIsNotOnAnyPageIsShownNowhere() {
        eq(-1, WidgetPages.shownPageOf(WidgetPages.spill(WidgetPages.parse("1|2"), Map.of(), 400), "7"), "an unknown widget");
        eq(-1, WidgetPages.shownPageOf(WidgetPages.parse(""), "1"), "no pages");
        eq(-1, WidgetPages.shownPageOf(WidgetPages.parse("1"), null), "no id");
    }

    // moveToNeighbour(pages, id, direction, naturalHeights, capacity): direction +1 = next page, -1 = previous page.

    private static final Map<String, Integer> HUNDRED = Map.of("1", 100, "2", 100, "3", 100, "4", 100, "9", 100);

    private static String moved(String stored, String id, int direction, int capacity) {
        return WidgetPages.serialize(WidgetPages.moveToNeighbour(WidgetPages.parse(stored), id, direction, HUNDRED, capacity));
    }

    public static void testAWidgetMovedRightJoinsTheNextPageWhenItFitsAndTheEmptiedPageGoes() {
        eq("2,1", moved("1|2", "1", 1, 250), "100 + 100 fits 250: it joins the end of the next page, page 1 is gone");
        eq("2,1", moved("1|2", "1", 1, 200), "an exact fit is a fit");
    }

    public static void testAWidgetMovedRightThatDoesNotFitGetsANewPageRightAfter() {
        eq("4|1|2,3", moved("1,4|2,3", "1", 1, 250), "200 + 100 > 250: a new page between, the old one keeps the rest");
        eq("1|2", moved("1,2", "2", 1, 250), "on the last page the next page is a new one");
    }

    public static void testAWidgetMovedLeftJoinsThePreviousPageWhenItFits() {
        eq("1,2", moved("1|2", "2", -1, 250), "it joins the end of the previous page and its own page is gone");
    }

    public static void testAWidgetMovedLeftThatDoesNotFitGetsANewPageRightBefore() {
        eq("1,3|2|4", moved("1,3|2,4", "2", -1, 250), "the previous page is full: a new page before its old one");
    }

    public static void testAWidgetOnTheFirstPageCannotGoFurtherLeft() {
        eq("1,2|3", moved("1,2|3", "1", -1, 250), "nothing changes");
        eq("1", moved("1", "1", -1, 250), "a lone widget on the only page stays");
    }

    public static void testAWidgetKeepsItsChosenHeightAndThatHeightCountsForTheFit() {
        eq("2,1:150", moved("1:150|2", "1", 1, 250), "150 + 100 fits and the height travels with it");
        eq("9|1:200|2:100", moved("9,1:200|2:100", "1", 1, 250), "200 + 100 does not fit the next page's 250");
    }

    public static void testMovingAnUnknownWidgetOrANoDirectionChangesNothing() {
        eq("1|2", moved("1|2", "7", 1, 250), "an unknown id");
        eq("1|2", moved("1|2", null, 1, 250), "no id");
        eq("1|2", moved("1|2", "1", 0, 250), "no direction");
    }

    // ---- issue 237: "Move to…" between a folder (one page: "12:200,34") and the panel's stack

    public static void testAWidgetMovedInIsFirstOnTheFirstPageWithItsHeight() {
        eq(java.util.Optional.of(new WidgetPages.Moved("", "9:100,1,2|3")), WidgetPages.moved("9:100", "1,2|3", "9"),
                "from a folder into the panel: first place of the first page, with its 100 dp");
        eq(java.util.Optional.of(new WidgetPages.Moved("", "9:100")), WidgetPages.moved("9:100", "", "9"), "an empty panel: a page of its own");
        eq(java.util.Optional.of(new WidgetPages.Moved("", "9,1,2|3")), WidgetPages.moved("9", "1,2|3", "9"), "no height chosen: still none, the natural one");
        // the saved boundaries stay; what no longer fits the first page is shown on the next ones, whole
        eq("9:200,1|2|3", WidgetPages.serialize(WidgetPages.spill(WidgetPages.parse("9:200,1,2|3"), Map.of("1", 150, "2", 150), 400)),
                "capacity 400: 9 (200) and 1 (150) fit, 2 (150) would make 500 and is shown on a page after, 3 keeps its own");
    }

    public static void testAWidgetMovedOutLeavesNoEmptyPageAndTakesItsHeight() {
        eq(java.util.Optional.of(new WidgetPages.Moved("1|3", "9:100,56")), WidgetPages.moved("1,9:100|3", "56", "9"),
                "from the panel into a folder: out of its page, first in the folder, with its 100 dp");
        eq(java.util.Optional.of(new WidgetPages.Moved("1", "9")), WidgetPages.moved("1|9", "", "9"), "the page it leaves empty goes, as with a removal");
        eq(java.util.Optional.of(new WidgetPages.Moved("", "9")), WidgetPages.moved("9", "", "9"), "the panel's last widget: an empty stack");
    }

    // moveTo(pages, shown, id, page, dropY, naturalHeights, capacity): dropped on the shown page `page` at dropY dp (issue 307).

    private static String dropped(String stored, String id, int page, int dropY, int capacity) {
        List<List<WidgetPages.Widget>> pages = WidgetPages.parse(stored);
        return WidgetPages.serialize(WidgetPages.moveTo(pages, WidgetPages.spill(pages, HUNDRED, capacity), id, page, dropY, HUNDRED, capacity));
    }

    public static void testAWidgetDroppedOnAnyPageStaysThereWhereItFits() {
        eq("1,3|2", dropped("1|2|3", "3", 0, 300, 400), "third page to the first, below its widget; the emptied page goes");
        eq("2|3,1", dropped("1|2|3", "1", 2, 300, 400), "first page to the third");
        eq("2|1:150,3", dropped("1:150|2|3", "1", 2, 10, 400), "above the other widget, with its height");
        eq("3|1,4,2", dropped("4,3|1,2", "4", 1, 90, 400), "between two widgets");
        eq("1,3|2", dropped("1|2|3", "3", 0, 300, 200), "an exact fit is a fit");
    }

    public static void testAWidgetDroppedOnAFullPageGetsAPageBesideIt() {
        eq("1,2|9|3", dropped("1,2|3|9", "9", 0, 0, 250), "from the right: right after the full page");
        eq("3|9|1,2", dropped("9|3|1,2", "9", 2, 0, 250), "from the left: right before it");
    }

    public static void testAWidgetDroppedOnAPageThatIsOnlyShownGoesAmongItsWidgets() {
        eq("1,2|3,9", dropped("1,2,3|9", "9", 1, 300, 250), "3 has no room beside 1 and 2: its shown page takes 9, and is a page from now on");
        eq("1,2|9,3", dropped("1,2,3|9", "9", 1, 0, 250), "before 3, not back beside 1 and 2");
        eq("2|1,3", dropped("1,2,3", "1", 1, 0, 250), "between two shown parts of one saved page");
        eq("2|1|3", dropped("1,2,3", "1", 2, 300, 150), "no room there: a page of its own beside it, from the left");
        eq("1|3|2", dropped("1,2,3", "3", 0, 300, 150), "and from the right");
        eq("1,9,2|3", dropped("1,2|3|9", "9", 0, 60, 300), "a page with room");
    }

    public static void testADropOnItsOwnPageReordersAndAnImpossibleOneChangesNothing() {
        eq("2,1|3", dropped("1,2|3", "1", 0, 300, 250), "its own page: the same rule as a reorder");
        eq("1|2", dropped("1|2", "7", 0, 0, 250), "an unknown widget");
        eq("1|2", dropped("1|2", "1", 5, 0, 250), "no such page");
        List<List<WidgetPages.Widget>> older = WidgetPages.parse("1|3"), now = WidgetPages.parse("1|2");
        eq("1|2", WidgetPages.serialize(WidgetPages.moveTo(now, older, "1", 1, 0, HUNDRED, 250)), "the page drawn is gone meanwhile");
    }
}
