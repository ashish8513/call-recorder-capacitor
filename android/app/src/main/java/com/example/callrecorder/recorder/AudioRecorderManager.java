package com.example.callrecorder.recorder;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Owns a single {@link MediaRecorder} instance and the app-private folder where
 * recordings are stored.
 *
 * <p>Audio source note: we use {@link MediaRecorder.AudioSource#MIC}. Android 10+
 * blocks third-party apps from the true call-audio sources (VOICE_CALL /
 * VOICE_DOWNLINK / VOICE_UPLINK) — those require the privileged, system-only
 * permission CAPTURE_AUDIO_OUTPUT. MIC is the closest publicly-available source:
 * it captures the local speaker clearly and the remote party via the loudspeaker
 * when the call is on speakerphone. See README for the full explanation.
 */
public class AudioRecorderManager {

    private static final String DIR_NAME = "recordings";

    private final Context context;
    private MediaRecorder recorder;
    private File currentFile;
    private long startedAtMs;

    public AudioRecorderManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean isRecording() {
        return recorder != null;
    }

    /** Absolute path of the private recordings directory (created if needed). */
    public File getRecordingsDir() {
        File dir = new File(context.getFilesDir(), DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    /**
     * Starts a new recording. Throws if one is already in progress.
     *
     * @return the file being written to.
     */
    public synchronized File start() throws IOException {
        if (recorder != null) {
            throw new IllegalStateException("A recording is already in progress");
        }

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        currentFile = new File(getRecordingsDir(), "CALL_" + stamp + ".m4a");

        recorder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                ? new MediaRecorder(context)
                : createLegacyRecorder();

        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioEncodingBitRate(128000);
        recorder.setAudioSamplingRate(44100);
        recorder.setOutputFile(currentFile.getAbsolutePath());

        try {
            recorder.prepare();
            recorder.start();
        } catch (IOException | IllegalStateException e) {
            safeReleaseRecorder();
            //noinspection ResultOfMethodCallIgnored
            currentFile.delete();
            currentFile = null;
            throw new IOException("Failed to start recorder: " + e.getMessage(), e);
        }

        startedAtMs = System.currentTimeMillis();
        return currentFile;
    }

    @SuppressWarnings("deprecation")
    private MediaRecorder createLegacyRecorder() {
        return new MediaRecorder();
    }

    /**
     * Stops the current recording and releases the recorder.
     *
     * @return the finished file, or {@code null} if nothing was recording.
     */
    public synchronized File stop() {
        if (recorder == null) {
            return null;
        }
        File finished = currentFile;
        try {
            recorder.stop();
        } catch (RuntimeException stopFailed) {
            // stop() throws if it's called too soon (no valid data captured).
            if (finished != null && finished.exists()) {
                //noinspection ResultOfMethodCallIgnored
                finished.delete();
            }
            finished = null;
        } finally {
            safeReleaseRecorder();
            currentFile = null;
        }
        return finished;
    }

    public long getStartedAtMs() {
        return startedAtMs;
    }

    private void safeReleaseRecorder() {
        if (recorder != null) {
            try {
                recorder.reset();
                recorder.release();
            } catch (Exception ignored) {
                // best-effort cleanup
            }
            recorder = null;
        }
    }
}
