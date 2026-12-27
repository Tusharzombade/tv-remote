package io.github.tusharzombade.tvremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The TV's home screen: wallpaper, clock, date, credit and a row of apps. */
public class HomeActivity extends Activity {
    private Store store;
    private SlideView slides;
    private ImageView still;
    private LinearLayout row;
    private boolean visible;
    private final SharedPreferences.OnSharedPreferenceChangeListener changed = (p, k) -> {
        if ("wall".equals(k)) runOnUiThread(this::wallpaper);
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startForegroundService(new Intent(this, TvService.class));
        store = new Store(this);
        FrameLayout root = new FrameLayout(this);
        slides = new SlideView(this, true);
        still = new ImageView(this);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xA6000000, 0x1A000000, 0xB3000000}));
        root.addView(slides, new FrameLayout.LayoutParams(-1, -1));
        root.addView(still, new FrameLayout.LayoutParams(-1, -1));
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        Info.add(root);
        row = new LinearLayout(this);
        row.setClipChildren(false);
        root.setClipChildren(false);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = dp(40);
        root.addView(row, p);
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        tiles();
        store.prefs().registerOnSharedPreferenceChangeListener(changed);
        wallpaper();
    }

    @Override protected void onStop() {
        visible = false;
        store.prefs().unregisterOnSharedPreferenceChangeListener(changed);
        slides.stop();
        still.setImageDrawable(null);
        super.onStop();
    }

    @Override public void onBackPressed() { }

    private void wallpaper() {
        if (!visible) return;
        String w = store.wall();
        slides.stop();
        still.setImageDrawable(null);
        still.setBackground(null);
        if (w.startsWith("photo:")) {
            File f = new File(store.dir(), w.substring(6));
            new Thread(() -> {
                Bitmap b = SlideView.load(f, 1920);
                runOnUiThread(() -> { if (visible && w.equals(store.wall())) still.setImageBitmap(b); });
            }).start();
        } else if (w.startsWith("g:")) {
            still.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, Store.COLORS[w.charAt(2) - '0']));
        } else slides.start();
    }

    private void tiles() {
        int focus = Math.max(0, row.indexOfChild(row.getFocusedChild()));
        row.removeAllViews();
        for (String pkg : Apps.MAIN.values()) {
            Intent i = Apps.launch(this, pkg);
            if (i == null) continue;
            Drawable d = null;
            CharSequence name = pkg;
            try {
                d = Apps.banner(this, i);
                name = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0));
            } catch (PackageManager.NameNotFoundException ignored) { }
            tile(d, name, () -> open(i));
        }
        tile(null, "More apps", this::more);
        tile(null, "Settings", () -> open(new Intent(Settings.ACTION_SETTINGS)));
        row.getChildAt(Math.min(focus, row.getChildCount() - 1)).requestFocus();
    }

    private void tile(Drawable picture, CharSequence name, Runnable go) {
        View v;
        if (picture != null) {
            ImageView i = new ImageView(this);
            i.setImageDrawable(picture);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v = i;
        } else {
            TextView t = new TextView(this);
            t.setText(name);
            t.setTextSize(17);
            t.setTextColor(0xFFFFFFFF);
            t.setGravity(Gravity.CENTER);
            v = t;
        }
        GradientDrawable back = new GradientDrawable(), ring = new GradientDrawable();
        back.setColor(0xE61A2740);
        back.setCornerRadius(dp(10));
        ring.setColor(0);
        ring.setCornerRadius(dp(10));
        ring.setStroke(dp(3), 0xFFFFFFFF);
        v.setBackground(back);
        v.setClipToOutline(true);
        v.setContentDescription(name);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> go.run());
        v.setOnFocusChangeListener((x, on) -> {
            x.setForeground(on ? ring : null);
            x.animate().scaleX(on ? 1.1f : 1f).scaleY(on ? 1.1f : 1f).setDuration(120);
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(128), dp(72));
        p.setMargins(dp(8), dp(8), dp(8), dp(8));
        row.addView(v, p);
    }

    private void more() {
        PackageManager pm = getPackageManager();
        List<String> names = new ArrayList<>();
        List<Intent> list = new ArrayList<>();
        List<ResolveInfo> all = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
        all.sort(new ResolveInfo.DisplayNameComparator(pm));
        for (ResolveInfo r : all) {
            if (Apps.MAIN.containsValue(r.activityInfo.packageName)) continue;
            names.add(r.loadLabel(pm).toString());
            list.add(new Intent(Intent.ACTION_MAIN).setClassName(r.activityInfo.packageName, r.activityInfo.name));
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("More apps")
                .setItems(names.toArray(new String[0]), (d, n) -> open(list.get(n))).show();
    }

    private void open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(this, "Could not open it", Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
