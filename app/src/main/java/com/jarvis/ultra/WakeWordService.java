package com.jarvis.ultra;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class WakeWordService extends Service {
    public static final String ACTION_STOP = "com.jarvis.ultra.WAKE_STOP";
    private static final String CHANNEL = "jarvis_wake_word";
    private static final int NOTIFICATION_ID = 7401;
    private static final String MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip";
    private static final long MAX_MODEL_ARCHIVE_BYTES = 100L * 1024L * 1024L;
    private static final long MAX_MODEL_EXTRACTED_BYTES = 250L * 1024L * 1024L;
    private static final int MAX_MODEL_ARCHIVE_ENTRIES = 30000;
    private volatile boolean running = false;
    private volatile boolean wakeTriggered = false;
    private AudioRecord recorder;
    private Model model;
    private Recognizer recognizer;
    private Thread worker;

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopListening();
            stopSelf();
            return START_NOT_STICKY;
        }
        startForegroundSafely();
        getSharedPreferences("jarvis_local", MODE_PRIVATE).edit().putBoolean("wake_enabled", true).apply();
        if (!running) {
            running = true;
            worker = new Thread(this::loadModelAndListen, "JarvisWakeWord");
            worker.start();
        }
        return START_NOT_STICKY;
    }

    private void startForegroundSafely() {
        Notification n = buildNotification("JARVIS Wake Word सक्रिय करने की तैयारी…");
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, n);
        }
    }

    private Notification buildNotification(String message) {
        Intent stop = new Intent(this, WakeWordService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 7402, stop,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPending = PendingIntent.getActivity(this, 7403, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS — Wake Word")
            .setContentText(message)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Listening बंद करें", stopPending)
            .build();
    }

    private void updateNotification(String message) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification(message));
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "JARVIS Wake Word",
                NotificationManager.IMPORTANCE_LOW);
            c.setDescription("जब JARVIS Wake Word सुन रहा हो तब स्थायी सूचना");
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
    }

    private void loadModelAndListen() {
        try {
            File modelDir = ensureModel();
            if (!running) return;
            model = new Model(modelDir.getAbsolutePath());
            recognizer = new Recognizer(model, 16000.0f);
            listenLoop();
        } catch (Exception e) {
            Log.e("JARVIS_WAKE", "Wake word startup failed", e);
            updateNotification("मॉडल/माइक्रोफोन शुरू नहीं हुआ — JARVIS खोलें");
            stopListening();
            stopSelf();
        }
    }

    private File ensureModel() throws Exception {
        File base = new File(getFilesDir(), "vosk-hi-small");
        File marker = new File(base, "conf/model.conf");
        if (marker.exists()) return base;
        updateNotification("पहली बार हिंदी Offline Model डाउनलोड हो रहा है…");
        File zip = new File(getFilesDir(), "vosk-hi-small.zip.part");
        HttpURLConnection c = (HttpURLConnection) new URL(MODEL_URL).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "JARVIS-ULTRA-AI/1.2");
        try {
            int responseCode = c.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("Hindi model download failed: HTTP " + responseCode);
            }
            long declaredLength = c.getContentLengthLong();
            if (declaredLength > MAX_MODEL_ARCHIVE_BYTES) {
                throw new SecurityException("Hindi model archive exceeds the allowed download size");
            }
            try (InputStream in = new BufferedInputStream(c.getInputStream());
                 FileOutputStream out = new FileOutputStream(zip)) {
                byte[] buf = new byte[16384];
                int n;
                long downloaded = 0;
                while ((n = in.read(buf)) != -1) {
                    if (!running) throw new InterruptedException("stopped");
                    downloaded += n;
                    if (downloaded > MAX_MODEL_ARCHIVE_BYTES) {
                        throw new SecurityException("Hindi model archive exceeds the allowed download size");
                    }
                    out.write(buf, 0, n);
                }
            }
        } finally {
            c.disconnect();
        }
        File temp = new File(getFilesDir(), "vosk-hi-extract");
        deleteTree(temp);
        temp.mkdirs();
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new java.io.FileInputStream(zip)))) {
            ZipEntry entry;
            byte[] buf = new byte[16384];
            String root = temp.getCanonicalPath() + File.separator;
            long extractedBytes = 0;
            int entryCount = 0;
            while ((entry = zin.getNextEntry()) != null) {
                if (++entryCount > MAX_MODEL_ARCHIVE_ENTRIES) {
                    throw new SecurityException("Hindi model archive contains too many files");
                }
                File outFile = new File(temp, entry.getName());
                if (!outFile.getCanonicalPath().startsWith(root)) throw new SecurityException("Invalid model archive path");
                if (entry.isDirectory()) outFile.mkdirs();
                else {
                    File parent = outFile.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (FileOutputStream out = new FileOutputStream(outFile)) {
                        int n;
                        while ((n = zin.read(buf)) != -1) {
                            extractedBytes += n;
                            if (extractedBytes > MAX_MODEL_EXTRACTED_BYTES) {
                                throw new SecurityException("Hindi model archive expands beyond the allowed size");
                            }
                            out.write(buf, 0, n);
                        }
                    }
                }
                zin.closeEntry();
            }
        }
        File extracted = new File(temp, "vosk-model-small-hi-0.22");
        if (!new File(extracted, "conf/model.conf").exists()) {
            File[] children = temp.listFiles();
            if (children != null) for (File child : children)
                if (child.isDirectory() && new File(child, "conf/model.conf").exists()) extracted = child;
        }
        if (!new File(extracted, "conf/model.conf").exists()) throw new IllegalStateException("Hindi model archive incomplete");
        deleteTree(base);
        if (!extracted.renameTo(base)) throw new IllegalStateException("Could not install Hindi model");
        deleteTree(temp);
        zip.delete();
        return base;
    }

    private void listenLoop() throws Exception {
        int min = AudioRecord.getMinBufferSize(16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufferSize = Math.max(min, 8192);
        recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
            16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("Microphone unavailable");
        recorder.startRecording();
        updateNotification("Offline सुन रहा हूँ — “JARVIS” या “जार्विस” बोलें");
        short[] buffer = new short[4096];
        while (running) {
            int n = recorder.read(buffer, 0, buffer.length);
            if (n <= 0) continue;
            if (recognizer.acceptWaveForm(buffer, n)) {
                String text = new JSONObject(recognizer.getResult()).optString("text", "");
                if (isWakeWord(text)) {
                    triggerWake();
                    return;
                }
            } else {
                String partial = new JSONObject(recognizer.getPartialResult()).optString("partial", "");
                if (isWakeWord(partial)) {
                    triggerWake();
                    return;
                }
            }
        }
    }

    private boolean isWakeWord(String text) {
        String s = text == null ? "" : text.toLowerCase(Locale.ROOT)
            .replace(" ", "").replace("-", "");
        return s.contains("jarvis") || s.contains("जार्विस") || s.contains("जार्विस्");
    }

    private void triggerWake() {
        wakeTriggered = true;
        getSharedPreferences("jarvis_local", MODE_PRIVATE).edit().putBoolean("wake_enabled", true).apply();
        running = false;
        releaseAudio();
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("jarvis_wake_detected", true);
        startActivity(i);
        stopSelf();
    }

    private void releaseAudio() {
        try { if (recorder != null) { if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop(); recorder.release(); } }
        catch (Exception ignored) {}
        recorder = null;
    }

    private void stopListening() {
        running = false;
        if (!wakeTriggered) getSharedPreferences("jarvis_local", MODE_PRIVATE).edit().putBoolean("wake_enabled", false).apply();
        releaseAudio();
        try { if (recognizer != null) recognizer.close(); } catch (Exception ignored) {}
        try { if (model != null) model.close(); } catch (Exception ignored) {}
        recognizer = null;
        model = null;
    }

    private void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }

    @Override public void onDestroy() {
        stopListening();
        try { if (worker != null) worker.interrupt(); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
