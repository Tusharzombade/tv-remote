package io.github.tusharzombade.tvremote;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

public class SlideActivity extends Activity {
    private SlideView v;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        v = new SlideView(this, false);
        setContentView(v);
    }
    @Override protected void onStart() { super.onStart(); v.start(); }
    @Override protected void onStop() { v.stop(); super.onStop(); finish(); }
}
