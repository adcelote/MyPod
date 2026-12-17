package de.danoeh.antennapod.storage.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

import java.util.Calendar;

public abstract class MyPodPreferences {
    private static final String PREF_SETUP_DONE = "mypod_setup_done";
    private static final String PREF_ALBUM_DAY = "mypod_album_day";
    private static final String PREF_ALBUM_FEED_ID = "mypod_album_feed_id";

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public static boolean isSetupDone(Context context) {
        return prefs(context).getBoolean(PREF_SETUP_DONE, false);
    }

    public static void finishSetup(Context context) {
        prefs(context).edit().putBoolean(PREF_SETUP_DONE, true).apply();
    }

    private static int today() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR);
    }

    public static synchronized boolean tryStartAlbum(Context context, long feedId) {
        SharedPreferences prefs = prefs(context);
        int today = today();
        if (prefs.getInt(PREF_ALBUM_DAY, 0) == today) {
            return prefs.getLong(PREF_ALBUM_FEED_ID, 0) == feedId;
        }
        prefs.edit().putInt(PREF_ALBUM_DAY, today).putLong(PREF_ALBUM_FEED_ID, feedId).commit();
        return true;
    }

    public static boolean mayPlayAlbum(Context context, long feedId) {
        SharedPreferences prefs = prefs(context);
        return prefs.getInt(PREF_ALBUM_DAY, 0) != today() || prefs.getLong(PREF_ALBUM_FEED_ID, 0) == feedId;
    }
}
