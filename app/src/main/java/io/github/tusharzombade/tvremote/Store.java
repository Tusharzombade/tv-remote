package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.security.SecureRandom;
import java.util.Arrays;

/** PIN, sign-in token and photo folder. */
class Store {
    private final SharedPreferences p;
    private final Context c;

    Store(Context c) { this.c = c; p = c.getSharedPreferences("tv", Context.MODE_PRIVATE); }

    String pin() { return get("pin", () -> String.format("%06d", new SecureRandom().nextInt(1000000))); }

    String token() {
        return get("token", () -> {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            return s.toString();
        });
    }

    private interface Make { String make(); }

    private String get(String key, Make m) {
        synchronized (Store.class) {
            String v = p.getString(key, null);
            if (v == null) { v = m.make(); p.edit().putString(key, v).commit(); }
            return v;
        }
    }

    boolean paired() { return p.getBoolean("paired", false); }
    void setPaired(boolean v) { p.edit().putBoolean("paired", v).commit(); }

    File dir() {
        File d = new File(c.getExternalFilesDir(null), "photos");
        d.mkdirs();
        return d;
    }

    File[] photos() {
        File[] f = dir().listFiles((d, n) -> validName(n));
        if (f == null) return new File[0];
        Arrays.sort(f);
        return f;
    }

    static boolean validName(String n) { return n != null && n.matches("[A-Za-z0-9_-]{1,60}\\.jpg"); }
}
