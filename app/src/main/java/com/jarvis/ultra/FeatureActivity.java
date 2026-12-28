package com.jarvis.ultra;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.security.keystore.KeyProperties;
import android.security.keystore.KeyGenParameterSpec;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class FeatureActivity extends Activity {
    private static final int PICK_DOCUMENT = 81;
    private static final int PICK_IMAGE = 82;
    private static final int PICK_VIDEO = 83;
    private static final String API_KEY_ALIAS = "JARVIS_Backend_Api_Key";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private EditText query, goal, reminder, reminderDue, memory, imageQuestion, videoQuestion;
    private TextView status;
    private String pendingType = "document";
    private long reminderDueAtMillis = 0L;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 91;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        requestNotificationPermissionIfNeeded();
        buildUi();
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radiusDp, int stroke) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        if (stroke != Color.TRANSPARENT) d.setStroke((int)getResources().getDisplayMetrics().density, stroke);
        return d;
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextColor(Color.WHITE); t.setTextSize(size);
        t.setPadding(14, 12, 14, 12);
        t.setBackground(rounded(Color.rgb(15, 29, 47), 15, Color.rgb(30, 66, 92)));
        return t;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.rgb(139, 160, 181));
        e.setTextSize(14); e.setPadding(14, 10, 14, 10);
        e.setBackground(rounded(Color.rgb(11, 22, 37), 14, Color.rgb(42, 86, 112)));
        return e;
    }

    private Button button(String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title); b.setTextColor(Color.WHITE); b.setTextSize(13);
        b.setAllCaps(false); b.setPadding(12, 8, 12, 8);
        b.setBackground(rounded(Color.rgb(14, 91, 126), 15, Color.rgb(54, 166, 205)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this); content.setOrientation(1);
        content.setPadding(16, 16, 16, 24); content.setBackgroundColor(Color.rgb(7,13,25));
        scroll.addView(content);
        TextView title = text("JARVIS  //  ADVANCED TOOLS", 22);
        title.setGravity(Gravity.CENTER); title.setTextColor(Color.rgb(112, 222, 255));
        content.addView(title);
        content.addView(text("आपके स्मार्ट असिस्टेंट के सभी टूल्स एक जगह। कुछ टूल्स के लिए Server URL और Device Token चाहिए।", 13));

        content.addView(text("🛡 सुरक्षा केंद्र", 18));
        content.addView(text("फोन और JARVIS की अनुमति/सुरक्षा स्थिति देखें।", 12));
        content.addView(button("Security Center खोलें", () -> startActivity(new Intent(this, SecurityCenterActivity.class))));

        content.addView(text("🌐 वेब खोज (Instant Answer)", 18));
        query = field("क्या खोजना है?");
        content.addView(query);
        content.addView(button("खोजें", () -> postText("/api/search", "query", query.getText().toString())));

        content.addView(text("🧠 सुरक्षित Agent योजना (ड्राफ्ट)", 18));
        goal = field("अपना लक्ष्य लिखें...");
        content.addView(goal);
        content.addView(button("योजना बनाएँ", () -> postText("/api/agents/plan", "goal", goal.getText().toString())));

        content.addView(text("⏰ फोन Reminder और Notification", 18));
        reminder = field("रिमाइंडर का नाम / काम");
        reminderDue = field("तारीख और समय चुनने के लिए दबाएँ");
        reminderDue.setFocusable(false);
        reminderDue.setClickable(true);
        reminderDue.setOnClickListener(v -> showReminderDateTimePicker());
        content.addView(reminder);
        content.addView(reminderDue);
        content.addView(button("रिमाइंडर सेव करें", () -> saveReminder()));
        content.addView(text("रिमाइंडर इस फोन पर स्थानीय रूप से शेड्यूल होगा। Notification अनुमति चालू रखें।", 12));

        content.addView(text("💾 Server Memory (Free Render पर अस्थायी)", 18));
        memory = field("JARVIS को क्या याद रखना है?");
        content.addView(memory);
        content.addView(button("याद रखें", () -> saveMemory()));

        content.addView(text("📄 दस्तावेज़ से टेक्स्ट निकालें", 18));
        content.addView(button("PDF / Word / Excel / TXT चुनें", () -> pick(PICK_DOCUMENT, "document")));
        content.addView(text("🖼 Real Image AI Analysis (JPEG / PNG / WebP, max 12 MB)", 18));
        imageQuestion = field("फोटो के बारे में क्या जानना है? (खाली छोड़ें तो पूरा विश्लेषण)");
        content.addView(imageQuestion);
        content.addView(button("फोटो का AI विश्लेषण करें", () -> pick(PICK_IMAGE, "image")));
        content.addView(text("🎬 Real Video AI Analysis (MP4 / MOV / WebM, max 20 MB)", 18));
        videoQuestion = field("वीडियो में क्या जानना है? (खाली छोड़ें तो पूरा विश्लेषण)");
        content.addView(videoQuestion);
        content.addView(button("वीडियो का AI विश्लेषण करें", () -> pick(PICK_VIDEO, "video")));

        status = text("तैयार। कोई paid AI सेवा अपने-आप चालू नहीं होगी।", 14);
        status.setBackground(rounded(Color.rgb(13, 48, 69), 16, Color.rgb(39, 125, 157)));
        content.addView(status);
        content.addView(button("वापस चैट पर जाएँ", () -> finish()));
        setContentView(scroll);
    }

    private void pick(int request, String type) {
        pendingType = type;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(type.equals("image") ? "image/*" : type.equals("video") ? "video/*" : "*/*");
        if (type.equals("document")) {
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "text/plain",
                "text/markdown"
            });
        }
        startActivityForResult(i, request);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String endpoint = request == PICK_IMAGE ? "/api/vision/analyze"
            : request == PICK_VIDEO ? "/api/video/inspect" : "/api/documents/inspect";
        upload(endpoint, uri, request == PICK_IMAGE ? "image" : request == PICK_VIDEO ? "video" : "document", request == PICK_IMAGE && imageQuestion != null ? imageQuestion.getText().toString().trim() : request == PICK_VIDEO && videoQuestion != null ? videoQuestion.getText().toString().trim() : "");
    }

    private void setStatus(String value) {
        runOnUiThread(() -> status.setText(value));
    }

    private String serverUrl() {
        return getSharedPreferences("jarvis_local", MODE_PRIVATE)
            .getString("backend_url", "").trim().replaceAll("/+$", "");
    }

    private String storedApiKey() {
        try {
            String encoded = getSharedPreferences("jarvis_local", MODE_PRIVATE)
                .getString("backend_api_key_enc", "");
            if (encoded.isEmpty()) return "";
            byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
            int ivLength = packed[0] & 0xff;
            if (ivLength <= 0 || packed.length <= 1 + ivLength) return "";
            byte[] iv = java.util.Arrays.copyOfRange(packed, 1, 1 + ivLength);
            byte[] encrypted = java.util.Arrays.copyOfRange(packed, 1 + ivLength, packed.length);
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
            SecretKey key = (SecretKey) ks.getKey(API_KEY_ALIAS, null);
            if (key == null) return "";
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }

    private void postText(String path, String key, String value) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) { setStatus("पहले जानकारी लिखें।"); return; }
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject(); body.put(key, v);
                String result = request(path, body);
                setStatus(pretty(result));
            } catch (Exception e) { setStatus("कनेक्शन/अनुरोध त्रुटि: " + e.getClass().getSimpleName()); }
        });
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    private void showReminderDateTimePicker() {
        Calendar now = Calendar.getInstance();
        DatePickerDialog datePicker = new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar selected = Calendar.getInstance();
            selected.set(Calendar.YEAR, year);
            selected.set(Calendar.MONTH, month);
            selected.set(Calendar.DAY_OF_MONTH, day);
            TimePickerDialog timePicker = new TimePickerDialog(this, (timeView, hour, minute) -> {
                selected.set(Calendar.HOUR_OF_DAY, hour);
                selected.set(Calendar.MINUTE, minute);
                selected.set(Calendar.SECOND, 0);
                selected.set(Calendar.MILLISECOND, 0);
                long chosen = selected.getTimeInMillis();
                if (chosen <= System.currentTimeMillis()) {
                    setStatus("कृपया भविष्य की तारीख और समय चुनें।");
                    return;
                }
                reminderDueAtMillis = chosen;
                reminderDue.setText(new SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault())
                    .format(selected.getTime()));
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false);
            timePicker.show();
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        datePicker.getDatePicker().setMinDate(System.currentTimeMillis());
        datePicker.show();
    }

    private void saveReminder() {
        String value = reminder.getText().toString().trim();
        long dueAt = reminderDueAtMillis;
        if (value.isEmpty() || dueAt <= System.currentTimeMillis()) {
            setStatus("रिमाइंडर का नाम लिखें और भविष्य की तारीख/समय चुनें।");
            return;
        }
        try {
            int reminderId = ReminderScheduler.schedule(this, value, dueAt);
            setStatus("रिमाइंडर फोन में सेव और शेड्यूल हो गया। समय पर JARVIS Notification आएगी। ID: " + reminderId);
            reminder.setText("");
            reminderDue.setText("");
            reminderDueAtMillis = 0L;
        } catch (Exception e) {
            setStatus("फोन पर Reminder शेड्यूल नहीं हुआ: " + e.getClass().getSimpleName());
            return;
        }

        // Optional server copy; local notification does not depend on Render availability.
        if (!serverUrl().isEmpty() && !storedApiKey().isEmpty()) {
            executor.execute(() -> {
                try {
                    JSONObject body = new JSONObject();
                    body.put("title", value);
                    body.put("due_at", Instant.ofEpochMilli(dueAt).toString());
                    request("/api/reminders", body);
                    setStatus("फोन Reminder शेड्यूल है और Backend पर भी कॉपी सेव हुई।");
                } catch (Exception e) {
                    setStatus("फोन Reminder शेड्यूल है। Backend sync अभी नहीं हुआ; फोन का Reminder चलता रहेगा।");
                }
            });
        }
    }

    private void saveMemory() {
        String value = memory.getText().toString().trim();
        if (value.isEmpty()) { setStatus("पहले याद रखने वाली बात लिखें।"); return; }
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("text", value); body.put("category", "general");
                setStatus(pretty(request("/api/memory", body)));
            } catch (Exception e) { setStatus("Memory सेव नहीं हुई: " + e.getClass().getSimpleName()); }
        });
    }

    private String request(String path, JSONObject body) throws Exception {
        String base = serverUrl(), key = storedApiKey();
        if (base.isEmpty() || key.isEmpty()) throw new IllegalStateException("Server URL/Device Token missing");
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod("POST"); c.setConnectTimeout(10000); c.setReadTimeout(45000);
        c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("X-Jarvis-Key", key);
        try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        return readResponse(c);
    }

    private String readResponse(HttpURLConnection c) throws Exception {
        int code = c.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (stream != null) try (InputStream in = stream) {
            byte[] buffer = new byte[4096]; int n;
            while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
        }
        c.disconnect();
        String result = bytes.toString("UTF-8");
        if (code < 200 || code >= 300) throw new IOException("HTTP " + code + ": " + result);
        return result;
    }

    private String pretty(String raw) {
        try {
            JSONObject o = new JSONObject(raw);
            StringBuilder b = new StringBuilder();
            if (o.has("reply")) b.append(o.optString("reply"));
            if (o.has("analysis")) b.append(o.optString("analysis"));
            if (o.has("abstract")) b.append(o.optString("abstract"));
            if (o.has("source")) b.append("\nस्रोत: ").append(o.optString("source"));
            if (o.has("url")) b.append("\n").append(o.optString("url"));
            if (o.has("extracted_text")) {
                String extracted = o.optString("extracted_text");
                b.append("\nनिकाला गया टेक्स्ट:\n").append(extracted.substring(0, Math.min(7000, extracted.length())));
            }
            if (o.has("status")) b.append("\nस्थिति: ").append(o.optString("status"));
            if (o.has("message")) b.append("\n").append(o.optString("message"));
            if (o.has("plan")) b.append("\nयोजना: ").append(o.optJSONArray("plan"));
            if (o.has("saved")) b.append("\nसफलतापूर्वक सेव हुआ।");
            if (o.has("note")) b.append("\n").append(o.optString("note"));
            if (o.has("reminder")) b.append("\nस्थिति: ").append(o.optJSONObject("reminder").optString("status"));
            if (b.length() == 0) b.append(o.toString(2));
            return b.toString();
        } catch (Exception e) { return raw; }
    }

    private String fileName(Uri uri) {
        String name = "upload.bin";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) name = c.getString(index);
            }
        } catch (Exception ignored) {}
        return name == null ? "upload.bin" : name.replaceAll("[\\r\\n\\\"\\\\]", "_");
    }

    private void upload(String path, Uri uri, String kind, String prompt) {
        setStatus("फाइल सुरक्षित तरीके से Backend पर भेजी जा रही है…");
        executor.execute(() -> {
            String boundary = "----JARVIS" + System.currentTimeMillis();
            HttpURLConnection c = null;
            try {
                String base = serverUrl(), key = storedApiKey();
                if (base.isEmpty() || key.isEmpty()) throw new IllegalStateException("Server URL/Device Token missing");
                c = (HttpURLConnection) new URL(base + path).openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(15000); c.setReadTimeout(kind.equals("video") ? 180000 : 90000);
                c.setDoOutput(true); c.setRequestProperty("X-Jarvis-Key", key);
                c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
                try (OutputStream out = c.getOutputStream(); InputStream in = getContentResolver().openInputStream(uri)) {
                    if ((kind.equals("image") || kind.equals("video")) && !prompt.isEmpty()) {
                        String promptPart = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"prompt\"\r\n\r\n" + prompt + "\r\n";
                        out.write(promptPart.getBytes(StandardCharsets.UTF_8));
                    }
                    if (in == null) throw new IOException("फाइल नहीं खुली");
                    String header = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName(uri) + "\"\r\nContent-Type: application/octet-stream\r\n\r\n";
                    out.write(header.getBytes(StandardCharsets.UTF_8));
                    byte[] buffer = new byte[8192]; int n; long total = 0;
                    while ((n = in.read(buffer)) != -1) {
                        total += n;
                        long max = kind.equals("document") ? 15L*1024*1024 : kind.equals("image") ? 12L*1024*1024 : 20L*1024*1024;
                        if (total > max) throw new IOException("फाइल निर्धारित आकार सीमा से बड़ी है।");
                        out.write(buffer, 0, n);
                    }
                    out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                }
                String result = readResponse(c); c = null;
                setStatus(pretty(result));
            } catch (Exception e) { setStatus("फाइल प्रोसेस नहीं हुई: " + e.getMessage()); }
            finally { if (c != null) c.disconnect(); }
        });
    }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
