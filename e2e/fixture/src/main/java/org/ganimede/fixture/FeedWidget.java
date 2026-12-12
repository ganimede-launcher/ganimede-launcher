package org.ganimede.fixture;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.text.format.DateFormat;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * A news feed's widget for the store photos (issue 272): "Più recenti", five made-up headlines from a made-up source, each
 * dated minutes ago in the photo's language. `am broadcast -n org.ganimede.fixture/.FeedWidget --ez english true|false`
 * picks the language (kept for later updates) and redraws every placed one.
 */
public final class FeedWidget extends AppWidgetProvider {
    private static final int[][] ROWS = {
        {R.id.feed_source_1, R.id.feed_headline_1, R.id.feed_date_1}, {R.id.feed_source_2, R.id.feed_headline_2, R.id.feed_date_2},
        {R.id.feed_source_3, R.id.feed_headline_3, R.id.feed_date_3}, {R.id.feed_source_4, R.id.feed_headline_4, R.id.feed_date_4},
        {R.id.feed_source_5, R.id.feed_headline_5, R.id.feed_date_5}};
    private static final int[] MINUTES_AGO = {8, 17, 26, 63, 84};
    private static final String[] ITALIAN = {
        "Un orologio ad acqua del Seicento torna a segnare l'ora", "Come coltivare il basilico su un balcone esposto a nord",
        "Le mappe offline spiegate in cinque minuti", "Un telescopio amatoriale fotografa gli anelli di Saturno",
        "La lunga storia dei caratteri a spaziatura fissa"};
    private static final String[] ENGLISH = {
        "A 17th-century water clock keeps time again", "How to grow basil on a north-facing balcony",
        "Offline maps explained in five minutes", "An amateur telescope captures Saturn's rings",
        "The long story of monospaced typefaces"};

    @Override public void onReceive(Context c, Intent i) {
        if (!i.hasExtra("english")) { super.onReceive(c, i); return; }
        c.getSharedPreferences("feed", Context.MODE_PRIVATE).edit().putBoolean("english", i.getBooleanExtra("english", false)).commit();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        onUpdate(c, m, m.getAppWidgetIds(new ComponentName(c, FeedWidget.class)));
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        boolean english = c.getSharedPreferences("feed", Context.MODE_PRIVATE).getBoolean("english", false);
        Locale l = english ? Locale.US : Locale.ITALY;
        SimpleDateFormat when = new SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "dM") + " - HH:mm", l);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.feed_widget);
        v.setTextViewText(R.id.feed_title, english ? "Most recent" : "Più recenti");
        long now = System.currentTimeMillis();
        for (int k = 0; k < ROWS.length; k++) {
            v.setTextViewText(ROWS[k][0], english ? "Digital Notebook: front page" : "Taccuino Digitale: prima pagina");
            v.setTextViewText(ROWS[k][1], (english ? ENGLISH : ITALIAN)[k]);
            v.setTextViewText(ROWS[k][2], when.format(new Date(now - MINUTES_AGO[k] * 60_000L)));
        }
        for (int id : ids) m.updateAppWidget(id, v);
    }
}
