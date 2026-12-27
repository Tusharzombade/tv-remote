package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.util.Base64;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Presses buttons through this TV's own debugging port. The TV asks for approval once. */
class Adb {
    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f,
            CLSE = 0x45534c43, WRTE = 0x45545257;
    private static final byte[] SHA1 = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
    private final Context c;
    private Thread worker;
    private volatile Socket socket;
    private volatile boolean up, asking;
    private volatile String error;
    private volatile int remoteId;
    private volatile Semaphore credit = new Semaphore(0);

    Adb(Context c) { this.c = c; }

    synchronized void key(int code) throws Exception {
        for (int attempt = 0; ; attempt++) {
            connect();
            try {
                if (!credit.tryAcquire(4, TimeUnit.SECONDS)) throw new IOException("The TV did not respond");
                send(socket, WRTE, 1, remoteId, (code + "\n").getBytes(StandardCharsets.US_ASCII));
                return;
            } catch (IOException e) {
                stop();
                if (attempt > 0) throw e;
            }
        }
    }

    synchronized void stop() {
        up = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        try { if (worker != null) worker.join(1000); } catch (InterruptedException ignored) { }
    }

    private void connect() throws Exception {
        if (up) return;
        if (worker == null || !worker.isAlive()) {
            error = null;
            asking = false;
            credit = new Semaphore(0);
            worker = new Thread(this::run);
            worker.start();
        }
        for (int i = 0; i < 80; i++) {
            if (up) return;
            if (asking) throw new IOException("Look at the TV: tick Always allow and choose OK with the normal remote, then try again");
            if (error != null) throw new IOException(error);
            Thread.sleep(100);
        }
        throw new IOException("The TV did not respond");
    }

    private void run() {
        try (Socket s = new Socket()) {
            socket = s;
            s.connect(new InetSocketAddress("127.0.0.1", 5555), 3000);
            s.setTcpNoDelay(true);
            s.setSoTimeout(90000);
            DataInputStream in = new DataInputStream(s.getInputStream());
            RSAPrivateKey key = key();
            boolean signed = false;
            send(s, CNXN, 0x01000000, 4096, text("host::"));
            while (true) {
                byte[] h = new byte[24];
                in.readFully(h);
                ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
                int cmd = b.getInt(), arg0 = b.getInt(), arg1 = b.getInt(), n = b.getInt();
                if (n < 0 || n > 1 << 20) throw new IOException("Bad reply from the TV");
                byte[] data = new byte[n];
                in.readFully(data);
                if (cmd == AUTH && arg0 == 1) {
                    if (!signed) {
                        signed = true;
                        Signature sig = Signature.getInstance("NONEwithRSA");
                        sig.initSign(key);
                        sig.update(SHA1);
                        sig.update(data);
                        send(s, AUTH, 2, 0, sig.sign());
                    } else if (!asking) {
                        send(s, AUTH, 3, 0, text(publicKey(key) + " tv-remote-app"));
                        asking = true;
                    }
                } else if (cmd == CNXN) {
                    asking = false;
                    s.setSoTimeout(0);
                    send(s, OPEN, 1, 0, text("exec:export CLASSPATH=" + c.getPackageCodePath()
                            + "; exec app_process / " + KeyMain.class.getName() + " 2>&1"));
                } else if (cmd == OKAY) {
                    remoteId = arg0;
                    credit.release();
                    up = true;
                } else if (cmd == WRTE) {
                    Log.w("TvRemote", new String(data, StandardCharsets.UTF_8));
                    send(s, OKAY, 1, arg0, new byte[0]);
                } else if (cmd == CLSE) {
                    throw new IOException("The TV closed the button connection");
                }
            }
        } catch (SocketTimeoutException e) {
            error = "Not approved on the TV. Try again.";
        } catch (java.net.ConnectException e) {
            error = "USB debugging is off on the TV";
        } catch (Exception e) {
            Log.w("TvRemote", e);
            error = "Button connection failed: " + e.getMessage();
        } finally {
            up = false;
            asking = false;
        }
    }

    private static byte[] text(String s) { return (s + "\0").getBytes(StandardCharsets.UTF_8); }

    private static void send(Socket s, int cmd, int a, int b, byte[] d) throws IOException {
        int sum = 0;
        for (byte x : d) sum += x & 255;
        ByteBuffer m = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
        m.putInt(cmd).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(~cmd).put(d);
        synchronized (s) {
            OutputStream o = s.getOutputStream();
            o.write(m.array());
            o.flush();
        }
    }

    private RSAPrivateKey key() throws Exception {
        File f = new File(c.getFilesDir(), "buttons.key");
        if (!f.exists()) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(new RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4));
            Files.write(f.toPath(), g.generateKeyPair().getPrivate().getEncoded());
        }
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(f.toPath())));
    }

    /** Public key in the layout the TV expects. */
    private static String publicKey(RSAPrivateKey k) {
        BigInteger n = k.getModulus(), word = BigInteger.ONE.shiftLeft(32);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        little(o, BigInteger.valueOf(64), 4);
        little(o, word.subtract(n.mod(word).modInverse(word)), 4);
        little(o, n, 256);
        little(o, BigInteger.ONE.shiftLeft(4096).mod(n), 256);
        little(o, RSAKeyGenParameterSpec.F4, 4);
        return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }

    private static void little(ByteArrayOutputStream o, BigInteger v, int size) {
        for (int i = 0; i < size; i++) o.write(v.shiftRight(8 * i).intValue() & 255);
    }
}
