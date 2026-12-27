package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** The page the phone opens, and the requests its buttons send. Home network only, two phones at most. */
class Web {
    static final int PORT = 8090;
    private static final int MAX_UPLOAD = 15 * 1024 * 1024, MAX_PHOTOS = 500;
    private static final Map<String, Integer> KEYS = new HashMap<>();
    private static final Map<String, String> APPS = new HashMap<>();
    static {
        KEYS.put("up", 19); KEYS.put("down", 20); KEYS.put("left", 21); KEYS.put("right", 22); KEYS.put("ok", 23);
        KEYS.put("home", 3); KEYS.put("back", 4); KEYS.put("power", 26); KEYS.put("play", 85);
        KEYS.put("volup", 24); KEYS.put("voldown", 25); KEYS.put("mute", 164);
        APPS.put("youtube", "com.google.android.youtube.tv");
        APPS.put("netflix", "com.netflix.ninja");
        APPS.put("prime", "com.amazon.amazonvideo.livingroom");
        APPS.put("hotstar", "in.startv.hotstar");
    }

    private final Context c;
    private final Store store;
    private final Adb adb;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private ServerSocket server;
    private volatile boolean on;

    Web(Context c) { this.c = c; store = new Store(c); adb = new Adb(c); }

    void start() {
        on = true;
        new Thread(() -> {
            while (on) {
                try (ServerSocket s = new ServerSocket(PORT)) {
                    server = s;
                    while (on) { Socket k = s.accept(); pool.execute(() -> serve(k)); }
                } catch (IOException e) {
                    try { Thread.sleep(3000); } catch (InterruptedException x) { return; }
                }
            }
        }).start();
    }

    void stop() {
        on = false;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        pool.shutdownNow();
        adb.stop();
    }

