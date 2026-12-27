package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The two allowed phones and the photo folder. */
class Store {
    private final SharedPreferences p;
    private final Context c;

    Store(Context c) { this.c = c; p = c.getSharedPreferences("tv", Context.MODE_PRIVATE); }

    static final int MAX_PHONES = 2;

    Set<String> phones() { return new HashSet<>(p.getStringSet("phones", new HashSet<>())); }

    /** Gives a new phone one of the places, or null when both are taken. */
    String join() {
        synchronized (Store.class) {
            Set<String> all = phones();
            if (all.size() >= MAX_PHONES) return null;
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            all.add(s.toString());
            p.edit().putStringSet("phones", all).commit();
            return s.toString();
        }
    }

    void leave(String id) {
        synchronized (Store.class) {
            Set<String> all = phones();
            all.remove(id);
            p.edit().putStringSet("phones", all).commit();
        }
    }

    void forgetAll() { synchronized (Store.class) { p.edit().remove("phones").commit(); } }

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
