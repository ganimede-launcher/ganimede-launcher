package org.ganimede.fixture;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A generated PNG behind a real, non-exported provider: only a forwarded grant can open it. */
public final class Images extends ContentProvider {
    static final Uri PHOTO = Uri.parse("content://org.ganimede.fixture.images/photo.png");
    static final Uri SECOND = Uri.parse("content://org.ganimede.fixture.images/second.png");
    private static volatile CountDownLatch types = new CountDownLatch(0);

    static void holdTypes() { types = new CountDownLatch(1); }
    static void releaseTypes() { types.countDown(); }

    private static boolean photo(Uri uri) {
        String path = uri.getPath();
        return PHOTO.equals(uri) || SECOND.equals(uri) || path != null
                && (path.startsWith("/slow/") || path.startsWith("/fail/")) && path.endsWith(".png");
    }

    @Override public boolean onCreate() {
        Bitmap image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        image.eraseColor(0xFFA8D672);
        try (FileOutputStream out = new FileOutputStream(new File(getContext().getFilesDir(), "photo.png"))) {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("PNG encoding failed");
        } catch (IOException failure) { throw new IllegalStateException(failure); }
        finally { image.recycle(); }
        return true;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!photo(uri) || !"r".equals(mode)) throw new FileNotFoundException("read-only photo.png");
        return ParcelFileDescriptor.open(new File(getContext().getFilesDir(), "photo.png"), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri) {
        // Only the Home's MIME lookup is hostile: SystemUI and the plugin still get a real, readable PNG.
        if ("org.ganimede.launcher".equals(getCallingPackage())) {
            if (uri.getPath().startsWith("/fail/")) throw new IllegalArgumentException("fixture MIME failure");
            if (uri.getPath().startsWith("/slow/")) {
                try {
                    if (!types.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("MIME gate was not released");
                } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return null; }
            }
        }
        return photo(uri) ? "image/png" : null;
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
