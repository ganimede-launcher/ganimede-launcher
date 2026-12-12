package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.database.DataSetObserver;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.MessageQueue;
import android.view.View;
import android.widget.ListAdapter;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Issue 273 G1: the real Home, Handler, worker and signed provider; only the worker's schedule is held back. */
@RunWith(AndroidJUnit4.class)
public final class WebSuggestionsLifecycleTest {
    @Rule public final GanimedeRule ganimede = new GanimedeRule();

    @After public void noPlugin() { SuggestionsPlugin.absent(); }

    @Test public void destroyingHomeCancelsItsRequestAndNeverRebuildsTheDestroyedList() {
        SuggestionsPlugin.same();
        assertTrue(ganimede.seed().putBoolean("web_suggestions", true).commit());
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            View list = WidgetPanelKit.capture(R.id.app_list);
            Object[] web = new Object[1];
            home.onActivity(a -> web[0] = field(field(a, "list"), "web"));
            ExecutorService worker = (ExecutorService) field(web[0].getClass(), "WORK");
            Handler handler = (Handler) field(web[0], "handler");
            CountDownLatch release = new CountDownLatch(1);
            worker.execute(() -> {
                try { release.await(); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            });
            AtomicInteger rebuilt = new AtomicInteger();
            ListAdapter adapter = ((ListView) list).getAdapter();
            DataSetObserver observer = new DataSetObserver() {
                @Override public void onChanged() { rebuilt.incrementAndGet(); }
            };
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> adapter.registerDataSetObserver(observer));
            try {
                WidgetPanelKit.awaitHomeFocus();
                onView(withId(R.id.home_screen)).perform(swipeUp());
                onView(withId(R.id.app_search)).perform(replaceText("meteo"), closeSoftKeyboard());
                CancellationSignal request = awaitRequest(web[0]);
                home.close(); // Real MainActivity.onDestroy, with a web read still queued.
                boolean cancelledAtDestroy = request.isCanceled();
                rebuilt.set(0);
                release.countDown();
                drain(worker, handler); // The provider answer and its main-thread delivery have both finished.
                assertArrayEquals("onDestroy must cancel the request and prevent any later rebuild of the detached list",
                        new Object[]{true, 0}, new Object[]{cancelledAtDestroy, rebuilt.get()});
            } finally {
                release.countDown();
                drain(worker, handler);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> adapter.unregisterDataSetObserver(observer));
            }
        }
    }

    /** The Handler's debounce ends in a queue-idle event, even when it causes no layout or drawing. */
    private static CancellationSignal awaitRequest(Object web) {
        MessageQueue queue = Looper.getMainLooper().getQueue();
        GanimedeRule.change("web request admitted before Home destruction", () -> field(web, "stop") != null,
                wake -> {
                    MessageQueue.IdleHandler idle = () -> { if (field(web, "stop") != null) wake.run(); return true; };
                    InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> queue.addIdleHandler(idle));
                    return () -> queue.removeIdleHandler(idle);
                }, () -> {});
        return (CancellationSignal) field(web, "stop");
    }

    /** A FIFO marker behind the real query, delivered through the same main queue as Lookup's answer. */
    private static void drain(ExecutorService worker, Handler handler) {
        AtomicBoolean delivered = new AtomicBoolean();
        GanimedeRule.change("web worker and main delivery drained", delivered::get,
                wake -> {
                    worker.execute(() -> handler.post(() -> { delivered.set(true); wake.run(); }));
                    return () -> {};
                }, () -> {});
    }

    /** Read-only access: no replacement of the Activity's request, callback, context or executor. */
    private static Object field(Object owner, String name) {
        try {
            Field field = (owner instanceof Class<?> type ? type : owner.getClass()).getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner instanceof Class<?> ? null : owner);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError("cannot observe the real web request's " + name, missing);
        }
    }
}
