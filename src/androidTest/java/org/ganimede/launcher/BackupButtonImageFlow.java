package org.ganimede.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Issue 274, Specifica point 5: the button's own image ("Scegli immagine", files/fab-icon.png) travels in the backup. Each test
 * runs in its own process (Orchestrator), so ButtonIcon's cache starts empty, as on a new phone.
 */
@RunWith(AndroidJUnit4.class)
public final class BackupButtonImageFlow {
    /** The image the user chose, as ButtonIcon saves it: 192x192, of one colour no drawn choice has. */
    private static final int CHOSEN = Color.rgb(0x30, 0x60, 0xA0);

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final WidgetPanelKit widgets = new WidgetPanelKit();

    @After public void close() { widgets.close(); }

    @Test
    public void theButtonImageComesBackOnAClearedPhone() throws Exception {
        File image = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(), ButtonIcon.CUSTOM_FILE);
        Bitmap chosen = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        chosen.eraseColor(CHOSEN);
        try (OutputStream out = new FileOutputStream(image)) { assertTrue(chosen.compress(Bitmap.CompressFormat.PNG, 100, out)); }
        assertTrue(BackupKit.usersHome(ganimede, List.of(), List.of()).putString("fab_icon", "custom").commit());
        Uri file = BackupKit.save(ganimede);
        BackupKit.clearPhone(ganimede, widgets);
        assertTrue("fixture: the phone has no image any more", !image.exists());
        BackupKit.restore(ganimede, file);

        ganimede.launchHome();
        FabIconFlow.awaitOwnImage(); // the button's ground is the decoded fab-icon.png
        assertEquals("the choice stays the own image", "custom", ganimede.prefs().getString("fab_icon", null));
        Bitmap shown = ((BitmapDrawable) WidgetPanelKit.capture(R.id.ganimede_button).getBackground()).getBitmap();
        assertEquals("the backup's image, 192 px wide", 192, shown.getWidth());
        assertEquals("the backup's image, its colour", CHOSEN, shown.getPixel(96, 96));
    }

    /**
     * Lot defect 6, atomicity: a restore that fails after the button's image was written (here the settings cannot be saved:
     * their folder is read-only, as on a full or failing disk) leaves the phone as it was: its own image back in fab-icon.png
     * and no widget id left allocated for the file's widgets. Review defect 1: also its settings as the app reads them, since
     * SharedPreferences applies clear() and the new values in memory before writing the file, and keeps them when the write fails.
     */
    @Test
    public void aRestoreThatCannotSaveLeavesThePhonesImageAndWidgetsAsTheyWere() throws Exception {
        android.content.Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File image = new File(app.getFilesDir(), ButtonIcon.CUSTOM_FILE);
        writePng(image, CHOSEN);
        int feed = BackupKit.bindOne(widgets, "FeedWidget");
        assertTrue(BackupKit.usersHome(ganimede, List.of(), List.of()).putString("fab_icon", "custom").putString("stack", String.valueOf(feed)).commit());
        Uri file = BackupKit.save(ganimede);
        writePng(image, Color.rgb(0xA0, 0x30, 0x60)); // the phone's own image, chosen after the backup
        byte[] own = java.nio.file.Files.readAllBytes(image.toPath());
        java.util.Set<Integer> allocated = ids(app);
        java.util.Map<String, ?> settingsBefore = new java.util.HashMap<>(ganimede.prefs().getAll());

        File settings = new File(app.getDataDir(), "shared_prefs");
        assertTrue("fixture: the settings' folder made read-only", settings.setWritable(false, false));
        try {
            BackupKit.restore(ganimede, file);
            org.junit.Assert.fail("the restore saved its settings in a read-only folder");
        } catch (Exception couldNotSave) {
            // expected: SettingsBackup.restore throws when commit() fails
        } finally {
            assertTrue(settings.setWritable(true, true));
        }
        assertTrue("the phone's own image is back in fab-icon.png", java.util.Arrays.equals(own, java.nio.file.Files.readAllBytes(image.toPath())));
        assertEquals("no widget id left allocated for the file's widgets", allocated, ids(app));
        assertEquals("the settings the app reads are the phone's own, as before the restore", settingsBefore,
                new java.util.HashMap<>(ganimede.prefs().getAll()));
    }

    private static void writePng(File to, int colour) throws java.io.IOException {
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        b.eraseColor(colour);
        try (OutputStream out = new FileOutputStream(to)) { assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, out)); }
    }

    /** The widget ids Ganimede's host (1024) holds now. */
    private static java.util.Set<Integer> ids(android.content.Context app) {
        java.util.Set<Integer> out = new java.util.TreeSet<>();
        for (int id : new android.appwidget.AppWidgetHost(app, 1024).getAppWidgetIds()) out.add(id);
        return out;
    }
}
