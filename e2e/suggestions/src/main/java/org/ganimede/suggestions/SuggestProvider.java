package org.ganimede.suggestions;

import android.app.SearchManager;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The request read as CONTRACT §2 says, answered without the network. For text q and engine m, 16 rows that Ganimede must
 * clean down to 8 (WebSuggestTest repeats them): q, "q m 1", "Q M 1", an empty row, a 150-character row starting with
 * "q m ", then "q m 2" … "q m 12". For "pizza", 8 rows as an engine would give them (the store photos).
 */
public final class SuggestProvider extends ContentProvider {
    private static final Set<String> ENGINES = Set.of("DuckDuckGo", "Brave Search", "Startpage", "Kagi", "Ecosia", "Qwant", "Bing", "Google");

    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if ("/test/photo".equals(uri.getPath())) {
            MatrixCursor photo = new MatrixCursor(new String[]{"intent", "png", "error", "task"});
            try {
                if (!PhotoActivity.ready.await(10, java.util.concurrent.TimeUnit.SECONDS)) return photo;
            } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return photo; }
            Object[] received = PhotoActivity.received;
            if (received != null) photo.addRow(received);
            return photo;
        }
        String engine = uri.getQueryParameter("engine"), q = uri.getQueryParameter("q");
        if (!"/v1/suggest".equals(uri.getPath()) || engine == null || q == null) return null;
        MatrixCursor rows = new MatrixCursor(new String[]{SearchManager.SUGGEST_COLUMN_TEXT_1});
        q = q.trim();
        if (!ENGINES.contains(engine) || q.length() < 2 || q.length() > 100) return rows;
        for (String row : rows(q, engine)) rows.addRow(new Object[]{row});
        return rows;
    }

    static List<String> rows(String q, String m) {
        if (q.equals("pizza")) return List.of("pizza margherita", "pizza napoletana", "pizza vicino a me", "pizza fatta in casa",
                "pizza ricetta", "pizza al taglio", "pizza bianca", "pizza senza glutine");
        String head = q + " " + m + " ";
        List<String> out = new ArrayList<>(List.of(q, head + 1, (head + 1).toUpperCase(Locale.ROOT), "",
                head + "x".repeat(Math.max(0, 150 - head.length()))));
        for (int i = 2; i <= 12; i++) out.add(head + i);
        return out;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
