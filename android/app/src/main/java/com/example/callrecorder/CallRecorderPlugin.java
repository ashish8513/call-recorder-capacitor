package com.example.callrecorder;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.core.content.ContextCompat;

import com.example.callrecorder.recorder.AudioPlayerManager;
import com.example.callrecorder.recorder.AudioRecorderManager;
import com.example.callrecorder.recorder.RecordingService;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;

import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Native Call Recorder plugin.
 *
 * Exposes the following methods to JavaScript (see src/plugins/callRecorder.js):
 *   dial, call, checkPermissions, requestPermissions,
 *   startRecording, stopRecording, listRecordings, play, stopPlayback, deleteRecording.
 *
 * The {@code checkPermissions} / {@code requestPermissions} methods are provided
 * automatically by the Capacitor {@link Plugin} base class based on the
 * {@link Permission} aliases declared below, returning e.g.
 * {@code { "microphone": "granted", "phone": "granted" }}.
 */
@CapacitorPlugin(
        name = "CallRecorder",
        permissions = {
                @Permission(alias = "microphone", strings = { Manifest.permission.RECORD_AUDIO }),
                @Permission(alias = "phone", strings = { Manifest.permission.CALL_PHONE })
        }
)
public class CallRecorderPlugin extends Plugin {

    private AudioRecorderManager recorderManager;
    private AudioPlayerManager playerManager;

    @Override
    public void load() {
        recorderManager = new AudioRecorderManager(getContext());
        playerManager = new AudioPlayerManager();
    }

    // ---------------------------------------------------------------------
    // Dialer
    // ---------------------------------------------------------------------

    @PluginMethod
    public void dial(PluginCall call) {
        String number = call.getString("number");
        if (number == null || number.trim().isEmpty()) {
            call.reject("A phone number is required");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception e) {
            call.reject("Could not open dialer: " + e.getMessage());
        }
    }

    /** Places the call directly. Requires the CALL_PHONE permission. */
    @PluginMethod
    public void call(PluginCall call) {
        String number = call.getString("number");
        if (number == null || number.trim().isEmpty()) {
            call.reject("A phone number is required");
            return;
        }
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            call.reject("CALL_PHONE permission not granted");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception e) {
            call.reject("Could not place call: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------------
    // Recording
    // ---------------------------------------------------------------------

    @PluginMethod
    public void startRecording(PluginCall call) {
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            call.reject("RECORD_AUDIO permission not granted");
            return;
        }
        try {
            // Start the microphone foreground service FIRST so mic access is
            // retained once the app backgrounds when the dialer opens.
            RecordingService.start(getContext());
            File file = recorderManager.start();
            JSObject ret = new JSObject();
            ret.put("path", file.getAbsolutePath());
            ret.put("startedAt", recorderManager.getStartedAtMs());
            call.resolve(ret);
        } catch (Exception e) {
            RecordingService.stop(getContext());
            call.reject("startRecording failed: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stopRecording(PluginCall call) {
        try {
            File file = recorderManager.stop();
            RecordingService.stop(getContext());
            if (file == null || !file.exists()) {
                call.reject("No active recording to stop");
                return;
            }
            call.resolve(describeRecording(file));
        } catch (Exception e) {
            RecordingService.stop(getContext());
            call.reject("stopRecording failed: " + e.getMessage());
        }
    }

    @PluginMethod
    public void listRecordings(PluginCall call) {
        File dir = recorderManager.getRecordingsDir();
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".m4a"));
        List<File> list = new ArrayList<>();
        if (files != null) {
            list.addAll(Arrays.asList(files));
        }
        // Newest first.
        list.sort(Comparator.comparingLong(File::lastModified).reversed());

        JSArray recordings = new JSArray();
        for (File f : list) {
            recordings.put(describeRecording(f));
        }
        JSObject ret = new JSObject();
        ret.put("recordings", recordings);
        call.resolve(ret);
    }

    // ---------------------------------------------------------------------
    // Playback
    // ---------------------------------------------------------------------

    @PluginMethod
    public void play(PluginCall call) {
        String path = call.getString("path");
        if (path == null) {
            call.reject("path is required");
            return;
        }
        File file = new File(path);
        if (!file.exists()) {
            call.reject("File not found: " + path);
            return;
        }
        try {
            playerManager.play(path, () -> {
                JSObject data = new JSObject();
                data.put("path", path);
                notifyListeners("playbackComplete", data);
            });
            JSObject ret = new JSObject();
            ret.put("playing", true);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Playback failed: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stopPlayback(PluginCall call) {
        playerManager.stop();
        JSObject ret = new JSObject();
        ret.put("playing", false);
        call.resolve(ret);
    }

    @PluginMethod
    public void deleteRecording(PluginCall call) {
        String path = call.getString("path");
        if (path == null) {
            call.reject("path is required");
            return;
        }
        File file = new File(path);
        boolean deleted = file.exists() && file.delete();
        JSObject ret = new JSObject();
        ret.put("deleted", deleted);
        call.resolve(ret);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private JSObject describeRecording(File file) {
        JSObject obj = new JSObject();
        obj.put("path", file.getAbsolutePath());
        obj.put("name", file.getName());
        obj.put("size", file.length());
        obj.put("date", file.lastModified());
        obj.put("duration", readDurationSeconds(file));
        return obj;
    }

    /** Reads clip duration (in seconds) via {@link MediaMetadataRetriever}. */
    private long readDurationSeconds(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (ms != null) {
                return Math.round(Long.parseLong(ms) / 1000.0);
            }
        } catch (Exception ignored) {
            // corrupt or unreadable file -> unknown duration
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
        return 0;
    }

    @Override
    protected void handleOnDestroy() {
        super.handleOnDestroy();
        if (recorderManager != null && recorderManager.isRecording()) {
            recorderManager.stop();
        }
        if (playerManager != null) {
            playerManager.stop();
        }
    }
}
