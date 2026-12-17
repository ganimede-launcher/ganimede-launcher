package org.ganimede.launcher;

import static org.junit.Assert.assertTrue;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.net.Uri;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONException;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Issue 274: a backup made and restored by the app's own SettingsBackup (the work "Crea un backup" and "Ripristina un backup"
 * start), the file in the app's cache: the system picker is the flows' of SettingsPagesFlow, not these.
 */
final class BackupKit {
    static final String FIXTURE = "org.ganimede.fixture";
    /** The emulator's own launcher, made the Home while a test sets Ganimede up. */
    static final String OTHER_HOME = "com.google.android.apps.nexuslauncher";

    static void role(String args) throws Exception {
        InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand("cmd role " + args).close();
    }
    /** The user's Home of rule 25 with the e2e fixture's apps: no app, folder or shortcut of theirs. */
    static final List<String> APPS = List.of(FIXTURE + "/" + FIXTURE + ".Open", FIXTURE + "/" + FIXTURE + ".Mono");

    private BackupKit() {}

    private static Context app() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }

    private static File file() { return new File(app().getCacheDir(), "ganimede-backup-274.json"); }

    /** "Crea un backup": the whole file, written as the app writes it. */
    static Uri save(GanimedeRule ganimede) throws Exception {
        Uri uri = Uri.fromFile(file());
        new SettingsBackup(app(), ganimede.prefs()).save(uri);
        return uri;
    }

    /** The file "Crea un backup" wrote, as text. */
    static byte[] bytes() throws Exception { return Files.readAllBytes(file().toPath()); }

    /** "Ripristina un backup" of that file, confirmed; on this (the test's) thread, as on the app's file thread. */
    static void restore(GanimedeRule ganimede, Uri uri) throws Exception {
        new SettingsBackup(app(), ganimede.prefs()).restore(uri);
    }

    /** A cleared phone: its widgets freed, its settings and the button's own image gone (as after "Cancella dati"). */
    static void clearPhone(GanimedeRule ganimede, WidgetPanelKit widgets) {
        widgets.close();
        assertTrue("the settings cleared", ganimede.prefs().edit().clear().commit());
        File image = new File(app().getFilesDir(), ButtonIcon.CUSTOM_FILE);
        assertTrue("the button's own image deleted", !image.exists() || image.delete());
    }

    /** The user's 5 folders of rule 25 (4 among the favourites, one further down), the first holding {@code widgets}. */
    static android.content.SharedPreferences.Editor usersHome(GanimedeRule ganimede, List<String> folderWidgets,
                                                               List<String> buttonWidgets) throws JSONException {
        android.content.SharedPreferences.Editor e = ganimede.seed()
                .putString("fav", APPS.get(0) + "\nf:1001\nf:1002\nf:1003\nf:1004\n" + APPS.get(1) + "\nf:1005")
                .putString("fab_tap", "popup").putString("badge_shape", "square").putBoolean("badge_by_count", true).putInt("badge_bubble", 0)
                .putString("folder:button", FolderWidgetKit.folder("Pulsante", APPS, buttonWidgets));
        for (int f = 1001; f <= 1005; f++)
            e.putString("folder:" + f, FolderWidgetKit.folder("Cartella " + (f - 1000), APPS, f == 1001 ? folderWidgets : List.of()));
        return e;
    }

    /** The last id bound so far: WidgetPanelKit.bind returns every id it bound. */
    static int bindOne(WidgetPanelKit widgets, String provider) {
        List<Integer> all = widgets.bind(WidgetPanelKit.fixtureProvider(provider), 1);
        return all.get(all.size() - 1);
    }

    /** The fixture class a widget's host shows ("FeedWidget"), or what the host has instead. */
    static String providerOf(AppWidgetHostView host) {
        AppWidgetProviderInfo info = host.getAppWidgetInfo();
        if (info == null) return "unbound " + host.getAppWidgetId();
        return info.provider.getPackageName().equals(FIXTURE) ? info.provider.getShortClassName().substring(1) : info.provider.flattenToShortString();
    }

    /** What the panel shows, page by page: "FeedWidget#21". */
    static List<List<String>> panelShows(View panel) {
        List<List<String>> out = new ArrayList<>();
        for (List<AppWidgetHostView> page : WidgetPanelKit.widgetsByPage(panel)) {
            List<String> shown = new ArrayList<>();
            for (AppWidgetHostView host : page) shown.add(providerOf(host) + "#" + host.getAppWidgetId());
            out.add(shown);
        }
        return out;
    }

    /** What an open folder or button pop-up shows, top to bottom: "WideWidget#23". */
    static List<String> popupShows(View popup) {
        List<String> out = new ArrayList<>();
        for (View cell : WidgetPanelKit.descendantsWithId(popup.findViewById(R.id.folder_card), R.id.folder_widget))
            for (AppWidgetHostView host : WidgetPanelKit.descendants(cell, AppWidgetHostView.class))
                out.add(providerOf(host) + "#" + host.getAppWidgetId());
        return out;
    }
}
