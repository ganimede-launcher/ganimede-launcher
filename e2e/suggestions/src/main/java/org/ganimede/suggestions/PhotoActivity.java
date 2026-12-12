package org.ganimede.suggestions;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcel;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.CountDownLatch;

/** Test-only receiver: records the actual cross-process Intent and tries the received URI grant. No network. */
public final class PhotoActivity extends Activity {
    static final Uri RECEIVED = Uri.parse("content://org.ganimede.suggestions/test/photo");
    static volatile Object[] received;
    static final CountDownLatch ready = new CountDownLatch(1);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        byte[] png = null;
        String error = null;
        if (intent.getData() != null) {
            try (InputStream in = getContentResolver().openInputStream(intent.getData())) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
                png = out.toByteArray();
            } catch (Exception failure) { error = failure.getClass().getName() + ": " + failure.getMessage(); }
        }
        Parcel parcel = Parcel.obtain();
        try {
            intent.writeToParcel(parcel, 0);
            received = new Object[]{parcel.marshall(), png, error, getTaskId()};
        } finally { parcel.recycle(); }
        ready.countDown();
        finish();
    }
}
