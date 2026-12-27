package io.github.tusharzombade.tvremote;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** Clock and date in the top left corner, credit in the top right corner. Always shown. */
class Info {
    static void add(FrameLayout parent) {
        Context c = parent.getContext();
        LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        TextClock time = new TextClock(c), date = new TextClock(c);
        time.setFormat12Hour("h:mm a");
        time.setFormat24Hour("HH:mm");
        date.setFormat12Hour("EEEE, d MMMM yyyy");
        date.setFormat24Hour("EEEE, d MMMM yyyy");
        style(time, 60, "sans-serif-light");
        style(date, 22, "sans-serif");
        left.addView(time);
        left.addView(date);
        TextView credit = new TextView(c);
        credit.setText("Engineered By:\nTushar Zombade");
        credit.setGravity(Gravity.END);
        style(credit, 20, "sans-serif");
        parent.addView(left, at(c, Gravity.TOP | Gravity.START));
        parent.addView(credit, at(c, Gravity.TOP | Gravity.END));
    }

    private static void style(TextView t, int size, String font) {
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setShadowLayer(12, 0, 2, 0xCC000000);
    }

    private static FrameLayout.LayoutParams at(Context c, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, gravity);
        int m = (int) (40 * c.getResources().getDisplayMetrics().density);
        p.setMargins(m, m * 3 / 4, m, m);
        return p;
    }
}
