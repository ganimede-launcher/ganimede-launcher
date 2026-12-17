package org.ganimede.launcher;

import org.ganimede.launcher.core.Lookup;
import org.ganimede.launcher.core.SearchPlugin;
import org.ganimede.launcher.core.WebSuggest;

import android.app.SearchManager;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The search's web rows: wait until typing pauses, read the signed plugin, forget them when search closes. */
final class WebSuggestions {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private final Ui ui;
    private final Handler handler;
    private final Runnable changed;
    private final Lookup<List<String>> lookup;
    private String last;
    private Runnable pending;
    private CancellationSignal stop;

    WebSuggestions(Ui ui, Handler handler, Runnable changed) {
        this.ui = ui;
        this.handler = handler;
        this.changed = changed;
        lookup = new Lookup<>(WORK, handler::post);
    }

    static SearchPlugin.State state(Context context) {
        return SearchPlugin.state(context.getPackageManager().checkSignatures(context.getPackageName(), SearchPlugin.PLUGIN));
    }

    List<String> get(String key) { return key == null ? null : lookup.get(key); }

    void want(String key) {
        WebSuggest.Next next = WebSuggest.next(last, key, get(key) != null);
        if (next == WebSuggest.Next.KEEP) return;
        last = key;
        if (pending != null) handler.removeCallbacks(pending);
        if (stop != null) stop.cancel();
        pending = null;
        stop = null;
        if (next == WebSuggest.Next.CANCEL) return;
        pending = () -> {
            pending = null;
            if (!ui.prefs.getBoolean("web_suggestions", false)) return;
            CancellationSignal signal = stop = new CancellationSignal();
            int split = key.indexOf('\n');
            String q = key.substring(split + 1);
            Uri uri = Uri.parse(WebSuggest.request(key.substring(0, split), q));
            Context app = ui.a.getApplicationContext();
            // The completion must not keep the Home alive while a provider call is still returning.
            WeakReference<WebSuggestions> owner = new WeakReference<>(this);
            lookup.read(key, () -> {
                if (signal.isCanceled()) return null;
                List<String> found = WebSuggest.fetch(app.getPackageManager().checkSignatures(app.getPackageName(), SearchPlugin.PLUGIN), q,
                        () -> {
                            // The 3 s cut cancels only this try; a new text cancels both.
                            CancellationSignal attempt = new CancellationSignal();
                            boolean[] answered = {false};
                            signal.setOnCancelListener(attempt::cancel);
                            List<String> rows = UnstableCall.ask(app.getContentResolver(), uri, 3000, attempt, client -> {
                                try (Cursor cursor = client.query(uri, null, null, null, null, attempt)) {
                                    answered[0] = true;
                                    if (cursor == null) return null;
                                    int column = cursor.getColumnIndexOrThrow(SearchManager.SUGGEST_COLUMN_TEXT_1);
                                    List<String> answer = new ArrayList<>();
                                    while (answer.size() < 20 && cursor.moveToNext()) answer.add(cursor.getString(column));
                                    return answer;
                                }
                            });
                            return WebSuggest.answer(rows, answered[0], attempt.isCanceled());
                        });
                return signal.isCanceled() ? null : found;
            }, () -> {
                WebSuggestions live = owner.get();
                if (live != null && !signal.isCanceled() && key.equals(live.last) && live.get(key) != null
                        && live.ui.prefs.getBoolean("web_suggestions", false))
                    live.changed.run();
            });
        };
        handler.postDelayed(pending, WebSuggest.DELAY_MS);
    }

    void closed() {
        want(null);
        lookup.closed();
    }
}
