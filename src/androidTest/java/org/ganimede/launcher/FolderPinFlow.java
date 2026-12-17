package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static org.ganimede.launcher.FolderPopupFlow.FIXTURE_PKG;
import static org.ganimede.launcher.FolderWidgetKit.CONTACTS;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.content.ComponentName;
import android.widget.ListView;

import androidx.test.espresso.action.ViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * Issue 276 (N3, rule 5): a shortcut pinned from another app (PinActivity, Folders.takesAnotherApp) counts a folder's apps as
 * its pop-up counts them (FolderOrder.drawn over the Home's apps): a work profile's app takes its place. Fixture: a folder
 * with a widget, two columns and more rows of apps than the screen holds, its count even, so one app more is a new row that
 * does not fit; one of its apps is installed only in a real work profile (WorkProfileKit), as an app an IT department gives.
 * The pin request is the fixture's PinPage, as in CoveredTapFlow.
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public final class FolderPinFlow {
    private static final String PIN = GanimedeRule.PKG + ".PinActivity";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final FolderWidgetKit kit = new FolderWidgetKit(ganimede);
    private WorkProfileKit work;

    @Before public void homeRole() throws Exception {
        BackupKit.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG); // a pin request goes to the HOME app
    }

    @After public void close() throws Exception {
        BackupKit.role("add-role-holder android.app.role.HOME " + BackupKit.OTHER_HOME);
        kit.close();
        if (work != null) work.close();
    }

    @Test
    public void aWorkProfileAppTakesItsPlaceInAFullFolder() throws Exception {
        String contacts = ComponentName.unflattenFromString(CONTACTS).getPackageName();
        work = new WorkProfileKit();
        work.install(contacts);
        work.onlyThere(contacts);
        List<String> own = kit.launchable();
        int odd = (own.size() - 1) % 2 == 1 ? own.size() - 1 : own.size() - 2; // own apps before the last one, an odd number
        assertTrue("fixture: too few apps on this device (" + own.size() + ")", odd >= 3);
        Notifications.noClock();
        List<String> widgets = FolderWidgetKit.entries(kit.widgets.stopwatches(1));

        List<String> full = new ArrayList<>(own.subList(0, odd + 1)); // an even number of the device's own apps
        save(full, widgets);
        assertEquals("fixture: the folder's last row is full and the next does not fit, so the pin is refused", full, pin());

        List<String> withWork = new ArrayList<>(own.subList(0, odd));
        withWork.add(work.key(CONTACTS)); // the same count, the last app the work profile's
        save(withWork, widgets);
        assertEquals("the work app takes its place: one app more is a new row, which does not fit", withWork, pin());
    }

    /** The Home's one folder, ConWidget, with these apps and widgets, two columns and its rows past any screen. */
    private void save(List<String> apps, List<String> widgets) throws Exception {
        String folder = new JSONObject(FolderWidgetKit.folder("ConWidget", apps, widgets, FolderWidgetKit.ALL_ROWS)).put("cols", 2).toString();
        assertTrue("fixture saved", ganimede.seed().putString("fav", "f:wid").putString("folder:wid", folder).commit());
    }

    /** A page in front asks to pin its shortcut; the choice's folder picked; the folder's apps once the choice has closed. */
    private List<String> pin() throws Exception {
        Intent page = new Intent().setClassName(FIXTURE_PKG, FIXTURE_PKG + ".PinPage")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ganimede.awaitResumed(PIN, () -> InstrumentationRegistry.getInstrumentation().getTargetContext().startActivity(page));
        ListView choice = (ListView) WidgetPanelKit.capture(isAssignableFrom(ListView.class));
        ViewConditionIdlingResource.await("the choice open", choice, v -> v.hasWindowFocus() && ((ListView) v).getCount() > 0);
        assertEquals("fixture: \"Aggiungi ai preferiti\" and the one folder", 2, choice.getCount());
        ganimede.awaitStage(PIN, Stage.DESTROYED, () -> onData(anything()).inAdapterView(sameInstance(choice)).inRoot(isDialog())
                .atPosition(1).perform(ViewActions.click()), a -> {});
        return kit.savedApps("wid");
    }
}
