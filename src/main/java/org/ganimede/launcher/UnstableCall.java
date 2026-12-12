package org.ganimede.launcher;

import android.content.ContentProviderClient;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.OperationCanceledException;
import android.os.RemoteException;
import android.util.Log;

import java.io.IOException;

/** Calls another app without tying Home's life to its process, with a cut off the main thread. */
final class UnstableCall {
    private static Handler watchdog;

    interface Work<T> {
        T run(ContentProviderClient client) throws IOException, RemoteException;
    }

    static <T> T ask(ContentResolver cr, Uri uri, long ms, CancellationSignal stop, Work<T> work) {
        if (stop.isCanceled()) return null;
        Runnable cut = stop::cancel;
        watchdog().postDelayed(cut, ms);
        try (ContentProviderClient client = cr.acquireUnstableContentProviderClient(uri)) {
            if (client == null) return null;
            stop.throwIfCanceled();
            T found = work.run(client);
            stop.throwIfCanceled();
            return found;
        } catch (IOException | RemoteException | RuntimeException refused) {
            if (!(refused instanceof OperationCanceledException))
                Log.w("Ganimede", "Provider call failed: " + refused.getClass().getName());
            return null;
        } finally {
            watchdog().removeCallbacks(cut);
        }
    }

    private static synchronized Handler watchdog() {
        if (watchdog == null) {
            HandlerThread t = new HandlerThread("provider-watchdog");
            t.setDaemon(true);
            t.start();
            watchdog = new Handler(t.getLooper());
        }
        return watchdog;
    }

    private UnstableCall() {}
}
