package org.ganimede.fixture;

import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Sets the picture the e2e wrote in this app's files as the Home and lock screen wallpaper (issue 272, the store's photos):
 * `am broadcast -n org.ganimede.fixture/.Wallpaper --es file wall.jpg`; `--ez clear true` puts the system's default back.
 * The shell may not set a wallpaper from a file; an app with SET_WALLPAPER may. `am broadcast` waits for it and prints
 * result=-1 once it is done.
 */
public final class Wallpaper extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        WallpaperManager wm = WallpaperManager.getInstance(c);
        try {
            if (i.getBooleanExtra("clear", false)) wm.clear(WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
            else try (InputStream in = new FileInputStream(new File(c.getFilesDir(), i.getStringExtra("file")))) {
                wm.setStream(in, null, true, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
            }
            setResultCode(-1); // Activity.RESULT_OK
        } catch (IOException | RuntimeException e) {
            Log.e("FixtureWallpaper", "failed", e);
        }
    }
}
