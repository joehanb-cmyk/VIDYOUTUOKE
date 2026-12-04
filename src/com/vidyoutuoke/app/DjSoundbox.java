package com.vidyoutuoke.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public final class DjSoundbox {

    private static final String TAG = "VIDYOUTUOKE-DJ";
    private static final long MAX_FILE_SIZE = 2L * 1024L * 1024L;

    private static final String[][] SOUNDS = {
        {"applause", "applause.wav"},
        {"chant", "chant.mp3"},
        {"aw-yeah", "aw-yeah.wav"},
        {"airhorn", "airhorn.wav"},
        {"reaction", "reaction.wav"},
        {"dj-scratch", "dj-scratch.wav"}
    };

    private final Context context;
    private final SoundPool soundPool;
    private final File soundDirectory;

    private final Map<String, Integer> samples = new HashMap<>();
    private final Map<Integer, String> sampleNames = new HashMap<>();
    private final Map<String, Boolean> ready = new HashMap<>();

    private volatile boolean released = false;

    public DjSoundbox(Context context) {
        this.context = context.getApplicationContext();

        soundDirectory = new File(this.context.getCacheDir(), "dj_sounds");
        if (!soundDirectory.exists()) soundDirectory.mkdirs();

        AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

        soundPool = new SoundPool.Builder()
            .setMaxStreams(1)
            .setAudioAttributes(attributes)
            .build();

        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            synchronized (DjSoundbox.this) {
                String name = sampleNames.get(sampleId);
                if (name == null || released) return;

                ready.put(name, status == 0);

                if (status == 0) {
                    android.util.Log.i(TAG, "Ready: " + name);
                } else {
                    android.util.Log.e(TAG, "Load failed: " + name
                        + ", status=" + status);
                }
            }
        });

        Thread loader = new Thread(
            this::loadSounds, "VIDYOUTUOKE-DJ-Loader"
        );
        loader.setDaemon(true);
        loader.start();
    }

    private void loadSounds() {
        for (String[] sound : SOUNDS) {
            if (released) return;

            String name = sound[0];
            String assetName = sound[1];
            File destination = new File(soundDirectory, assetName);

            try {
                if (!destination.exists() || destination.length() == 0) {
                    copyAsset(assetName, destination);
                }

                if (released || !destination.exists()
                    || destination.length() == 0) continue;

                synchronized (this) {
                    if (released) return;

                    ready.put(name, false);

                    int sampleId = soundPool.load(
                        destination.getAbsolutePath(), 1
                    );

                    if (sampleId != 0) {
                        samples.put(name, sampleId);
                        sampleNames.put(sampleId, name);
                    } else {
                        ready.remove(name);
                        android.util.Log.e(TAG, "Could not queue: " + name);
                    }
                }
            } catch (Exception e) {
                android.util.Log.e(TAG, "Unavailable: " + name, e);
            }
        }
    }

    private void copyAsset(String assetName, File destination)
        throws Exception {

        File temporary = new File(destination.getAbsolutePath() + ".tmp");

        try (InputStream input = context.getAssets().open(
                 "dj-sounds/" + assetName);
             FileOutputStream output = new FileOutputStream(temporary)) {

            byte[] buffer = new byte[8192];
            int count;
            long total = 0;

            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_FILE_SIZE) {
                    throw new Exception("Asset exceeds 2 MB: " + assetName);
                }
                output.write(buffer, 0, count);
            }
            output.flush();
        } catch (Exception e) {
            temporary.delete();
            throw e;
        }

        if (!temporary.exists() || temporary.length() == 0
            || !temporary.renameTo(destination)) {
            temporary.delete();
            throw new Exception("Could not copy asset: " + assetName);
        }
    }

    public synchronized boolean play(String soundId, float volume) {
        if (released || !Boolean.TRUE.equals(ready.get(soundId))) {
            return false;
        }

        Integer sampleId = samples.get(soundId);
        if (sampleId == null) return false;

        float safeVolume = Math.max(0.0f, Math.min(1.0f, volume));

        return soundPool.play(
            sampleId, safeVolume, safeVolume, 1, 0, 1.0f
        ) != 0;
    }

    public synchronized boolean isReady(String soundId) {
        return !released && Boolean.TRUE.equals(ready.get(soundId));
    }

    public synchronized void release() {
        if (released) return;

        released = true;
        ready.clear();
        samples.clear();
        sampleNames.clear();
        soundPool.release();
    }
}
