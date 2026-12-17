package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onIdle;
import static org.junit.Assert.assertTrue;

import android.os.Handler;
import android.os.Looper;
import android.os.MessageQueue;
import android.service.notification.StatusBarNotification;

import androidx.test.espresso.IdlingRegistry;
import androidx.test.espresso.IdlingResource;

import java.lang.reflect.Field;

/** Observes the real notification worker, including its delayed read; no replacement listener or clock. */
final class NotificationReadIdle implements IdlingResource, MessageQueue.IdleHandler {
    private final Handler worker;
    private volatile boolean done;
    private volatile ResourceCallback callback;

    private NotificationReadIdle(Handler worker) { this.worker = worker; }

    static void read(StatusBarNotification posted) {
        NotifService service = field(NotifService.class, null, NotifService.class);
        Handler worker = field(NotifService.class, service, Handler.class);
        NotificationReadIdle idle = new NotificationReadIdle(worker);
        IdlingRegistry.getInstance().register(idle);
        try {
            // Deliver the real system post explicitly so the barrier cannot precede Android's listener delivery.
            service.onNotificationPosted(posted, null);
            assertTrue("notification worker accepted the read barrier",
                    worker.post(() -> Looper.myQueue().addIdleHandler(idle)));
            onIdle();
        } finally {
            IdlingRegistry.getInstance().unregister(idle);
            worker.getLooper().getQueue().removeIdleHandler(idle);
        }
    }

    @Override public String getName() { return "the notification worker finished its throttled read"; }
    @Override public boolean isIdleNow() { return done; }
    @Override public void registerIdleTransitionCallback(ResourceCallback value) { callback = value; }

    @Override public boolean queueIdle() {
        // An idle queue may still contain the 250 ms read. Its next idle event follows that read.
        if (worker.hasMessages(0)) return true;
        done = true;
        ResourceCallback ready = callback;
        if (ready != null) ready.onTransitionToIdle();
        return false;
    }

    /** Match app-owned fields by type because the debug APK's private names are minified. */
    private static <T> T field(Class<?> owner, Object instance, Class<T> type) {
        try {
            for (Field field : owner.getDeclaredFields()) {
                if (field.getType() != type) continue;
                field.setAccessible(true);
                T value = type.cast(field.get(instance));
                if (value != null) return value;
            }
        } catch (IllegalAccessException e) {
            throw new AssertionError("cannot observe the real notification worker", e);
        }
        throw new AssertionError("no live " + type.getSimpleName() + " on " + owner.getSimpleName());
    }
}
