package io.github.tusharzombade.tvremote;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Shows the address and PIN to use on the phone. */
public class MainActivity extends Activity {
    private TextView text;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startForegroundService(new Intent(this, TvService.class));
        text = new TextView(this);
        text.setTextSize(28);
        text.setGravity(Gravity.CENTER);
        text.setBackgroundColor(0xFF0B1220);
        text.setTextColor(0xFFFFFFFF);
        setContentView(text);
    }

    @Override protected void onResume() {
        super.onResume();
        String ip = Web.localIp();
        text.setText(ip == null ? "Connect the TV to Wi-Fi, then open this app again."
                : "On your phone (same Wi-Fi), open\n\nhttp://" + ip + ":" + Web.PORT
                + "\n\nPIN: " + new Store(this).pin());
    }
}
