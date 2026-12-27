package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Full-screen photos, changing every 10 seconds in random order. */
class SlideView extends FrameLayout {
    private static final long EACH_MS = 10000;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ImageView[] v = new ImageView[2];
    private final TextView note;
    private final List<File> queue = new ArrayList<>();
    private int top;
    private boolean running;

    SlideView(Context c) {
        super(c);
        setBackgroundColor(0xFF000000);
        for (int i = 0; i < 2; i++) {
            v[i] = new ImageView(c);
            v[i].setScaleType(ImageView.ScaleType.FIT_CENTER);
            v[i].setAlpha(0f);
            addView(v[i], new LayoutParams(-1, -1));
        }
        note = new TextView(c);
        note.setTextSize(24);
        note.setTextColor(0xFFFFFFFF);
        note.setGravity(Gravity.CENTER);
        addView(note, new LayoutParams(-1, -1));
    }

    void start() { if (!running) { running = true; next(); } }
    void stop() { running = false; h.removeCallbacksAndMessages(null); }

    private void next() {
        if (!running) return;
        if (queue.isEmpty()) {
            queue.addAll(Arrays.asList(new Store(getContext()).photos()));
            Collections.shuffle(queue);
        }
        if (queue.isEmpty()) {
            note.setText("No photos yet. Add some from your phone.");
            h.postDelayed(this::next, EACH_MS);
            return;
        }
        File f = queue.remove(0);
        new Thread(() -> {
            Bitmap b = load(f, 1920);
            h.post(() -> show(b));
        }).start();
    }

    private void show(Bitmap b) {
        if (!running) return;
        if (b == null) { h.postDelayed(this::next, 500); return; }
        note.setText("");
        int n = 1 - top;
        v[n].setImageBitmap(b);
        v[n].animate().alpha(1f).setDuration(1200);
        v[top].animate().alpha(0f).setDuration(1200);
        top = n;
        h.postDelayed(this::next, EACH_MS);
    }

    static Bitmap load(File f, int max) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0) return null;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
}
