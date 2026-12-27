package io.github.tusharzombade.tvremote;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/** Sends button presses through the TV's built-in remote service, on the TV itself. */
class Remote {
    private static final int KEYS = 6466, PAIR = 6467, FEATURES = 622;
    private final Context ctx;
    private final Store store;
    private Identity id;
    private SSLSocket pairing, link;
    private CountDownLatch ready;

    Remote(Context c) { ctx = c; store = new Store(c); }

    // ---- pairing: the TV shows a 6-character code, the user types it on the phone

    synchronized void pairStart() throws Exception {
        close(pairing);
        pairing = open(PAIR);
        send(pairing, pairMsg(10, join(str(1, "atvremote"), str(2, "TV Remote"))));
        expect(11);
        byte[] hex6 = join(num(1, 3), num(2, 6));
        send(pairing, pairMsg(20, join(bytes(1, hex6), num(3, 1))));
        expect(20);
        send(pairing, pairMsg(30, join(bytes(1, hex6), num(2, 1))));
        expect(31);
    }

    synchronized void pairFinish(String code) throws Exception {
        if (pairing == null) throw new IOException("Start pairing first");
        if (code == null || !code.matches("[0-9A-Fa-f]{6}")) throw new IOException("Type the 6 characters shown on the TV");
        byte[] c = new BigInteger("1" + code, 16).toByteArray(); // 01 + three code bytes
        RSAPublicKey mine = (RSAPublicKey) id().cert.getPublicKey();
        RSAPublicKey tv = (RSAPublicKey) pairing.getSession().getPeerCertificates()[0].getPublicKey();
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        d.update(plain(mine.getModulus()));
        d.update(plain(mine.getPublicExponent()));
        d.update(plain(tv.getModulus()));
        d.update(plain(tv.getPublicExponent()));
        d.update(c, 2, 2);
        byte[] secret = d.digest();
        if (secret[0] != c[1]) throw new IOException("Wrong code, try again");
        send(pairing, pairMsg(40, bytes(1, secret)));
        expect(41);
        close(pairing);
        pairing = null;
        store.setPaired(true);
    }

    private void expect(int field) throws IOException {
        Map<Integer, Object> m = parse(receive(pairing));
        Object status = m.get(2);
        if (!(status instanceof Long) || (Long) status != 200 || !m.containsKey(field)) {
            close(pairing);
            pairing = null;
            throw new IOException("The TV refused pairing, try again");
        }
    }

    private static byte[] pairMsg(int field, byte[] body) throws IOException {
        return join(num(1, 2), num(2, 200), bytes(field, body));
    }

    private static byte[] plain(BigInteger n) {
        byte[] b = n.toByteArray();
        if (b[0] != 0) return b;
        byte[] r = new byte[b.length - 1];
        System.arraycopy(b, 1, r, 0, r.length);
        return r;
    }

    // ---- key presses

    synchronized void key(int code) throws Exception {
        byte[] press = bytes(10, join(num(1, code), num(2, 3)));
        connect();
        try {
            send(link, press);
        } catch (IOException e) {
            close(link);
            connect();
            send(link, press);
        }
    }

    private void connect() throws Exception {
        if (link != null && !link.isClosed()) return;
        SSLSocket s = open(KEYS);
        CountDownLatch l = new CountDownLatch(1);
        link = s;
        ready = l;
        new Thread(() -> listen(s, l)).start();
        if (!l.await(5, TimeUnit.SECONDS)) {
            close(s);
            throw new IOException("The TV did not accept the remote. Pair it again.");
        }
    }

    private void listen(SSLSocket s, CountDownLatch l) {
        try {
            while (true) {
                Map<Integer, Object> m = parse(receive(s));
                if (m.containsKey(1)) {
                    byte[] info = join(str(1, "TV Remote"), str(2, "TV Remote"), num(3, 1), str(4, "1"), str(5, "atvremote"), str(6, "1.0.0"));
                    send(s, bytes(1, join(num(1, FEATURES), bytes(2, info))));
                } else if (m.containsKey(2)) {
                    send(s, bytes(2, num(1, FEATURES)));
                    l.countDown();
                } else if (m.containsKey(8)) {
                    Object v = parse((byte[]) m.get(8)).get(1);
                    send(s, bytes(9, num(1, v instanceof Long ? (Long) v : 0)));
                }
            }
        } catch (Exception e) {
            close(s);
        }
    }

    // ---- connection (always to this TV, 127.0.0.1)

    private Identity id() throws Exception {
        if (id == null) id = new Identity(ctx.getFilesDir());
        return id;
    }

