package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Region;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.view.ContentInfo;
import android.view.TouchDelegate;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo.TouchDelegateInfo;
import android.widget.EditText;

import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.Until;

import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** G2 RED: the real search field, Android clipboard grant and a separate, permission-protected plugin process. */
@RunWith(AndroidJUnit4.class)
public final class PhotoSearchFlow {
    private static final Uri PHOTO = Uri.parse("content://org.ganimede.fixture.images/photo.png");
    private static final Uri RECEIVED = Uri.parse("content://org.ganimede.suggestions/test/photo");
    private static final ComponentName ACTIVITY = new ComponentName("org.ganimede.suggestions", "org.ganimede.suggestions.PhotoActivity");
    private static final Set<String> ALWAYS = Set.of("scrim", "sheet", "card", "text", "ripple", "accent", "accentText", "onAccent",
            "lang", "fontFamily", "fontAxes", "fontWeight");

    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    @After public void noPlugin() { SuggestionsPlugin.absent(); }

    /** Clipboard state survives Orchestrator's clearPackageData, including the fixture's image URI. */
    @After public void clearClipboard() {
        ClipboardManager clipboard = app().getSystemService(ClipboardManager.class);
        if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip();
        else clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
        // SystemUI's overlay of a copied image outlives the clip and covers the next test's Home (CI 48978878679): it closes by itself
        assertTrue("SystemUI's clipboard overlay still covers Home", UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                .wait(Until.gone(By.res("com.android.systemui", "clipboard_ui").pkg("com.android.systemui")), 15_000));
    }

