package io.github.tusharzombade.tvremote;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shows the address to open on the phone and lets you free the two phone places. */
public class MainActivity extends Activity {
    private TextView text;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startForegroundService(new Intent(this, TvService.class));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFF0B1220);
        text = new TextView(this);
        text.setTextSize(28);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(0xFFFFFFFF);
        text.setPadding(0, 0, 0, 40);
        Button forget = new Button(this);
        forget.setText("Forget phones");
        forget.setOnClickListener(v -> { new Store(this).forgetAll(); refresh(); });
        box.addView(text);
        box.addView(forget, new LinearLayout.LayoutParams(-2, -2));
        setContentView(box);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        String ip = Web.localIp();
        text.setText(ip == null ? "Connect the TV to Wi-Fi, then open this app again."
                : "On your phone (same Wi-Fi), open\n\nhttp://" + ip + ":" + Web.PORT
                + "\n\nPhones connected: " + new Store(this).phones().size() + " of " + Store.MAX_PHONES);
    }
}
