package org.ganimede.launcher;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.UiAutomation;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * Issue 306: a person joined from two accounts, each with its own main number; the person's default is the second one.
 * "Call" must dial that one. Invented people, in the device's real contacts provider, deleted after the test.
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 30)
public final class ContactNumberTest {
    private static final String ACCOUNT = "org.ganimede.test", FIRST = "5550101", DEFAULT = "5550102";
    @Rule public final GanimedeRule ganimede = new GanimedeRule();
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final ContentResolver resolver = app.getContentResolver();

    @After public void deleteThePeople() throws Exception {
        asShell(() -> resolver.delete(sync(ContactsContract.RawContacts.CONTENT_URI),
                ContactsContract.RawContacts.ACCOUNT_TYPE + " LIKE '" + ACCOUNT + "%'", null));
    }

    @Test public void callDialsTheDefaultNumberOfAJoinedContact() throws Exception {
        asShell(this::joinedPerson);
        Shell.run("pm grant " + GanimedeRule.PKG + " android.permission.READ_CONTACTS");
        assertTrue(ganimede.seed().putBoolean("contacts_search", true).commit());
        try (ActivityScenario<Activity> home = WidgetPanelKit.launchHome()) {
            WidgetPanelKit.awaitHomeFocus();
            onView(withId(R.id.home_screen)).perform(swipeUp());
            onView(withId(R.id.app_search)).perform(replaceText("Zz Unito"), closeSoftKeyboard());
            ViewConditionIdlingResource.await("the person is found, once, with a Call button", WidgetPanelKit.capture(R.id.app_list),
                    v -> !v.isLayoutRequested() && WidgetPanelKit.descendantsWithId(v, R.id.contact_call).size() == 1);
            CalendarHomeFlow.Opened dial = new CalendarHomeFlow.Opened(i -> Intent.ACTION_DIAL.equals(i.getAction()));
            InstrumentationRegistry.getInstrumentation().addMonitor(dial);
            try {
                onView(withId(R.id.contact_call)).perform(click());
            } finally {
                InstrumentationRegistry.getInstrumentation().removeMonitor(dial);
            }
            assertNotNull("the dialer was asked for", dial.intent);
            assertEquals("the person's default number", Uri.parse("tel:" + DEFAULT), dial.intent.getData());
        }
    }

    private void joinedPerson() throws Exception {
        long one = raw(".a", FIRST), two = raw(".b", DEFAULT);
        ArrayList<ContentProviderOperation> join = new ArrayList<>();
        join.add(ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, one)
                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, two).build());
        join.add(ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                .withSelection(ContactsContract.Data.RAW_CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?",
                        new String[]{"" + two, Phone.CONTENT_ITEM_TYPE})
                .withValue(ContactsContract.Data.IS_PRIMARY, 1).withValue(ContactsContract.Data.IS_SUPER_PRIMARY, 1).build());
        resolver.applyBatch(ContactsContract.AUTHORITY, join);
        List<String> rows = new ArrayList<>();
        List<Long> people = new ArrayList<>();
        try (Cursor c = resolver.query(Phone.CONTENT_URI, new String[]{Phone.NUMBER, Phone.IS_PRIMARY, Phone.IS_SUPER_PRIMARY, Phone.CONTACT_ID},
                Phone.RAW_CONTACT_ID + " IN (" + one + "," + two + ")", null, Phone._ID)) {
            while (c.moveToNext()) {
                rows.add(c.getString(0) + " primary " + c.getInt(1) + " default " + c.getInt(2));
                if (!people.contains(c.getLong(3))) people.add(c.getLong(3));
            }
        }
        assertEquals("fixture: both numbers stay main in their account, one is the person's default",
                List.of(FIRST + " primary 1 default 0", DEFAULT + " primary 1 default 1"), rows);
        assertEquals("fixture: joined in one person", 1, people.size());
    }

    /** A raw contact of its own test account, with a main number: its id. */
    private long raw(String account, String number) throws Exception {
        ArrayList<ContentProviderOperation> add = new ArrayList<>();
        add.add(ContentProviderOperation.newInsert(sync(ContactsContract.RawContacts.CONTENT_URI))
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, ACCOUNT + account)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, "test").build());
        add.add(ContentProviderOperation.newInsert(sync(ContactsContract.Data.CONTENT_URI))
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, "Zz Unito").build());
        add.add(ContentProviderOperation.newInsert(sync(ContactsContract.Data.CONTENT_URI))
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                .withValue(Phone.NUMBER, number).withValue(Phone.TYPE, Phone.TYPE_MOBILE)
                .withValue(ContactsContract.Data.IS_PRIMARY, 1).build());
        return Long.parseLong(resolver.applyBatch(ContactsContract.AUTHORITY, add)[0].uri.getLastPathSegment());
    }

    private static Uri sync(Uri table) {
        return table.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build();
    }

    private static void asShell(Shell.Steps work) throws Exception {
        UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        ui.adoptShellPermissionIdentity("android.permission.WRITE_CONTACTS", "android.permission.READ_CONTACTS");
        try { work.run(); } finally { ui.dropShellPermissionIdentity(); }
    }
}
