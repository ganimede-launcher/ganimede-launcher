package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.view.MotionEvent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Objects;

/**
 * Issue 278 (S12, user 17/12: «tutto deve funzionare»): only the buttons that give a consent drop a tap reaching them through
 * another app's window (PhotoEngineFlow, SuggestionsSettingsFlow, and here PinActivity's two dialogs, which put another
 * app's shortcut or widget on the Home); every other dialog takes it, so a blue-light filter, a dimmer or a chat bubble
 * blocks nothing. The taps are WidgetPanelKit.tapThroughAnotherWindow; the views are the dialogs' own ids: ask_positive,
 * and Android's text1 (a list item of AlertDialog) and button1 (AlertDialog's positive button) where Ganimede sets none.
 */
@RunWith(AndroidJUnit4.class)
public final class CoveredTapFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private ActivityScenario<Activity> settings;

    @After public void close() throws Exception {
        if (settings != null) settings.close();
        BackupKit.role("add-role-holder android.app.role.HOME " + BackupKit.OTHER_HOME);
    }

    /** An ordinary Settings dialog, «Tornare alla dimensione standard?» of the folders' Icone: «Sì» works under a blue-light filter. */
    @Test public void anOrdinaryDialogTakesATapUnderABlueLightFilter() {
        assertTrue(ganimede.seed().putInt("folder_icon", 56).commit());
        settings = FolderFaderKit.openGlobal();
        FolderFaderKit.pick(R.id.folder_fader_icon);
        onView(FolderFaderKit.rail(R.id.settings_position_reset)).perform(click());
        WidgetPanelKit.inFocusedDialog(R.id.ask_positive).perform(WidgetPanelKit.tapThroughAnotherWindow(MotionEvent.FLAG_WINDOW_IS_OBSCURED));
        assertFalse("«Sì» of «Tornare alla dimensione standard?» dropped a tap under another app's window (a blue-light filter):"
                + " the folders still have their own icon size", ganimede.prefs().contains("folder_icon"));
    }

    /** A page asking to pin its shortcut: «★ Aggiungi ai preferiti» (no folders: the only choice) takes no covered tap. */
    @Test public void aShortcutRequestTakesNoCoveredTap() throws Exception {
        assertTrue(ganimede.seed().commit());
        String favourites = ganimede.prefs().getString("fav", null);
        pinRequest(false);
        PhotoEngineFlow.dropsCoveredTaps(android.R.id.text1, "«★ Aggiungi ai preferiti» of a page's shortcut request",
                () -> !Objects.equals(favourites, ganimede.prefs().getString("fav", null)));
    }

    /** An app asking to pin its widget: «Aggiungi» takes no covered tap. Binding is granted, so a tap let through adds it at once. */
    @Test public void aWidgetRequestTakesNoCoveredTap() throws Exception {
        assertTrue(ganimede.seed().commit());
        Shell.run("appwidget grantbind --package " + GanimedeRule.PKG);
        pinRequest(true);
        PhotoEngineFlow.dropsCoveredTaps(android.R.id.button1, "«Aggiungi» of an app's widget request",
                () -> ganimede.prefs().contains("stack"));
    }

    /** Ganimede the HOME app, the fixture's page in front asks to pin its shortcut (or its widget); PinActivity asks where. */
    private void pinRequest(boolean widget) throws Exception {
        BackupKit.role("add-role-holder android.app.role.HOME " + GanimedeRule.PKG);
        Intent page = new Intent().setClassName("org.ganimede.fixture", "org.ganimede.fixture.PinPage")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("widget", widget);
        ganimede.awaitResumed(GanimedeRule.PKG + ".PinActivity",
                () -> InstrumentationRegistry.getInstrumentation().getTargetContext().startActivity(page));
    }
}
