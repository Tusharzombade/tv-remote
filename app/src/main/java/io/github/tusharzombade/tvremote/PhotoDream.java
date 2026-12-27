package io.github.tusharzombade.tvremote;

import android.service.dreams.DreamService;

/** The same slideshow as the TV's screensaver. */
public class PhotoDream extends DreamService {
    private SlideView v;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setFullscreen(true);
        setInteractive(false);
        v = new SlideView(this, false);
        setContentView(v);
    }
    @Override public void onDreamingStarted() { super.onDreamingStarted(); v.start(); }
    @Override public void onDreamingStopped() { v.stop(); super.onDreamingStopped(); }
}
