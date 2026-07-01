package com.example.callrecorder.recorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

/**
 * Minimal foreground service of type {@code microphone}.
 *
 * <p>On Android 10+ RECORD_AUDIO is a "while-in-use" permission: once the app is
 * backgrounded (which happens the moment the system dialer opens), the mic input
 * is silenced UNLESS a foreground service with the microphone type is running.
 * This service exists solely to keep that grant alive for the duration of a
 * recording. The actual {@link AudioRecorderManager} lives in the plugin, in the
 * same process, so it keeps receiving audio while this service is active.
 */
public class RecordingService extends Service {

    public static final String CHANNEL_ID = "call_recorder_channel";
    private static final int NOTIFICATION_ID = 4212;

    public static void start(Context context) {
        Intent intent = new Intent(context, RecordingService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, RecordingService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Call Recorder")
                .setContentText("Recording in progress…")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                : 0;
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type);
        return START_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Call Recording",
                        NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Shown while a call is being recorded");
                nm.createNotificationChannel(channel);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
