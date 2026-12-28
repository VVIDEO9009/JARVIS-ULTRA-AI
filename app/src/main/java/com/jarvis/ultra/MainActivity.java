package com.jarvis.ultra;

import android.app.Activity;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;

public class MainActivity extends Activity {
    private LinearLayout feed;
    private EditText input;
    private TextToSpeech tts;
    private static final int SPEECH_REQUEST = 71;
    private android.content.SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("jarvis_local", MODE_PRIVATE);
        tts = new TextToSpeech(this, status -> {});
        buildUi();
        addMessage("JARVIS", "नमस्ते! मैं JARVIS ULTRA AI हूँ। अभी Free-First मोड में चल रहा हूँ। आप मुझसे बात कर सकते हैं या नीचे कमांड लिख सकते हैं।");
        String old = prefs.getString("history", "");
        if (!old.isEmpty()) addMessage("SYSTEM", "स्थानीय चैट इतिहास उपलब्ध है।");
    }

    private TextView label(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(Color.WHITE);
        t.setTextSize(size); t.setPadding(12, 10, 12, 10); return t;
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this); page.setOrientation(1);
        page.setPadding(18, 18, 18, 12); page.setBackgroundColor(Color.rgb(7,17,31));
        TextView title = label("JARVIS  //  ULTRA AI", 23); title.setGravity(Gravity.CENTER);
        page.addView(title);
        TextView sub = label("FREE-FIRST • PRIVATE BY DESIGN • MODULAR AI", 11); sub.setGravity(Gravity.CENTER);
        page.addView(sub);
        feed = new LinearLayout(this); feed.setOrientation(1);
        ScrollView scroll = new ScrollView(this); scroll.addView(feed);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout actions = new LinearLayout(this);
        Button voice = new Button(this); voice.setText("🎙 बोलें"); voice.setOnClickListener(v -> startVoice());
        Button memory = new Button(this); memory.setText("यादें"); memory.setOnClickListener(v -> showSaved("notes"));
        Button tasks = new Button(this); tasks.setText("काम"); tasks.setOnClickListener(v -> showSaved("tasks"));
        actions.addView(voice, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(memory, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(tasks, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(actions);
        LinearLayout row = new LinearLayout(this);
        input = new EditText(this); input.setSingleLine(false); input.setHint("JARVIS को संदेश लिखें...");
        input.setTextColor(Color.WHITE); input.setHintTextColor(Color.LTGRAY);
        Button send = new Button(this); send.setText("भेजें"); send.setOnClickListener(v -> sendMessage());
        row.addView(input, new LinearLayout.LayoutParams(0, -2, 1)); row.addView(send);
        page.addView(row);
        setContentView(page);
    }

    private void addMessage(String who, String msg) {
        TextView t = label(who + "\n" + msg, 15);
        t.setBackgroundColor(who.equals("JARVIS") ? Color.rgb(16,42,65) : Color.rgb(28,35,48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0,8,0,8);
        feed.addView(t, lp);
    }

    private void sendMessage() {
        String q = input.getText().toString().trim(); if (q.isEmpty()) return;
        input.setText(""); addMessage("YOU", q);
        String answer = respond(q);
        addMessage("JARVIS", answer);
        saveHistory("YOU: " + q + "\nJARVIS: " + answer);
        if (tts != null) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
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
            return "मैं अभी चैट, हिंदी वॉइस इनपुट, बोलकर जवाब, स्थानीय इतिहास, नोट्स और टास्क कर सकता हूँ। Internet AI, Vision, Documents और Agent modules backend-ready architecture में आगे जोड़े जाएँगे।";
        }
        return "मैंने आपका संदेश समझ लिया है। इस बिल्ड में स्थानीय कमांड और मेमोरी सक्रिय हैं। Advanced AI जवाब, live search और vision के लिए सुरक्षित backend तथा चुने हुए AI provider को जोड़ना अगला चरण है।";
    }

    private void append(String key, String value) {
        String old = prefs.getString(key, "");
        prefs.edit().putString(key, old + (old.isEmpty() ? "" : "\n") + "• " + value).apply();
    }
    private String readSaved(String key) {
        String value = prefs.getString(key, "");
        return value.isEmpty() ? "अभी कोई रिकॉर्ड नहीं है।" : value;
    }
    private void showSaved(String key) {
        new android.app.AlertDialog.Builder(this).setTitle(key.equals("notes") ? "मेरी यादें" : "मेरे काम")
            .setMessage(readSaved(key)).setPositiveButton("ठीक है", null).show();
    }
    private void saveHistory(String line) {
        String old = prefs.getString("history", "");
        prefs.edit().putString("history", old + line + "\n---\n").apply();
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
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SPEECH_REQUEST && result == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) { input.setText(results.get(0)); sendMessage(); }
        }
    }
    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
