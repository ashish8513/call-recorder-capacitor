package com.example.callrecorder.recorder;

import android.media.AudioAttributes;
import android.media.MediaPlayer;

import java.io.IOException;

/**
 * Thin wrapper around a single {@link MediaPlayer} used to play back recordings
 * that live in the app-private folder (which the WebView cannot read directly).
 */
public class AudioPlayerManager {

    public interface CompletionCallback {
        void onComplete();
    }

    private MediaPlayer player;

    public synchronized void play(String path, CompletionCallback onComplete) throws IOException {
        stop();

        player = new MediaPlayer();
        player.setAudioAttributes(
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
        player.setDataSource(path);
        player.setOnCompletionListener(mp -> {
            stop();
            if (onComplete != null) {
                onComplete.onComplete();
            }
        });
        player.prepare();
        player.start();
    }

    public synchronized void stop() {
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (IllegalStateException ignored) {
                // player already in an invalid state
            }
            player.release();
            player = null;
        }
    }

    public synchronized boolean isPlaying() {
        try {
            return player != null && player.isPlaying();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
