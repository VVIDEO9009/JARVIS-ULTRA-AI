package com.jarvis.ultra;

import android.app.Activity;
import android.os.Bundle;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.ViewGroup;
import org.json.JSONObject;
import java.util.*;
import java.text.SimpleDateFormat;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class MainActivity extends Activity {
    private LinearLayout feed;
    private EditText input;
    private TextToSpeech tts;
    private static final int SPEECH_REQUEST = 71;
    private android.content.SharedPreferences prefs;
    private Button wakeButton;
    private static final int WAKE_PERMISSION_REQUEST = 72;
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();

    private static final int APP_LOCK_REQUEST = 73;
    private boolean appLockInProgress = false;
    private boolean hasAuthenticatedForSession = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("jarvis_local", MODE_PRIVATE);
        if (prefs.getBoolean("app_lock_enabled", false)) {
            launchAppLock();
            return;
        }
        initializeMainUi();
    }

    private void initializeMainUi() {
        tts = new TextToSpeech(this, status -> {});
        buildUi();
        addMessage("JARVIS", "नमस्ते! मैं JARVIS ULTRA AI हूँ। अभी Free-First मोड में चल रहा हूँ। सर्वर जोड़ने के लिए ‘सर्वर’ बटन दबाएँ।");
        String old = getSecureValue("history");
        if (!old.isEmpty()) addMessage("SYSTEM", "स्थानीय चैट इतिहास उपलब्ध है।");
        Intent launchIntent = getIntent();
        boolean launchedByWakeWord = launchIntent != null
            && launchIntent.getBooleanExtra("jarvis_wake_detected", false);
        handleWakeIntent(launchIntent);
        if (!launchedByWakeWord && prefs.getBoolean("wake_enabled", false)) {
            startWakeWordService();
        }
    }

    private int navy() { return Color.rgb(7, 13, 25); }
    private int panel() { return Color.rgb(15, 27, 45); }
    private android.graphics.drawable.GradientDrawable shape(int color, int radiusDp, int strokeColor) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        if (strokeColor != Color.TRANSPARENT) d.setStroke((int)(1 * getResources().getDisplayMetrics().density), strokeColor);
        return d;
    }

    private TextView label(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(size);
        t.setPadding(14, 11, 14, 11);
        return t;
    }

    private Button uiButton(String title, int background, Runnable action) {
        Button b = new Button(this);
        b.setText(title); b.setTextColor(Color.WHITE); b.setTextSize(12);
        b.setAllCaps(false); b.setPadding(10, 7, 10, 7);
        b.setBackground(shape(background, 16, Color.rgb(38, 72, 105)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(16, 14, 16, 12);
        page.setBackgroundColor(navy());

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("JARVIS", 25);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(Color.rgb(110, 220, 255));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button server = uiButton("☷  Server", Color.rgb(20, 49, 72), () -> configureServer());
        header.addView(server);
        page.addView(header);

        TextView sub = label("ULTRA AI  •  YOUR PERSONAL ASSISTANT", 10);
        sub.setTextColor(Color.rgb(139, 166, 190));
        sub.setPadding(15, 0, 15, 8);
        page.addView(sub);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(12, 12, 12, 14);
        hero.setBackground(shape(Color.rgb(10, 24, 41), 24, Color.rgb(22, 73, 105)));
        TextView orb = new TextView(this);
        orb.setText("J");
        orb.setTextColor(Color.rgb(195, 246, 255));
        orb.setTextSize(52);
        orb.setTypeface(null, android.graphics.Typeface.BOLD);
        orb.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable orbBg = new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(16, 104, 145), Color.rgb(10, 34, 66), Color.rgb(6, 18, 35)});
        orbBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        orbBg.setStroke((int)(2 * getResources().getDisplayMetrics().density), Color.rgb(74, 204, 255));
        orb.setBackground(orbBg);
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(
            (int)(126 * getResources().getDisplayMetrics().density),
            (int)(126 * getResources().getDisplayMetrics().density));
        orbLp.bottomMargin = 8;
        hero.addView(orb, orbLp);
        TextView ready = label("READY TO ASSIST", 11);
        ready.setTextColor(Color.rgb(94, 221, 190));
        ready.setGravity(Gravity.CENTER);
        hero.addView(ready);
        TextView tagline = label("बोलिए या संदेश लिखिए — JARVIS तैयार है", 13);
        tagline.setTextColor(Color.rgb(185, 205, 224));
        tagline.setGravity(Gravity.CENTER);
        hero.addView(tagline);
        page.addView(hero);

        HorizontalScrollView shortcuts = new HorizontalScrollView(this);
        shortcuts.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, 10, 0, 10);
        Button voice = uiButton("🎙  बोलें", Color.rgb(13, 92, 128), () -> startVoice());
        Button memory = uiButton("🧠  यादें", panel(), () -> showSaved("notes"));
        Button tasks = uiButton("✓  काम", panel(), () -> showSaved("tasks"));
        Button tools = uiButton("⚡  सभी टूल्स", panel(), () -> startActivity(new Intent(this, FeatureActivity.class)));
        for (Button b : new Button[]{voice, memory, tasks, tools}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(0, 0, 8, 0);
            actions.addView(b, p);
        }
        shortcuts.addView(actions);
        page.addView(shortcuts);

        feed = new LinearLayout(this);
        feed.setOrientation(LinearLayout.VERTICAL);
        feed.setPadding(2, 4, 2, 4);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(feed);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        wakeButton = uiButton("◉  Wake Word: OFF", Color.rgb(27, 48, 69), () -> toggleWakeWord());
        page.addView(wakeButton, new LinearLayout.LayoutParams(-1, -2));
        updateWakeButton();

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(8, 5, 5, 5);
        row.setBackground(shape(Color.rgb(17, 31, 49), 20, Color.rgb(35, 77, 107)));
        input = new EditText(this);
        input.setSingleLine(false);
        input.setMaxLines(4);
        input.setTextSize(15);
        input.setHint("JARVIS को संदेश लिखें...");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(132, 155, 177));
        input.setPadding(12, 8, 12, 8);
        input.setBackgroundColor(Color.TRANSPARENT);
        Button send = uiButton("➤", Color.rgb(0, 132, 184), () -> sendMessage());
        row.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(send, new LinearLayout.LayoutParams((int)(58 * getResources().getDisplayMetrics().density), -2));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = 8;
        page.addView(row, rowLp);
        setContentView(page);
    }

    private void addMessage(String who, String msg) {
        TextView t = label(who + "\\n" + msg, 14);
        t.setAutoLinkMask(android.text.util.Linkify.WEB_URLS);
        t.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        boolean jarvis = who.equals("JARVIS");
        t.setBackground(shape(jarvis ? Color.rgb(13, 48, 69) : Color.rgb(24, 35, 51),
            18, jarvis ? Color.rgb(29, 112, 145) : Color.rgb(48, 65, 84)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 6, 0, 6);
        feed.addView(t, lp);
    }

    private void sendMessage() {
        String q = input.getText().toString().trim(); if (q.isEmpty()) return;
        input.setText(""); addMessage("YOU", q);
        if (PhoneAutomation.handle(this, q, answer -> showReply(answer, q))) return;
        if (isTrainStatusQuery(q)) { fetchTrainStatus(q); return; }
        if (isLocalCommand(q)) {
            String answer = respond(q);
            showReply(answer, q);
            return;
        }
        String baseUrl = prefs.getString("backend_url", "").trim();
        if (baseUrl.isEmpty()) {
            String answer = "अभी JARVIS सर्वर कनेक्ट नहीं है। ‘सर्वर’ बटन से अपना HTTPS backend URL जोड़ें। फिलहाल स्थानीय कमांड, नोट्स और टास्क उपलब्ध हैं।";
            showReply(answer, q);
            return;
        }
        addMessage("SYSTEM", "JARVIS सर्वर से संपर्क कर रहा है…");
        networkExecutor.execute(() -> {
            String answer;
            try {
                answer = sendChatToBackend(baseUrl, q);
            } catch (Exception e) {
                answer = "सर्वर से संपर्क नहीं हो पाया (" + e.getClass().getSimpleName() + ")। सर्वर URL और इंटरनेट कनेक्शन जाँचें।";
            }
            final String reply = answer;
            runOnUiThread(() -> showReply(reply, q));
        });
    }


    // Use WebView's real browser request context for Loko's permitted mobile-app API.
    // Never spoof a browser Origin/User-Agent from native Java networking.
    private boolean isTrainStatusQuery(String query) {
        String lower = query.toLowerCase(Locale.ROOT);
        boolean asksStatus = lower.contains("train") || lower.contains("ट्रेन")
            || lower.contains("running") || lower.contains("रनिंग")
            || lower.contains("स्टेटस") || lower.contains("स्थिति");
        if (!asksStatus) return false;
        return java.util.regex.Pattern.compile("(?<!\\d)\\d{5}(?!\\d)").matcher(query).find();
    }

    private void fetchTrainStatus(String query) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?<!\\d)\\d{5}(?!\\d)").matcher(query);
        if (!matcher.find()) return;
        String trainNumber = matcher.group();
        Calendar journeyDate = Calendar.getInstance();
        String lower = query.toLowerCase(Locale.ROOT);
        if (lower.contains("परसों")) journeyDate.add(Calendar.DAY_OF_YEAR, -2);
        else if (lower.contains("कल") || lower.contains("yesterday")) journeyDate.add(Calendar.DAY_OF_YEAR, -1);
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(journeyDate.getTime());
        addMessage("SYSTEM", "ट्रेन " + trainNumber + " का ताज़ा रनिंग स्टेटस प्राप्त किया जा रहा है…");

        WebView webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.setWebViewClient(new WebViewClient());
        addContentView(webView, new ViewGroup.LayoutParams(1, 1));

        // Static script only: untrusted values travel in an encoded URL query,
        // never concatenated into executable JavaScript or HTML.
        final String html = "<!doctype html><html><body><script>"
            + "const p=new URLSearchParams(window.location.search);"
            + "const train=p.get('train')||'';const date=p.get('date')||'';"
            + "if(!/^\\d{5}$/.test(train)||!/^\\d{4}-\\d{2}-\\d{2}$/.test(date)){"
            + "document.body.textContent=JSON.stringify({error:'Invalid train number or date'});"
            + "}else{fetch('https://lokox.devh.in/api/v1/train/live/status',{method:'POST',"
            + "headers:{'Content-Type':'application/json'},"
            + "body:JSON.stringify({train_number:Number(train),date:date})})"
            + ".then(async r=>{const t=await r.text();document.body.textContent=JSON.stringify({http:r.status,body:t});})"
            + ".catch(e=>{document.body.textContent=JSON.stringify({error:String(e)});});}"
            + "</script></body></html>";
        String pageUrl = Uri.parse("https://appassets.androidplatform.net/train")
            .buildUpon().appendQueryParameter("train", trainNumber)
            .appendQueryParameter("date", date).build().toString();
        webView.loadDataWithBaseURL(pageUrl, html, "text/html", "UTF-8", null);
        new TrainStatusPoller(webView, trainNumber, query).start();
    }

    private final class TrainStatusPoller implements Runnable {
        private final WebView webView;
        private final String trainNumber;
        private final String question;
        private final android.os.Handler handler = new android.os.Handler(getMainLooper());
        private int attempts = 0;

        TrainStatusPoller(WebView view, String number, String q) {
            webView = view;
            trainNumber = number;
            question = q;
        }

        void start() { handler.postDelayed(this, 300); }

        @Override public void run() {
            if (isFinishing() || webView == null) return;
            if (attempts++ >= 80) {
                finish("ट्रेन " + trainNumber + " का लाइव डेटा समय पर नहीं मिला। कृपया दोबारा कोशिश करें या आधिकारिक NTES पर पुष्टि करें।");
                return;
            }
            webView.evaluateJavascript("(function(){return document.body ? document.body.textContent : '';})()", value -> {
                if (value == null || "null".equals(value)) {
                    handler.postDelayed(this, 250);
                    return;
                }
                try {
                    Object decoded = new org.json.JSONTokener(value).nextValue();
                    String raw = decoded instanceof String ? (String) decoded : "";
                    if (raw == null || raw.isEmpty()) {
                        handler.postDelayed(this, 250);
                    } else {
                        finish(parseTrainStatus(raw));
                    }
                } catch (Exception e) {
                    handler.postDelayed(this, 250);
                }
            });
        }

        private String parseTrainStatus(String raw) {
            try {
                JSONObject envelope = new JSONObject(raw);
                if (envelope.has("error")) throw new IllegalStateException(envelope.optString("error"));
                int http = envelope.optInt("http", 0);
                if (http < 200 || http >= 300) throw new IllegalStateException("API HTTP " + http);
                JSONObject data = new JSONObject(envelope.optString("body", "{}"));
                if (data.has("error") || data.has("detail"))
                    throw new IllegalStateException(data.optString("error", data.optString("detail", "डेटा उपलब्ध नहीं")));
                String name = data.optString("train_name", "ट्रेन " + trainNumber);
                String status = data.optString("running_status", "unknown");
                String current = data.optString("curStn", "जानकारी उपलब्ध नहीं");
                int delay = data.optInt("delay", 0);
                StringBuilder out = new StringBuilder(name).append(" (").append(trainNumber).append(")। ");
                if ("running".equalsIgnoreCase(status)) out.append("ट्रेन चल रही है। ");
                else if ("end".equalsIgnoreCase(status)) out.append("ट्रेन अपनी यात्रा पूरी कर चुकी है। ");
                else if ("not_started".equalsIgnoreCase(status)) out.append("ट्रेन अभी शुरू नहीं हुई है। ");
                else if ("cancelled".equalsIgnoreCase(status)) out.append("ट्रेन रद्द दिखाई गई है। ");
                else out.append("स्थिति: ").append(status).append("। ");
                out.append("वर्तमान स्टेशन कोड: ").append(current).append("। ");
                if (delay > 0) out.append("लगभग ").append(delay).append(" मिनट की देरी। ");
                else out.append("दर्ज देरी: ").append(delay).append(" मिनट। ");
                String updated = data.optString("lastUpdated", "");
                if (!updated.isEmpty()) out.append("अंतिम अपडेट: ").append(updated).append("। ");
                org.json.JSONArray stops = data.optJSONArray("days_schedule");
                if (stops != null) {
                    for (int i = 0; i < stops.length(); i++) {
                        JSONObject stop = stops.optJSONObject(i);
                        if (stop != null && !stop.optBoolean("departed", false)) {
                            String next = stop.optString("station_code", "");
                            if (!next.isEmpty()) out.append("अगला स्टेशन: ").append(next).append("। ");
                            String eta = stop.optString("actual_arrival_time", "");
                            if (eta.isEmpty() || "null".equals(eta)) eta = stop.optString("sch_arrival_time", "");
                            if (!eta.isEmpty() && !"null".equals(eta)) out.append("अनुमानित आगमन: ").append(eta).append("। ");
                            break;
                        }
                    }
                }
                out.append("Train data by Loko — https://loko.devh.in। ");
                out.append("यह स्वतंत्र रेल डेटा है, आधिकारिक रेलवे स्रोत नहीं। ज़रूरी यात्रा जानकारी NTES पर भी जाँचें।");
                return out.toString();
            } catch (Exception e) {
                return "ट्रेन " + trainNumber + " का लाइव डेटा अभी नहीं मिला (" + e.getMessage()
                    + ")। ट्रेन की शुरुआत की तारीख सही बताकर दोबारा पूछें, या आधिकारिक NTES पर पुष्टि करें।";
            }
        }

        private void finish(String reply) {
            handler.removeCallbacks(this);
            showReply(reply, question);
            try {
                if (webView.getParent() instanceof ViewGroup)
                    ((ViewGroup) webView.getParent()).removeView(webView);
                webView.stopLoading();
                webView.destroy();
            } catch (Exception ignored) {}
        }
    }

    private boolean isLocalCommand(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        return s.startsWith("याद रखो") || s.startsWith("नोट ")
            || s.startsWith("काम जोड़ो") || s.startsWith("टास्क ")
            || s.contains("समय") || s.contains("time") || s.contains("तारीख")
            || s.contains("मेरी यादें") || s.contains("notes")
            || s.contains("मेरे काम") || s.contains("tasks")
            || s.contains("तुम क्या कर") || s.contains("features");
    }

    private void showReply(String answer, String question) {
        addMessage("JARVIS", answer);
        saveHistory("YOU: " + question + "\nJARVIS: " + answer);
        if (tts != null) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
    }

    private String sendChatToBackend(String baseUrl, String message) throws Exception {
        URL url = new URL(baseUrl.replaceAll("/+$", "") + "/api/chat");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        String apiKey = getStoredApiKey().trim();
        if (!apiKey.isEmpty()) connection.setRequestProperty("X-Jarvis-Key", apiKey);
        JSONObject payload = new JSONObject();
        payload.put("message", message);
        payload.put("user_id", "local-user");
        byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream output = connection.getOutputStream()) {
            output.write(body);
        }
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (stream != null) {
            try (InputStream in = stream) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
            }
        }
        connection.disconnect();
        if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
        JSONObject response = new JSONObject(bytes.toString("UTF-8"));
        return response.optString("reply", "सर्वर से जवाब मिला, लेकिन reply खाली है।");
    }

    private void configureServer() {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(24, 8, 24, 0);

        EditText urlField = new EditText(this);
        urlField.setSingleLine(true);
        urlField.setHint("https://your-backend.example");
        urlField.setText(prefs.getString("backend_url", ""));
        fields.addView(urlField);

        EditText keyField = new EditText(this);
        keyField.setSingleLine(true);
        keyField.setHint("JARVIS API key (server secret)");
        keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyField.setText(getStoredApiKey());
        fields.addView(keyField);

        new android.app.AlertDialog.Builder(this)
            .setTitle("JARVIS सुरक्षित Backend")
            .setMessage("HTTPS backend URL और अपने निजी server की API key डालें। Key फोन में स्थानीय रूप से रखी जाएगी; इसे किसी के साथ साझा न करें।")
            .setView(fields)
            .setPositiveButton("सहेजें", (dialog, which) -> {
                String value = urlField.getText().toString().trim().replaceAll("/+$", "");
                String key = keyField.getText().toString().trim();
                if (!value.isEmpty() && !value.startsWith("https://")) {
                    addMessage("SYSTEM", "सुरक्षा के लिए केवल HTTPS server URL स्वीकार है।");
                    return;
                }
                if (!value.isEmpty() && key.isEmpty()) {
                    addMessage("SYSTEM", "सुरक्षित Backend के लिए API key भी भरें।");
                    return;
                }
                if (!storeApiKey(key)) {
                    addMessage("SYSTEM", "API key को Android Keystore में सुरक्षित नहीं रख पाए। सेटिंग सहेजी नहीं गई।");
                    return;
                }
                prefs.edit().putString("backend_url", value).apply();
                addMessage("SYSTEM", value.isEmpty()
                    ? "Backend URL और API key हटाई गई।"
                    : "HTTPS Backend URL और encrypted API key फोन में सहेजी गई।");
            })
            .setNeutralButton("हटाएँ", (dialog, which) -> {
                prefs.edit().remove("backend_url").apply();
                storeApiKey("");
                addMessage("SYSTEM", "Backend URL और API key हटाई गई।");
            })
            .setNegativeButton("रद्द करें", null)
            .show();
    }

    private static final String LOCAL_DATA_KEY_ALIAS = "JARVIS_Local_Data_Key";

    private SecretKey getOrCreateKeystoreKey(String alias) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (!keyStore.containsAlias(alias)) {
            KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
            generator.generateKey();
        }
        return (SecretKey) keyStore.getKey(alias, null);
    }

    private String encryptLocalValue(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey(LOCAL_DATA_KEY_ALIAS));
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        byte[] packed = new byte[1 + iv.length + encrypted.length];
        packed[0] = (byte) iv.length;
        System.arraycopy(iv, 0, packed, 1, iv.length);
        System.arraycopy(encrypted, 0, packed, 1 + iv.length, encrypted.length);
        return Base64.encodeToString(packed, Base64.NO_WRAP);
    }

    private String decryptLocalValue(String encoded) throws Exception {
        byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
        int ivLength = packed[0] & 0xff;
        if (ivLength <= 0 || packed.length <= 1 + ivLength) return "";
        byte[] iv = Arrays.copyOfRange(packed, 1, 1 + ivLength);
        byte[] encrypted = Arrays.copyOfRange(packed, 1 + ivLength, packed.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(LOCAL_DATA_KEY_ALIAS),
            new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private String getSecureValue(String key) {
        String encrypted = prefs.getString(key + "_enc", "");
        if (!encrypted.isEmpty()) {
            try {
                return decryptLocalValue(encrypted);
            } catch (Exception e) {
                return "";
            }
        }
        // One-time migration of existing app-private plaintext values.
        String legacy = prefs.getString(key, "");
        if (!legacy.isEmpty() && setSecureValue(key, legacy)) {
            prefs.edit().remove(key).apply();
        }
        return legacy;
    }

    private boolean setSecureValue(String key, String value) {
        try {
            String encrypted = encryptLocalValue(value);
            prefs.edit().putString(key + "_enc", encrypted).remove(key).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static final String API_KEY_ALIAS = "JARVIS_Backend_Api_Key";

    private boolean storeApiKey(String value) {
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (value.isEmpty()) {
                prefs.edit().remove("backend_api_key_enc").remove("backend_api_key").apply();
                if (keyStore.containsAlias(API_KEY_ALIAS)) keyStore.deleteEntry(API_KEY_ALIAS);
                return true;
            }
            if (!keyStore.containsAlias(API_KEY_ALIAS)) {
                KeyGenerator generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(
                    API_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
                generator.generateKey();
            }
            SecretKey secretKey = (SecretKey) keyStore.getKey(API_KEY_ALIAS, null);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey);
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] packed = new byte[1 + iv.length + encrypted.length];
            packed[0] = (byte) iv.length;
            System.arraycopy(iv, 0, packed, 1, iv.length);
            System.arraycopy(encrypted, 0, packed, 1 + iv.length, encrypted.length);
            prefs.edit().putString(
                "backend_api_key_enc", Base64.encodeToString(packed, Base64.NO_WRAP))
                .remove("backend_api_key").apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String getStoredApiKey() {
        try {
            String encoded = prefs.getString("backend_api_key_enc", "");
            if (encoded.isEmpty()) return "";
            byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
            int ivLength = packed[0] & 0xff;
            if (ivLength <= 0 || packed.length <= 1 + ivLength) return "";
            byte[] iv = Arrays.copyOfRange(packed, 1, 1 + ivLength);
            byte[] encrypted = Arrays.copyOfRange(packed, 1 + ivLength, packed.length);
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            SecretKey secretKey = (SecretKey) keyStore.getKey(API_KEY_ALIAS, null);
            if (secretKey == null) return "";
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private String respond(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        if (s.startsWith("याद रखो") || s.startsWith("नोट ")) {
            String v = q.replaceFirst("^(याद रखो|नोट)\\s*", "");
            append("notes", v); return "ठीक है। मैंने यह नोट आपके फोन में स्थानीय रूप से सहेज लिया है।";
        }
        if (s.startsWith("काम जोड़ो") || s.startsWith("टास्क ")) {
            String v = q.replaceFirst("^(काम जोड़ो|टास्क)\\s*", "");
            append("tasks", v); return "काम सूची में जोड़ दिया है।";
        }
        if (s.contains("समय") || s.contains("time") || s.contains("तारीख")) {
            return "अभी " + new SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.getDefault()).format(new Date()) + " है।";
        }
        if (s.contains("मेरी यादें") || s.contains("notes")) return readSaved("notes");
        if (s.contains("मेरे काम") || s.contains("tasks")) return readSaved("tasks");
        if (s.contains("तुम क्या कर") || s.contains("features")) {
            return "मैं अभी चैट, हिंदी वॉइस इनपुट, बोलकर जवाब, स्थानीय इतिहास, नोट्स और टास्क कर सकता हूँ। इंटरनेट AI, Vision, Documents और Agent modules के लिए backend तथा चुने हुए AI provider को जोड़ना बाकी है।";
        }
        return "स्थानीय कमांड उपलब्ध हैं।";
    }

    private void append(String key, String value) {
        String old = getSecureValue(key);
        setSecureValue(key, old + (old.isEmpty() ? "" : "\n") + "• " + value);
    }
    private String readSaved(String key) {
        String value = getSecureValue(key);
        return value.isEmpty() ? "अभी कोई रिकॉर्ड नहीं है।" : value;
    }
    private void showSaved(String key) {
        new android.app.AlertDialog.Builder(this).setTitle(key.equals("notes") ? "मेरी यादें" : "मेरे काम")
            .setMessage(readSaved(key)).setPositiveButton("ठीक है", null).show();
    }
    private void saveHistory(String line) {
        String old = getSecureValue("history");
        setSecureValue("history", old + line + "\n---\n");
    }
    private void startVoice() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS से बोलिए");
            startActivityForResult(i, SPEECH_REQUEST);
        } catch (Exception e) { addMessage("SYSTEM", "इस फोन पर Speech Recognition उपलब्ध नहीं है।"); }
    }
    private void toggleWakeWord() {
        if (prefs.getBoolean("wake_enabled", false)) {
            stopService(new Intent(this, WakeWordService.class).setAction(WakeWordService.ACTION_STOP));
            prefs.edit().putBoolean("wake_enabled", false).apply();
            updateWakeButton();
            addMessage("SYSTEM", "Wake Word बंद कर दिया गया।");
            return;
        }
        ArrayList<String> needed = new ArrayList<>();
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            needed.add(android.Manifest.permission.RECORD_AUDIO);
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            needed.add(android.Manifest.permission.POST_NOTIFICATIONS);
        if (!needed.isEmpty()) requestPermissions(needed.toArray(new String[0]), WAKE_PERMISSION_REQUEST);
        else startWakeWordService();
    }

    private void startWakeWordService() {
        Intent service = new Intent(this, WakeWordService.class);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
        prefs.edit().putBoolean("wake_enabled", true).apply();
        updateWakeButton();
        addMessage("SYSTEM", "Wake Word शुरू हो रहा है। पहली बार हिंदी Offline Model डाउनलोड होगा।");
    }

    private void updateWakeButton() {
        if (wakeButton != null) wakeButton.setText(
            prefs != null && prefs.getBoolean("wake_enabled", false) ? "Wake: ON • बंद करें" : "Wake: OFF • चालू करें");
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == WAKE_PERMISSION_REQUEST) {
            boolean audioGranted = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (audioGranted) startWakeWordService();
            else {
                addMessage("SYSTEM", "Wake Word के लिए माइक्रोफोन अनुमति आवश्यक है। अनुमति के बिना यह चालू नहीं होगा।");
                prefs.edit().putBoolean("wake_enabled", false).apply();
                updateWakeButton();
            }
        }
    }

    private void handleWakeIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("jarvis_wake_detected", false)) {
            intent.removeExtra("jarvis_wake_detected");
            addMessage("SYSTEM", "हाँ, मैं सुन रहा हूँ। अब अपना कमांड बोलिए।");
            new android.os.Handler(getMainLooper()).postDelayed(this::startVoice, 700);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleWakeIntent(intent);
    }

    private void launchAppLock() {
        if (appLockInProgress || isFinishing()) return;
        appLockInProgress = true;
        startActivityForResult(new Intent(this, AppLockActivity.class), APP_LOCK_REQUEST);
    }

    @Override protected void onResume() {
        super.onResume();
        updateWakeButton();
        // Re-authenticate whenever the main activity returns to the foreground.
        // This also covers returning from child screens and device/app backgrounding.
        if (prefs != null && prefs.getBoolean("app_lock_enabled", false)
                && hasAuthenticatedForSession && !appLockInProgress && !isFinishing()) {
            launchAppLock();
        }
    }

    private void resumeWakeAfterCommand() {
        if (prefs != null && prefs.getBoolean("wake_enabled", false)) {
            new android.os.Handler(getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && prefs.getBoolean("wake_enabled", false)) startWakeWordService();
            }, 3500);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == APP_LOCK_REQUEST) {
            appLockInProgress = false;
            if (result == RESULT_OK) {
                hasAuthenticatedForSession = true;
                initializeMainUi();
            } else {
                finish();
            }
            return;
        }
        if (request == SPEECH_REQUEST) {
            if (result == RESULT_OK && data != null) {
                ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) { input.setText(results.get(0)); sendMessage(); }
            }
            resumeWakeAfterCommand();
        }
    }
    @Override protected void onDestroy() {
        networkExecutor.shutdownNow();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