    @Test public void cameraSitsInTheCapsule() throws Exception {
        open("same", true, "Bing", "sans-serif");
        View field = WidgetPanelKit.capture(R.id.app_search);
        onView(withId(R.id.search_camera)).check(matches(isDisplayed())).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("icon width 32 dp", dp(view, 32), view.getWidth(), 1);
            assertEquals("icon height 24 dp", dp(view, 24), view.getHeight(), 1);
            assertEquals("accessible name", "Ricerca da foto", String.valueOf(view.getContentDescription()));
            Rect capsule = bounds(field), icon = bounds(view);
            assertTrue("camera inside the field's capsule", capsule.contains(icon));
            assertEquals("8 dp from right edge", dp(view, 8), capsule.right - icon.right, 1);
            assertEquals("vertically centred", capsule.exactCenterY(), icon.exactCenterY(), 1f);
            assertEquals("text stays clear of the icon", dp(field, 40), field.getPaddingEnd());
            assertNotNull("capsule background stays on the EditText", field.getBackground());
            if (Build.VERSION.SDK_INT >= 29) assertTouchArea(view);
        });
    }

    @Test public void cameraShowsOnlyWhenItCanSearch() throws Exception { open("same", true, "Bing", "sans-serif"); cameraVisible(true); }
    @Test public void noneHidesTheCamera() throws Exception { open("same", true, "None", "sans-serif"); hiddenFieldIsUnchanged(); }
    @Test public void suggestionsOffHidesTheCamera() throws Exception { open("same", false, "Bing", "sans-serif"); hiddenFieldIsUnchanged(); }
    @Test public void missingPluginHidesTheCamera() throws Exception { open("missing", true, "Bing", "sans-serif"); hiddenFieldIsUnchanged(); }
    @Test public void foreignPluginHidesTheCamera() throws Exception { open("foreign", true, "Bing", "sans-serif"); hiddenFieldIsUnchanged(); }

    @Test public void cameraStartsThePlugin() throws Exception {
        open("same", true, "Bing", "sans-serif");
        int task = task();
        onView(withId(R.id.search_camera)).perform(click());
        Received photo = received();
        assertStart(photo, task);
        assertNull("camera asks the plugin to choose a photo", photo.intent.getData());
        assertNull("no fabricated URI grant", photo.intent.getClipData());
        assertNull(photo.png);
        Bundle style = photo.intent.getBundleExtra("style");
        assertNotNull("caller style", style);
        assertEquals("exactly the twelve default keys", ALWAYS, style.keySet());
        assertStyle(style, "sans-serif", 400, "");
    }

    @Test public void assetFontReachesThePluginWithAllThirteenStyleKeys() throws Exception {
        open("same", true, "Bing", "sans-serif-light");
        onView(withId(R.id.search_camera)).perform(click());
        Bundle style = received().intent.getBundleExtra("style");
        assertNotNull(style);
        java.util.Set<String> expected = new java.util.HashSet<>(ALWAYS);
        expected.add("fontAsset");
        assertEquals("closed list, including the asset", expected, style.keySet());
        assertEquals("real caller asset", "fonts/Roboto.ttf", style.getString("fontAsset"));
        assertStyle(style, "sans-serif-light", 300, "'wght' 300, 'wdth' 100");
    }

    @Test public void testPluginPhotoActivityIsExportedAndPermissionProtected() throws Exception {
        SuggestionsPlugin.same();
        ActivityInfo info = app().getPackageManager().getActivityInfo(ACTIVITY, 0);
        assertTrue(info.exported);
        assertEquals("same permission as the real plugin", "org.ganimede.suggestions.permission.USE", info.permission);
        assertEquals("signature permission", android.content.pm.PermissionInfo.PROTECTION_SIGNATURE,
                app().getPackageManager().getPermissionInfo(info.permission, 0).protectionLevel & android.content.pm.PermissionInfo.PROTECTION_MASK_BASE);
    }

    @Test public void pastedPhotoReachesThePlugin() throws Exception {
        open("same", true, "Bing", "sans-serif");
        int task = task();
        copyImage();
        onView(withId(R.id.app_search)).perform(fieldAction("paste the clipboard image through the real context menu handler",
                field -> field.onTextContextMenuItem(android.R.id.paste)));
        assertPhoto(received(), task);
        emptyField();
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void receivedPhotoReachesThePlugin() throws Exception {
        receivePhoto(ContentInfo.SOURCE_INPUT_METHOD);
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void draggedPhotoReachesThePlugin() throws Exception {
        receivePhoto(ContentInfo.SOURCE_DRAG_AND_DROP);
    }

    @Test public void pasteDoesNotWaitForASuspendedMimeProvider() throws Exception {
        hostileMime("slow", false);
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void receivedContentDoesNotWaitForASuspendedMimeProvider() throws Exception {
        hostileMime("slow", true);
    }

    @Test public void pasteDoesNotLogTheUriWhenMimeLookupFails() throws Exception {
        hostileMime("fail", false);
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void receivedContentDoesNotLogTheUriWhenMimeLookupFails() throws Exception {
        hostileMime("fail", true);
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void draggingTwoImagesAndTextInsertsOnlyTheText() throws Exception {
        open("same", true, "Bing", "sans-serif");
        copyImage("--ez two true");
        onView(withId(R.id.app_search)).perform(fieldAction("drop two real image grants and ordinary text", field -> {
            ClipData images = field.getContext().getSystemService(ClipboardManager.class).getPrimaryClip();
            assertNotNull(images);
            assertEquals("two image URIs granted by the real clipboard", 2, images.getItemCount());
            ClipData drop = new ClipData("Photos and text", new String[]{"image/png", "text/plain"}, images.getItemAt(0));
            drop.addItem(images.getItemAt(1));
            drop.addItem(new ClipData.Item("meteo"));
            field.performReceiveContent(new ContentInfo.Builder(drop, ContentInfo.SOURCE_DRAG_AND_DROP).build());
            assertEquals("all image items consumed, only text left to Android", "meteo", field.getText().toString());
        }));
        assertEquals("the first image reaches the plugin", PHOTO, received().intent.getData());
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test public void mixedReceivedContentReturnsTheTextToAndroid() throws Exception {
        open("same", true, "Bing", "sans-serif");
        int task = task();
        copyImage();
        onView(withId(R.id.app_search)).perform(fieldAction("deliver text and photo together", field -> {
            ClipData image = field.getContext().getSystemService(ClipboardManager.class).getPrimaryClip();
            assertNotNull(image);
            ClipData mixed = new ClipData("Photo and text", new String[]{"image/png", "text/plain"}, new ClipData.Item("meteo"));
            mixed.addItem(new ClipData.Item(image.getItemAt(0).getUri()));
            ContentInfo remainder = field.performReceiveContent(new ContentInfo.Builder(mixed, ContentInfo.SOURCE_INPUT_METHOD).build());
            assertNotNull("unconsumed keyboard text returns to the platform", remainder);
            assertEquals("only the text remains", 1, remainder.getClip().getItemCount());
            assertEquals("meteo", remainder.getClip().getItemAt(0).getText().toString());
            assertNull("photo is not returned", remainder.getClip().getItemAt(0).getUri());
        }));
        assertPhoto(received(), task);
    }

    @Test public void pasteWithoutPhotoSearchIsUntouched() throws Exception {
        open("same", true, "None", "sans-serif");
        hiddenFieldIsUnchanged();
        pasteText("meteo");
    }

    @Test public void textStillPastesWithPhotoSearchActive() throws Exception {
        open("same", true, "Bing", "sans-serif");
        pasteText("meteo");
    }

    private void receivePhoto(int source) throws Exception {
        open("same", true, "Bing", "sans-serif");
        int task = task();
        copyImage();
        onView(withId(R.id.app_search)).perform(fieldAction("deliver the clipboard photo with performReceiveContent", field -> {
            assertArrayEquals("only images handled", new String[]{"image/*"}, field.getReceiveContentMimeTypes());
            ClipData clip = field.getContext().getSystemService(ClipboardManager.class).getPrimaryClip();
            assertNotNull("clipboard read in Ganimede's focused process", clip);
            assertNull("image consumed", field.performReceiveContent(new ContentInfo.Builder(clip, source).build()));
        }));
        assertPhoto(received(), task);
        emptyField();
    }

    private void open(String plugin, boolean enabled, String engine, String font) throws Exception {
        if ("same".equals(plugin)) SuggestionsPlugin.same();
        else if ("foreign".equals(plugin)) SuggestionsPlugin.foreign();
        else SuggestionsPlugin.absent();
        ganimede.night(true);
        assertTrue(ganimede.seed().putBoolean("web_suggestions", enabled).putString("photo_engine", engine)
                .putString("font", font).putInt("accent", 0xFFA8D672).commit());
        ganimede.launchHome();
        WidgetPanelKit.awaitHomeFocus();
        onView(withId(R.id.home_screen)).perform(swipeUp());
        SettingsPress.awaitReady(withId(R.id.app_search));
        onView(withId(R.id.app_search)).perform(replaceText(""), closeSoftKeyboard());
    }

    private static void cameraVisible(boolean visible) {
        onView(withId(R.id.search_camera)).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals(visible ? View.VISIBLE : View.GONE, view.getVisibility());
        });
    }

    private static void hiddenFieldIsUnchanged() {
        cameraVisible(false);
        onView(withId(R.id.app_search)).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("original right padding", dp(view, 18), view.getPaddingEnd());
            assertNotNull("original capsule background", view.getBackground());
            if (Build.VERSION.SDK_INT >= 31) assertNull("no receive-content listener", view.getReceiveContentMimeTypes());
        });
    }

    private static void copyImage() { copyImage(""); }

    private static void copyImage(String extras) {
        String result = Shell.run("am broadcast --include-stopped-packages -n org.ganimede.fixture/.CopyImage " + extras);
        assertTrue("fixture copied its PNG: " + result, result.contains("result=-1"));
    }

    private void hostileMime(String mode, boolean receive) throws Exception {
        open("same", true, "Bing", "sans-serif");
        String path = "/" + mode + "/" + (receive ? "received" : "pasted") + "-private.png";
        Uri photo = PHOTO.buildUpon().path(path).build();
        copyImage("--es path " + path);
        Consumer<EditText> deliver = field -> {
            if (receive) {
                ClipData clip = field.getContext().getSystemService(ClipboardManager.class).getPrimaryClip();
                assertNotNull(clip);
                field.performReceiveContent(new ContentInfo.Builder(clip, ContentInfo.SOURCE_INPUT_METHOD).build());
            } else field.onTextContextMenuItem(android.R.id.paste);
        };
        if (mode.equals("slow")) responsiveWhileMimeIsHeld(deliver);
        else onView(withId(R.id.app_search)).perform(fieldAction("paste an image whose provider rejects MIME lookup", deliver));
        String log = Shell.run("logcat -d -v brief --pid=" + android.os.Process.myPid());
        assertFalse("private image URI leaked into the Home process's log", log.contains(photo.toString()));
        assertEquals("the advertised image is forwarded without consulting its provider for MIME", photo, received().intent.getData());
        emptyField();
    }

    /** Release the provider on RED before Android's 3 s MIME timeout; success requires Home to finish while it is still gated. */
    private static void responsiveWhileMimeIsHeld(Consumer<EditText> deliver) throws Exception {
        ExecutorService control = Executors.newSingleThreadExecutor();
        CountDownLatch returned = new CountDownLatch(1);
        AtomicReference<Future<Boolean>> release = new AtomicReference<>();
        try {
            onView(withId(R.id.app_search)).perform(fieldAction("handle an image while its MIME provider is suspended", field -> {
                release.set(control.submit(() -> {
                    try { return returned.await(2, TimeUnit.SECONDS); }
                    finally { Shell.run("am broadcast --include-stopped-packages -n org.ganimede.fixture/.CopyImage --ez releaseTypes true"); }
                }));
                try { deliver.accept(field); }
                finally { returned.countDown(); }
            }));
            assertTrue("Home blocked until the test released the external MIME provider", release.get().get(20, TimeUnit.SECONDS));
        } finally {
            returned.countDown();
            try { if (release.get() != null) release.get().get(20, TimeUnit.SECONDS); }
            finally { control.shutdownNow(); }
        }
    }

    private static void pasteText(String text) {
        onView(withId(R.id.app_search)).perform(fieldAction("paste ordinary text with the platform menu", field -> {
            field.getContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Text", text));
            field.onTextContextMenuItem(android.R.id.paste);
            assertEquals(text, field.getText().toString());
        }));
    }

    private static void emptyField() {
        onView(withId(R.id.app_search)).check((view, missing) -> {
            if (missing != null) throw missing;
            assertEquals("image is not inserted as text or URI", "", ((EditText) view).getText().toString());
        });
    }

    private static ViewAction fieldAction(String description, Consumer<EditText> action) {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isAssignableFrom(EditText.class); }
            @Override public String getDescription() { return description; }
            @Override public void perform(UiController ui, View view) { action.accept((EditText) view); }
        };
    }

    /** CONTRACT §3 verified from the Intent actually received, rather than an intercepted startActivity call. */
    private static void assertStart(Received photo, int task) {
        assertEquals(ACTIVITY, photo.intent.getComponent());
        assertEquals("Bing", photo.intent.getStringExtra("engine"));
        assertEquals("same task as Home", task, photo.task);
        assertEquals("no NEW_TASK", 0, photo.intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK);
        assertNull("plugin could read the grant", photo.error);
    }

    private static void assertPhoto(Received photo, int task) {
        assertStart(photo, task);
        assertEquals(PHOTO, photo.intent.getData());
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, photo.intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData clip = photo.intent.getClipData();
        assertNotNull("URI accompanies the grant", clip);
        assertEquals(1, clip.getItemCount());
        assertEquals(PHOTO, clip.getItemAt(0).getUri());
        assertEquals("no write grant", 0, photo.intent.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        Bitmap png = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        png.eraseColor(0xFFA8D672);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try { assertTrue(png.compress(Bitmap.CompressFormat.PNG, 100, bytes)); }
        finally { png.recycle(); }
        assertArrayEquals("the fixture PNG was read in the plugin process", bytes.toByteArray(), photo.png);
    }

    private static void assertStyle(Bundle style, String family, int weight, String axes) {
        String[] keys = {"scrim", "sheet", "card", "text", "ripple", "accent", "accentText", "onAccent"};
        int[] values = {0x99000000, 0xF5161322, 0xCC1E1A2E, 0xFFFFFFFF, 0x33FFFFFF, 0xFFA8D672, 0xFFA8D672, 0xFF1B1820};
        for (int i = 0; i < keys.length; i++) {
            assertTrue(keys[i] + " must be an int", style.get(keys[i]) instanceof Integer);
            assertEquals(keys[i], values[i], style.getInt(keys[i]));
        }
        assertEquals("it", style.getString("lang"));
        assertEquals(family, style.getString("fontFamily"));
        assertTrue(style.get("fontWeight") instanceof Integer);
        assertEquals(weight, style.getInt("fontWeight"));
        assertEquals(axes, style.getString("fontAxes"));
    }

    /** The provider waits on the receiver's CountDownLatch (at most 10 s), on this test thread, never the main thread. */
    private static Received received() {
        ContentResolver resolver = app().getContentResolver();
        try (Cursor cursor = resolver.query(RECEIVED, null, null, null, null)) {
            assertNotNull("test plugin's photo endpoint", cursor);
            assertTrue("PhotoActivity received nothing", cursor.moveToFirst());
            byte[] raw = cursor.getBlob(cursor.getColumnIndexOrThrow("intent"));
            Parcel parcel = Parcel.obtain();
            Intent intent;
            try {
                parcel.unmarshall(raw, 0, raw.length);
                parcel.setDataPosition(0);
                intent = Intent.CREATOR.createFromParcel(parcel);
            } finally { parcel.recycle(); }
            return new Received(intent, cursor.getBlob(cursor.getColumnIndexOrThrow("png")),
                    cursor.getString(cursor.getColumnIndexOrThrow("error")), cursor.getInt(cursor.getColumnIndexOrThrow("task")));
        }
    }

    private record Received(Intent intent, byte[] png, String error, int task) {}
    private static Context app() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private static int task() {
        int[] task = new int[1];
        onView(withId(R.id.app_search)).check((view, missing) -> {
            if (missing != null) throw missing;
            task[0] = ((Activity) view.getContext()).getTaskId();
        });
        return task[0];
    }
    private static int dp(View view, int value) { return Math.round(view.getResources().getDisplayMetrics().density * value); }
    private static Rect bounds(View view) {
        int[] xy = new int[2];
        view.getLocationOnScreen(xy);
        return new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight());
    }
    private static void assertTouchArea(View camera) {
        for (View at = camera.getParent() instanceof View v ? v : null; at != null;
             at = at.getParent() instanceof View v ? v : null) {
            TouchDelegate delegate = at.getTouchDelegate();
            if (delegate == null) continue;
            TouchDelegateInfo info = delegate.getTouchDelegateInfo();
            Rect parent = bounds(at), icon = bounds(camera);
            for (int i = 0; i < info.getRegionCount(); i++) {
                Region region = info.getRegionAt(i);
                Rect touch = region.getBounds();
                touch.offset(parent.left, parent.top);
                if (touch.contains(icon.centerX(), icon.centerY())) {
                    assertTrue("touch area at least 48×48 dp", touch.width() >= dp(camera, 48) && touch.height() >= dp(camera, 48));
                    assertTrue("the delegate's ancestor contains the whole touch area", parent.contains(touch));
                    assertEquals(icon.exactCenterX(), touch.exactCenterX(), 1f);
                    assertEquals(icon.exactCenterY(), touch.exactCenterY(), 1f);
                    return;
                }
            }
        }
        fail("no ancestor delegates a 48×48 dp touch area to the camera");
    }
}