    static String localIp() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
        } catch (Exception ignored) { }
        return null;
    }

    private static class Fail extends Exception {
        final int code;
        Fail(int code, String m) { super(m); this.code = code; }
    }

    private void serve(Socket k) {
        try (Socket s = k) {
            InetAddress from = s.getInetAddress();
            if (!(from instanceof Inet4Address) || !(from.isSiteLocalAddress() || from.isLoopbackAddress())) return;
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            try {
                handle(in, out);
            } catch (Fail e) {
                json(out, e.code, new JSONObject().put("error", e.getMessage()), null);
            } catch (IOException e) {
                json(out, 500, new JSONObject().put("error", String.valueOf(e.getMessage())), null);
            }
        } catch (Exception ignored) { }
    }

    private void handle(InputStream in, OutputStream out) throws Exception {
        String[] first = line(in).split(" ");
        if (first.length < 2) throw new Fail(400, "Bad request");
        Map<String, String> head = new HashMap<>();
        for (String l = line(in); !l.isEmpty(); l = line(in)) {
            int i = l.indexOf(':');
            if (i > 0) head.put(l.substring(0, i).trim().toLowerCase(Locale.ROOT), l.substring(i + 1).trim());
            if (head.size() > 60) throw new Fail(400, "Bad request");
        }
        // Only answer to an IP address, so other websites cannot reach this page through a made-up name.
        if (!head.getOrDefault("host", "").matches("[0-9.]+(:[0-9]+)?")) throw new Fail(403, "Open this page by its IP address");
        boolean post = first[0].equals("POST");
        String path = first[1].split("\\?")[0];

        if (!post && path.equals("/")) {
            // The home-screen icon carries the phone's id, because it does not share cookies with the browser.
            int q = first[1].indexOf("?k=");
            String id = phone(q < 0 ? null : first[1].substring(q + 3));
            send(out, 200, "text/html; charset=utf-8", asset("remote.html"), id == null ? null : setCookie(id));
            return;
        }
        if (!post && path.equals("/icon.png")) { send(out, 200, "image/png", png(c.getDrawable(R.drawable.icon), 192, 192), null); return; }
        if (!post && path.equals("/manifest.json")) {
            send(out, 200, "application/manifest+json", ("{\"name\":\"TV Remote\",\"short_name\":\"TV Remote\",\"display\":\"standalone\","
                    + "\"background_color\":\"#0b1220\",\"theme_color\":\"#0b1220\",\"icons\":[{\"src\":\"/icon.png\",\"sizes\":\"192x192\",\"type\":\"image/png\"}]}")
                    .getBytes(StandardCharsets.UTF_8), null);
            return;
        }
        // Requests that change something must come from our own page.
        if (post && !"1".equals(head.get("x-tv"))) throw new Fail(403, "Not allowed");
        String me = phone(cookie(head.get("cookie")));
        if (post && path.equals("/api/join")) {
            if (me == null) {
                if (!head.getOrDefault("user-agent", "").matches(".*(iPhone|Android|Mobile).*")) throw new Fail(403, "Open this page on a phone");
                me = store.join();
            }
            if (me == null) throw new Fail(403, "Two phones are already connected. To change them, open TV Remote on the TV and choose Forget phones.");
            json(out, 200, new JSONObject().put("id", me), setCookie(me));
            return;
        }
        if (me == null) throw new Fail(401, "This phone is not connected");

        JSONObject ok = new JSONObject().put("ok", true);
        if (!post && path.equals("/api/state")) {
            JSONArray p = new JSONArray(), a = new JSONArray();
            for (File f : store.photos()) p.put(f.getName());
            for (String n : new String[]{"youtube", "netflix", "prime", "hotstar"})
                if (launch(APPS.get(n)) != null) a.put(n);
            json(out, 200, ok.put("photos", p).put("apps", a), null);
        } else if (!post && path.startsWith("/photo/")) {
            Bitmap b = SlideView.load(photo(path.substring(7)), 360);
            if (b == null) throw new Fail(404, "Not found");
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 80, o);
            send(out, 200, "image/jpeg", o.toByteArray(), "Cache-Control: private, max-age=86400\r\n");
        } else if (!post && path.startsWith("/logo/")) {
            Intent i = launch(APPS.get(path.substring(6)));
            if (i == null) throw new Fail(404, "Not installed");
            PackageManager pm = c.getPackageManager();
            Drawable d = pm.getActivityBanner(i);
            if (d == null) d = pm.getApplicationBanner(i.getPackage() != null ? i.getPackage() : i.getComponent().getPackageName());
            if (d != null) send(out, 200, "image/png", png(d, 320, 180), "Cache-Control: private, max-age=86400\r\n");
            else send(out, 200, "image/png", png(pm.getActivityIcon(i), 180, 180), "Cache-Control: private, max-age=86400\r\n");
        } else if (post && path.startsWith("/api/key/")) {
            Integer key = KEYS.get(path.substring(9));
            if (key == null) throw new Fail(404, "Unknown button");
            adb.key(key);
            json(out, 200, ok, null);
        } else if (post && path.startsWith("/api/app/")) {
            Intent i = launch(APPS.get(path.substring(9)));
            if (i == null) throw new Fail(404, "That app is not on the TV");
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            json(out, 200, ok, null);
        } else if (post && (path.equals("/api/bright/up") || path.equals("/api/bright/down"))) {
            json(out, 200, ok.put("level", brightness(path.endsWith("up") ? 10 : -10)), null);
        } else if (post && path.equals("/api/slideshow")) {
            c.startActivity(new Intent(c, SlideActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            json(out, 200, ok, null);
        } else if (post && path.equals("/api/leave")) {
            store.leave(me);
            json(out, 200, ok, null);
        } else if (post && path.equals("/api/photos")) {
            json(out, 200, ok.put("name", upload(body(in, head, MAX_UPLOAD))), null);
        } else if (post && path.startsWith("/api/delete/")) {
            if (!photo(path.substring(12)).delete()) throw new Fail(500, "Could not delete the photo");
            json(out, 200, ok, null);
        } else throw new Fail(404, "Not found");
    }

    private synchronized int brightness(int step) throws Fail {
        int now = Settings.Global.getInt(c.getContentResolver(), "picture_backlight", -1);
        if (now < 0) throw new Fail(404, "This TV has no brightness setting for apps");
        int next = Math.max(5, Math.min(100, now + step));
        try {
            Settings.Global.putInt(c.getContentResolver(), "picture_backlight", next);
        } catch (SecurityException e) {
            throw new Fail(403, "Brightness is not allowed yet on this TV");
        }
        return next;
    }

    private String phone(String id) {
        if (id != null) for (String x : store.phones()) if (same(x, id)) return x;
        return null;
    }

    private static String cookie(String head) {
        if (head != null)
            for (String x : head.split(";"))
                if (x.trim().startsWith("tv=")) return x.trim().substring(3);
        return null;
    }

    private static String setCookie(String id) {
        return "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nSet-Cookie: tv=" + id + "; Path=/; Max-Age=31536000; HttpOnly; SameSite=Strict\r\n";
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private Intent launch(String pkg) {
        if (pkg == null) return null;
        Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : c.getPackageManager().getLaunchIntentForPackage(pkg);
    }

    private File photo(String name) throws Fail {
        File f = new File(store.dir(), name);
        if (!Store.validName(name) || !f.isFile()) throw new Fail(404, "Not found");
        return f;
    }

    private String upload(byte[] b) throws Exception {
        if (store.photos().length >= MAX_PHOTOS) throw new Fail(409, "The TV already has " + MAX_PHOTOS + " photos");
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (!"image/jpeg".equals(o.outMimeType)) throw new Fail(415, "That is not a photo");
        String name = "p" + System.currentTimeMillis() + "_" + (System.nanoTime() % 100000 + 100000) + ".jpg";
        File tmp = new File(store.dir(), name + ".part");
        try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(b); }
        if (!tmp.renameTo(new File(store.dir(), name))) { tmp.delete(); throw new Fail(500, "Could not save the photo"); }
        return name;
    }

    private static byte[] body(InputStream in, Map<String, String> head, int max) throws Exception {
        int n;
        try { n = Integer.parseInt(head.getOrDefault("content-length", "0")); }
        catch (NumberFormatException e) { throw new Fail(400, "Bad request"); }
        if (n < 0 || n > max) throw new Fail(413, "Too large");
        byte[] b = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(b, got, n - got);
            if (r < 0) throw new Fail(400, "Upload stopped early");
            got += r;
        }
        return b;
    }

    private static String line(InputStream in) throws Exception {
        StringBuilder s = new StringBuilder();
        for (int b = in.read(); b != '\n'; b = in.read()) {
            if (b < 0 || s.length() > 8000) throw new Fail(400, "Bad request");
            if (b != '\r') s.append((char) b);
        }
        return s.toString();
    }

    private byte[] asset(String n) throws IOException {
        try (InputStream in = c.getAssets().open(n)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int r = in.read(b); r > 0; r = in.read(b)) o.write(b, 0, r);
            return o.toByteArray();
        }
    }

    private static byte[] png(Drawable d, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    private static void json(OutputStream out, int code, JSONObject o, String extra) throws IOException {
        send(out, code, "application/json", o.toString().getBytes(StandardCharsets.UTF_8), extra);
    }

    private static void send(OutputStream out, int code, String type, byte[] b, String extra) throws IOException {
        out.write(("HTTP/1.1 " + code + " X\r\nContent-Type: " + type + "\r\nContent-Length: " + b.length
                + "\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\n"
                + (extra == null ? "Cache-Control: no-store\r\n" : extra) + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(b);
        out.flush();
    }
}
