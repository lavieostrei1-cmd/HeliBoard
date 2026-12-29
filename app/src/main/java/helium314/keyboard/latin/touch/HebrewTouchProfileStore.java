// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.touch;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.UserManager;

/**
 * Credential-protected, private, bounded touch aggregates. Opened before the
 * physical tap path; normal taps do not access preferences. Explicit confirmed
 * picks may asynchronously save aggregates, never the composing text or points.
 */
public final class HebrewTouchProfileStore {
    private static final String PREFS="lavie_hebrew_touch_profiles";
    private static final String DATA="profiles_v1";
    private static volatile int generation;
    private final SharedPreferences prefs;
    private final HebrewTouchProfiles profiles=new HebrewTouchProfiles();
    private int loadedGeneration;

    private static SharedPreferences preferences(Context context) {
        try {
            Context app=context.getApplicationContext();
            if (app==null) app=context;
            if(Build.VERSION.SDK_INT>=24) {
                UserManager user=(UserManager)app.getSystemService(Context.USER_SERVICE);
                // The ordinary application context is credential-protected.
                // Android has no public reverse of createDeviceProtectedStorageContext.
                // Fail closed if an unusual process/context uses device storage.
                if(user==null||!user.isUserUnlocked()||app.isDeviceProtectedStorage()) return null;
            }
            return app==null?null:app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        } catch (IllegalStateException|SecurityException e) { return null; }
    }

    public HebrewTouchProfileStore(Context context) {
        synchronized(HebrewTouchProfileStore.class) {
            prefs=preferences(context);
            loadedGeneration=generation;
            if(prefs!=null) {
                try { profiles.loadDisk(prefs.getString(DATA,null)); }
                catch(ClassCastException e) { profiles.clear(); }
            }
        }
    }

    public static synchronized void clearAll(Context context) {
        generation++;
        SharedPreferences p=preferences(context);
        if(p!=null) p.edit().clear().apply();
    }

    public boolean isCurrent() { return loadedGeneration == generation; }

    private boolean current() {
        if(loadedGeneration==generation)return true;
        profiles.clear();loadedGeneration=generation;return false;
    }

    public boolean restore(String id,HebrewTouchDecoder decoder) {
        synchronized(HebrewTouchProfileStore.class) {
            if(!current())return false;
            return profiles.restore(id,decoder);
        }
    }

    public void save(String id,HebrewTouchDecoder decoder) {
        synchronized(HebrewTouchProfileStore.class) {
            // A concurrent explicit reset wins over unsaved model state.
            if(!current()){decoder.clearLearning();return;}
            if(profiles.save(id,decoder)&&prefs!=null)
                prefs.edit().putString(DATA,profiles.diskRecord()).apply();
        }
    }
}
