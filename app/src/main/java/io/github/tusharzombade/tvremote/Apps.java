package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import java.util.LinkedHashMap;
import java.util.Map;

/** The main apps, shared by the phone page and the home screen. */
class Apps {
    static final Map<String, String> MAIN = new LinkedHashMap<>();
    static {
        MAIN.put("youtube", "com.google.android.youtube.tv");
        MAIN.put("netflix", "com.netflix.ninja");
        MAIN.put("prime", "com.amazon.amazonvideo.livingroom");
        MAIN.put("hotstar", "in.startv.hotstar");
    }

    static Intent launch(Context c, String pkg) {
        if (pkg == null) return null;
        Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : c.getPackageManager().getLaunchIntentForPackage(pkg);
    }

    /** The app's wide picture, or null when it has none. */
    static Drawable banner(Context c, Intent i) throws PackageManager.NameNotFoundException {
        PackageManager pm = c.getPackageManager();
        Drawable d = pm.getActivityBanner(i);
        return d != null ? d : pm.getApplicationBanner(i.getComponent().getPackageName());
    }
}