    private SSLSocket open(int port) throws Exception {
        Identity me = id();
        SSLContext c = SSLContext.getInstance("TLS");
        c.init(new KeyManager[]{new OneKey(me)}, new TrustManager[]{new LocalTrust()}, null);
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress("127.0.0.1", port), 4000);
        SSLSocket s = (SSLSocket) c.getSocketFactory().createSocket(raw, "127.0.0.1", port, true);
        s.setEnabledProtocols(new String[]{"TLSv1.2"});
        s.setSoTimeout(port == PAIR ? 10000 : 0);
        try {
            s.startHandshake();
        } catch (IOException e) {
            close(s);
            throw new IOException(port == PAIR ? "The TV's remote service did not answer" : "Pair the remote first");
        }
        return s;
    }

    private static void close(Socket s) {
        try { if (s != null) s.close(); } catch (IOException ignored) { }
    }

    /** The TV's certificate is self-signed; the connection never leaves the TV. */
    private static class LocalTrust implements X509TrustManager {
        public void checkClientTrusted(X509Certificate[] c, String a) { }
        public void checkServerTrusted(X509Certificate[] c, String a) { }
        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }

    private static class OneKey extends X509ExtendedKeyManager {
        private final Identity me;
        OneKey(Identity i) { me = i; }
        public String[] getClientAliases(String t, Principal[] p) { return new String[]{"me"}; }
        public String chooseClientAlias(String[] t, Principal[] p, Socket s) { return "me"; }
        public String chooseEngineClientAlias(String[] t, Principal[] p, SSLEngine e) { return "me"; }
        public String[] getServerAliases(String t, Principal[] p) { return null; }
        public String chooseServerAlias(String t, Principal[] p, Socket s) { return null; }
        public X509Certificate[] getCertificateChain(String a) { return new X509Certificate[]{me.cert}; }
        public PrivateKey getPrivateKey(String a) { return me.key; }
    }

    // ---- minimal protocol-buffer encoding

    private static void send(SSLSocket s, byte[] m) throws IOException {
        byte[] all = join(varint(m.length), m);
        synchronized (s) { s.getOutputStream().write(all); s.getOutputStream().flush(); }
    }

    private static byte[] receive(SSLSocket s) throws IOException {
        InputStream in = s.getInputStream();
        int n = 0, shift = 0, b;
        do {
            b = in.read();
            if (b < 0) throw new EOFException();
            n |= (b & 127) << shift;
            shift += 7;
        } while ((b & 128) != 0 && shift < 28);
        if (n < 0 || n > 1 << 20) throw new IOException("Bad message");
        byte[] m = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(m, got, n - got);
            if (r < 0) throw new EOFException();
            got += r;
        }
        return m;
    }

    private static Map<Integer, Object> parse(byte[] m) throws IOException {
        Map<Integer, Object> out = new HashMap<>();
        int[] p = {0};
        while (p[0] < m.length) {
            long tag = read(m, p);
            int f = (int) (tag >> 3), w = (int) (tag & 7);
            if (w == 0) out.put(f, read(m, p));
            else if (w == 2) {
                int n = (int) read(m, p);
                if (n < 0 || n > m.length - p[0]) throw new IOException("Bad message");
                byte[] v = new byte[n];
                System.arraycopy(m, p[0], v, 0, n);
                p[0] += n;
                out.put(f, v);
            } else if (w == 5) p[0] += 4;
            else if (w == 1) p[0] += 8;
            else throw new IOException("Bad message");
        }
        return out;
    }

    private static long read(byte[] m, int[] p) throws IOException {
        long v = 0;
        for (int s = 0; s < 64; s += 7) {
            if (p[0] >= m.length) throw new IOException("Bad message");
            byte b = m[p[0]++];
            v |= (long) (b & 127) << s;
            if (b >= 0) return v;
        }
        throw new IOException("Bad message");
    }

    private static byte[] varint(long v) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        while ((v & ~127L) != 0) { o.write((int) (v & 127) | 128); v >>>= 7; }
        o.write((int) v);
        return o.toByteArray();
    }

    private static byte[] num(int f, long v) throws IOException { return join(varint((long) f << 3), varint(v)); }
    private static byte[] bytes(int f, byte[] b) throws IOException { return join(varint((long) f << 3 | 2), varint(b.length), b); }
    private static byte[] str(int f, String s) throws IOException { return bytes(f, s.getBytes(StandardCharsets.UTF_8)); }

    private static byte[] join(byte[]... parts) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : parts) o.write(b);
        return o.toByteArray();
    }
}
