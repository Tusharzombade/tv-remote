package io.github.tusharzombade.tvremote;

import android.hardware.input.InputManager;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

/** Started through the TV's debugging connection. Reads one key code per line and presses it. */
public class KeyMain {
    public static void main(String[] args) throws Exception {
        Object im = InputManager.class.getDeclaredMethod("getInstance").invoke(null);
        Method inject = InputManager.class.getMethod("injectInputEvent", InputEvent.class, int.class);
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        for (String l = in.readLine(); l != null; l = in.readLine()) {
            int code = Integer.parseInt(l.trim());
            long t = SystemClock.uptimeMillis();
            for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
                inject.invoke(im, new KeyEvent(t, SystemClock.uptimeMillis(), action, code, 0, 0,
                        KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), 0);
        }
    }
}
