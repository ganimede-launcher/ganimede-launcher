package org.ganimede.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

/**
 * Issue 278 (S3, S4): a consent given on this phone is not given by someone else's backup file. «Ripristina un backup» of a
 * file written here (in the app's cache, as BackupKit), restored by the app's own SettingsBackup; prefs by file name.
 */
@RunWith(AndroidJUnit4.class)
public final class BackupConsentFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    private static File file() {
        return new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(), "ganimede-backup-278.json");
    }

    @After public void deleteFile() {
        assertTrue("the test's backup file deleted", !file().exists() || file().delete());
    }

    /** A backup file as «Crea un backup» writes it (app, version, each value with its type tag), holding these texts. */
    private static Uri backup(Map<String, String> texts) throws Exception {
        JSONObject values = new JSONObject().put("fav", new JSONObject().put("t", "s").put("v", BackupKit.APPS.get(0)));
        for (Map.Entry<String, String> e : texts.entrySet()) values.put(e.getKey(), new JSONObject().put("t", "s").put("v", e.getValue()));
        String json = new JSONObject().put("app", "ganimede-launcher").put("version", 1).put("values", values).toString();
        Files.write(file().toPath(), json.getBytes(StandardCharsets.UTF_8));
        return Uri.fromFile(file());
    }

    @Test
    public void aFileCannotTurnOnThePhotoEngine() throws Exception {
        assertTrue(ganimede.seed().putString("photo_engine", "None").commit());
        BackupKit.restore(ganimede, backup(Map.of("photo_engine", "Google Lens")));
        assertEquals("the file turned on «Google Lens» without its dialog: photos would go to a non-free service unasked",
                "None", ganimede.prefs().getString("photo_engine", "None"));
    }

    @Test
    public void aRestoreKeepsThePhotoEngineAcceptedHere() throws Exception {
        assertTrue(ganimede.seed().putString("photo_engine", "Bing").commit());
        BackupKit.restore(ganimede, backup(Map.of()));
        assertEquals("«Bing», accepted in its dialog on this phone, after restoring a file without a photo engine",
                "Bing", ganimede.prefs().getString("photo_engine", "None"));
    }

    @Test
    public void aFileWithAnotherSearchServiceTurnsSuggestionsOff() throws Exception {
        assertTrue(ganimede.seed().putString("engine", "DuckDuckGo").putBoolean("web_suggestions", true).commit());
        BackupKit.restore(ganimede, backup(Map.of("engine", "Google")));
        assertEquals("the file's engine is restored", "Google", ganimede.prefs().getString("engine", "DuckDuckGo"));
        assertNotEquals("consent given for DuckDuckGo, the file brings Google: Suggestions still on would send what is typed to Google",
                Boolean.TRUE, ganimede.prefs().getAll().get("web_suggestions"));
    }
}
