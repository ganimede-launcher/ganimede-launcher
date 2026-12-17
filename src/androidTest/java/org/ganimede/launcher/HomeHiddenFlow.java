package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.test.espresso.Espresso;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.ganimede.launcher.core.Backup;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Issue 277: what the Home hears while another screen covers it (stopped) is not drawn then; the return shows the latest.
 * The weather arrives as Breezy Weather sends it (WeatherPopupFlow's broadcast, an invented place); home_weather is the
 * Home's weather line. The player's session is this process's own (as MediaSeekFlow), media_artwork its ring.
 */
@RunWith(AndroidJUnit4.class)
public final class HomeHiddenFlow {
    private static final String ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER";

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private MediaSession session;

    @After public void close() {
        if (session != null) InstrumentationRegistry.getInstrumentation().runOnMainSync(session::release);
        Notifications.listenerOff();
    }

    /** Breezy's payload: the current temperature in Kelvin (whole), OpenWeatherMap's "few clouds", Unix seconds. */
    private static String weather(int kelvin, String place) throws Exception {
        return new JSONObject().put("timestamp", System.currentTimeMillis() / 1000).put("location", place)
                .put("currentTemp", kelvin).put("currentConditionCode", 801).toString();
    }

    /** Breezy's broadcast, then the wait for the app to have stored it (its place in the stored reading). */
    private void breezySends(int kelvin, String place) throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        app.sendBroadcast(new Intent(ACTION).setPackage(GanimedeRule.PKG).putExtra("WeatherJson", weather(kelvin, place)));
        ganimede.awaitPref(Backup.WEATHER, "the weather from " + place, v -> v != null && v.toString().contains(place));
    }

    /** Text of a view of the stopped Home, read on the main thread. */
    private static String textOf(TextView v) {
        String[] text = new String[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> text[0] = v.getText().toString());
        return text[0];
    }

    /** Perf, new finding of the verification (MainActivity.prefWatch): the weather reaching a hidden Home waits for its return. */
    @Test
    public void weatherHeardWhileHiddenWaitsForTheReturn() throws Exception {
        assertTrue(ganimede.seed().commit());
        breezySends(285, "Zz Prima"); // 11.85 °C: «12°»
        ganimede.launchHome();
        TextView line = (TextView) WidgetPanelKit.capture(R.id.home_weather);
        onView(withId(R.id.home_weather)).check(matches(withText(containsString("12°"))));
        ganimede.awaitStage(ganimede.mainClass(), Stage.STOPPED, () -> {
            try {
                ganimede.openSettings();
            } catch (InterruptedException e) {
                throw new AssertionError("interrupted while opening Settings", e);
            }
        }, a -> {});
        breezySends(295, "Zz Dopo"); // 21.85 °C: «22°»
        Espresso.onIdle(); // the main thread has run whatever the stored weather made the Home post
        String hidden = textOf(line);
        assertTrue("the Home, stopped under Settings, redrew its weather line: «" + hidden + "», expected still «12°» until it shows",
                hidden.contains("12°"));
        ganimede.awaitResumed(ganimede.mainClass(), Espresso::pressBackUnconditionally);
        WidgetPanelKit.awaitHomeFocus();
        onView(withId(R.id.home_weather)).check(matches(withText(containsString("22°"))));
    }

    /** An invented cover: one colour, small enough that the session sends it as it is. */
    private static final int COVER = 0xFF12AB34;

    /** The track as the app first sends it: no cover, no length yet (many apps send them a moment later). */
    private static MediaMetadata.Builder track() {
        return new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Brano e2e");
    }

    /** Whether the player's ring (media_artwork) holds the invented cover, read from its picture's middle. */
    private static boolean showsCover(View artwork) {
        View inside = ((ViewGroup) artwork).getChildAt(0);
        Drawable d = inside instanceof ImageView image ? image.getDrawable() : null;
        if (!(d instanceof BitmapDrawable b) || b.getBitmap() == null) return false;
        Bitmap art = b.getBitmap();
        return art.getPixel(art.getWidth() / 2, art.getHeight() / 2) == COVER;
    }

    /**
     * Issue 277, review 17/12 point 1 (platform P1): the cover and the length the playing app sends while another screen
     * covers the Home (stopped: the player hears nothing) show once the Home is back, though title, artist and state are
     * the same as drawn before. A return to the Home does not count as already drawn.
     */
    @Test
    public void aCoverSentWhileHiddenShowsOnTheReturn() throws Exception {
        assertTrue(ganimede.seed().commit());
        Notifications.listenerOn();
        PlaybackState paused = new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE)
                .setState(PlaybackState.STATE_PAUSED, 0, 1f).build();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            session = new MediaSession(InstrumentationRegistry.getInstrumentation().getTargetContext(), "hidden-e2e");
            session.setMetadata(track().build());
            session.setPlaybackState(paused);
            session.setActive(true);
        });
        ganimede.launchHome();
        View row = WidgetPanelKit.capture(R.id.home_media_row);
        MediaKit.awaitHomeRow(row);
        onView(withId(R.id.media_artwork)).check((v, missing) -> {
            if (missing != null) throw missing;
            assertFalse("fixture: no cover sent yet, the ring shows the app's icon", showsCover(v));
        });
        ganimede.awaitStage(ganimede.mainClass(), Stage.STOPPED, () -> {
            try {
                ganimede.openSettings();
            } catch (InterruptedException e) {
                throw new AssertionError("interrupted while opening Settings", e);
            }
        }, a -> {});
        Bitmap cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        cover.eraseColor(COVER);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> session.setMetadata(track()
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover).putLong(MediaMetadata.METADATA_KEY_DURATION, 100_000).build()));
        Espresso.onIdle();
        ganimede.awaitResumed(ganimede.mainClass(), Espresso::pressBackUnconditionally);
        WidgetPanelKit.awaitHomeFocus();
        onView(withId(R.id.media_artwork)).check((v, missing) -> {
            if (missing != null) throw missing;
            assertTrue("back on the Home, the player still shows the app's icon: the cover sent while the Home was hidden"
                    + " (same title, same state) was never drawn", showsCover(v));
        });
    }
}
