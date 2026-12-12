package org.ganimede.fixture;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** The fixture owns the image; Android grants the focused clipboard reader access to it. */
public final class CopyImage extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent.getBooleanExtra("releaseTypes", false)) {
            Images.releaseTypes();
            setResultCode(-1);
            return;
        }
        // Force provider creation before announcing a ready clipboard, without opening the image in Ganimede.
        try (android.content.ContentProviderClient ignored = context.getContentResolver().acquireContentProviderClient(Images.PHOTO)) {
            String path = intent.getStringExtra("path");
            Uri photo = path == null ? Images.PHOTO : Images.PHOTO.buildUpon().path(path).build();
            if (photo.getPath().startsWith("/slow/")) Images.holdTypes();
            ClipData clip = new ClipData("Photo", new String[]{"image/png"}, new ClipData.Item(photo));
            if (intent.getBooleanExtra("two", false)) clip.addItem(new ClipData.Item(Images.SECOND));
            context.getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            setResultCode(-1);
        }
    }
}
