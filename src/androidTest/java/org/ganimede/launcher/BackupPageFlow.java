package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;

import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 274, Specifica points 10 and 12: the Backup page says what the file holds and that the wallpaper is not in it.
 */
@RunWith(AndroidJUnit4.class)
public final class BackupPageFlow {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @Test
    public void theBackupPageSaysTheWallpaperIsNotInTheFile() throws Exception {
        ganimede.seed().commit(); // Italiano
        ganimede.openSettings();
        IconsCardFlow.tap(withId(R.id.settings_backup));
        onView(withId(R.id.settings_backup_about)).check(matches(isDisplayed())).check((text, missing) -> {
            if (missing != null) throw missing;
            assertEquals("the Backup page's text (Specifica point 10, as the user fixed it on 12/12)",
                    "Salva preferiti, cartelle, nomi, app nascoste, impostazioni, widget e l'immagine del pulsante in un file. "
                            + "Lo sfondo non è nel backup e va rimesso a mano.",
                    ((TextView) text).getText().toString());
        });
    }
}
