package org.ganimede.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Issue 270, defect 1: org.json reads by recursion, and a StackOverflowError passes every catch (Exception) of the restore and
 * of the Home. A folder or a link list nested deep inside a good file is left out of a restore and the rest comes back, also
 * when it hides its depth behind org.json's leniency (lot 270-267, defects 1 and 3: '"', comments, unquoted words); and the
 * Home reading such a value already stored (Layout's folders, Sunflower's links) takes it as broken, never an Error that takes
 * the app down. Each runs on a thread with a short stack, as a Home thread shorter than the restore's: the depth overflows
 * there for sure. A whole file nested deep fails on the file thread, whose catch takes StackOverflowError (SettingsPages.FileJob;
 * lot defect 4: no check of its own in SettingsBackup.restore).
 */
@RunWith(AndroidJUnit4.class)
public final class BackupNestingFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    private static Context app() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }

    /** A backup file with this text, in the app's cache. */
    private static Uri file(String text) throws Exception {
        File f = new File(app().getCacheDir(), "ganimede-backup-270.json");
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        return Uri.fromFile(f);
    }

    private void restore(Uri u) throws Exception {
        new SettingsBackup(app(), ganimede.prefs()).restore(u);
    }

    /** 30 000 arrays one inside the other: 60 000 characters, inside the 64 KB a value may hold. */
    private static final String DEEP = "[".repeat(30_000) + "]".repeat(30_000);

    private interface Work { void run() throws Exception; }

    /** Runs {@code work} on a thread with a stack of {@code kb} KB; anything thrown there, an Error included, fails the test. */
    private static void onAShortStack(int kb, String what, Work work) throws InterruptedException {
        Throwable[] escaped = new Throwable[1];
        Thread t = new Thread(null, () -> {
            try {
                work.run();
            } catch (Throwable e) {
                escaped[0] = e;
            }
        }, "short-stack", kb * 1024L);
        t.start();
        t.join();
        if (escaped[0] instanceof AssertionError a) throw a;
        if (escaped[0] != null) throw new AssertionError(what + ": " + escaped[0].getClass().getName() + " escaped", escaped[0]);
    }

    private static JSONObject text(String v) throws Exception { return new JSONObject().put("t", "s").put("v", v); }

    @Test
    public void aFolderAndALinkListNestedDeepAreLeftOutAndTheRestComesBack() throws Exception {
        ganimede.seed().commit();
        JSONObject values = new JSONObject()
                .put("folder:1", text("{\"name\":\"Lavoro\",\"apps\":" + DEEP + "}"))
                .put("custom_shortcuts", text(DEEP))
                .put("font", text("monospace"));
        restore(file(new JSONObject().put("app", "ganimede-launcher").put("version", 1).put("values", values).toString()));
        assertFalse("a folder 30 000 deep: left out", ganimede.prefs().contains("folder:1"));
        assertFalse("a link list 30 000 deep: left out", ganimede.prefs().contains("custom_shortcuts"));
        assertEquals("the rest of the file comes back", "monospace", ganimede.prefs().getString("font", null));
    }

    @Test
    public void aFolderAndALinkListHidingTheirDepthAreLeftOutAndTheRestComesBack() throws Exception {
        ganimede.seed().commit();
        JSONObject values = new JSONObject()
                .put("folder:1", text("{\"name\":'\"',\"apps\":" + DEEP + "}"))
                .put("custom_shortcuts", text("[{\"name\":'\"'}," + DEEP + "]"))
                .put("font", text("monospace"));
        Uri u = file(new JSONObject().put("app", "ganimede-launcher").put("version", 1).put("values", values).toString());
        onAShortStack(512, "a restore of a folder and a link list 30 000 deep behind '\"'", () -> restore(u));
        assertFalse("a folder 30 000 deep behind a name '\"': left out", ganimede.prefs().contains("folder:1"));
        assertFalse("a link list 30 000 deep behind a link named '\"': left out", ganimede.prefs().contains("custom_shortcuts"));
        assertEquals("the rest of the file comes back", "monospace", ganimede.prefs().getString("font", null));
    }

    @Test
    public void aFolderStoredNestedDeepIsReadAsBroken() throws Exception {
        assertTrue(ganimede.seed().putString("folder:9", "{\"name\":\"Lavoro\",\"apps\":" + DEEP + "}").commit());
        onAShortStack(128, "the Home reading a folder 30 000 deep", () -> {
            Layout layout = new Layout(app(), ganimede.prefs());
            assertEquals("its name: the fallback, as for a broken folder", "Cartella", layout.folderName("9", "Cartella"));
            assertEquals("its apps: none", List.of(), layout.folderApps("9"));
        });
    }

    @Test
    public void aLinkListStoredNestedDeepIsReadAsNoLinks() throws Exception {
        onAShortStack(128, "the Home reading a link list 30 000 deep", () ->
                assertEquals("no links, as for a broken list", 0, Sunflower.links(DEEP).length()));
    }
}
