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
    static final int[][] COLORS = {{0xFF0B1F3A, 0xFF1F6F8B}, {0xFF2B1055, 0xFF7597DE}, {0xFF3A1C1C, 0xFFD76D47},
            {0xFF0F3D2E, 0xFF5FA777}, {0xFF232526, 0xFF5B6467}, {0xFF000000, 0xFF14213D}};

    SharedPreferences prefs() { return p; }

    /** Home screen wallpaper: "photos" (changing), "photo:name.jpg" or "g:number" (a colour). */
    String wall() {
        String w = p.getString("wall", "photos");
        if (w.startsWith("photo:") && !new File(dir(), w.substring(6)).isFile()) w = "photos";
        return w.equals("photos") && photos().length == 0 ? "g:0" : w;
    }

    boolean setWall(String w) {
        boolean ok = w.equals("photos") || w.matches("g:[0-" + (COLORS.length - 1) + "]")
                || w.startsWith("photo:") && validName(w.substring(6)) && new File(dir(), w.substring(6)).isFile();
        if (ok) p.edit().putString("wall", w).commit();
        return ok;
    }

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
