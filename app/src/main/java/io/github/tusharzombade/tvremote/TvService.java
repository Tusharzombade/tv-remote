package io.github.tusharzombade.tvremote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Keeps the phone page available while the TV is on. */
public class TvService extends Service {
    private Web web;

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("tv", "TV Remote", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "tv")
                .setSmallIcon(R.drawable.icon).setContentTitle("TV Remote is ready").build());
        web = new Web(this);
        web.start();
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }
    @Override public void onDestroy() { web.stop(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
