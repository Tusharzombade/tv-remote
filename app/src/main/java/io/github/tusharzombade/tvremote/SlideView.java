package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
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

/** Full-screen photos in random order: slideshow, or slower and edge to edge behind the home screen. */
class SlideView extends FrameLayout {
    private final long each;
    private final boolean home;
    private int run;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ImageView[] v = new ImageView[2];
    private final TextView note;
    private final List<File> queue = new ArrayList<>();
    private int top;
    private boolean running;

    SlideView(Context c, boolean home) {
        super(c);
        this.home = home;
        each = home ? 30000 : 10000;
        setBackgroundColor(0xFF000000);
        for (int i = 0; i < 2; i++) {
            v[i] = new ImageView(c);
            v[i].setAlpha(0f);
            addView(v[i], new LayoutParams(-1, -1));
        }
        note = new TextView(c);
        note.setTextSize(24);
        note.setTextColor(0xFFFFFFFF);
        note.setGravity(Gravity.CENTER);
        addView(note, new LayoutParams(-1, -1));
        if (!home) Info.add(this);
    }

    void start() { if (!running) { running = true; next(); } }
    void stop() {
        running = false;
        run++;
        h.removeCallbacksAndMessages(null);
        queue.clear();
        for (ImageView i : v) { i.animate().cancel(); i.setAlpha(0f); i.setImageDrawable(null); i.setBackground(null); }
    }

    private void next() {
        if (!running) return;
        if (queue.isEmpty()) {
            queue.addAll(Arrays.asList(new Store(getContext()).photos()));
            Collections.shuffle(queue);
        }
        if (queue.isEmpty()) {
            note.setText("No photos yet. Add some from your phone.");
            h.postDelayed(this::next, each);
            return;
        }
        File f = queue.remove(0);
        int mine = run;
        new Thread(() -> {
            Bitmap b = load(f, 1920);
            h.post(() -> { if (mine == run) show(b); });
        }).start();
    }

    private void show(Bitmap b) {
        if (!running) return;
        if (b == null) { h.postDelayed(this::next, 500); return; }
        note.setText("");
        int n = 1 - top;
        put(v[n], b, home);
        v[n].animate().alpha(1f).setDuration(1200);
        v[top].animate().alpha(0f).setDuration(1200);
        top = n;
        h.postDelayed(this::next, each);
    }

    /** Behind the home screen, wide photos fill the screen; tall ones stay whole on a blurred copy of themselves. */
    static void put(ImageView i, Bitmap b, boolean home) {
        boolean tall = b.getHeight() > b.getWidth();
        i.setScaleType(home && !tall ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        i.setBackground(home && tall ? new BitmapDrawable(i.getResources(), Bitmap.createScaledBitmap(b, 12, 16, true)) : null);
        i.setImageBitmap(b);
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
