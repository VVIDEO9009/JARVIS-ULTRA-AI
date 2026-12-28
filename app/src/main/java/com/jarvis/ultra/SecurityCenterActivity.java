package com.jarvis.ultra;

import androidx.fragment.app.FragmentActivity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.Manifest;
import android.app.AlertDialog;
import android.widget.Toast;

public class SecurityCenterActivity extends FragmentActivity {
    private LinearLayout content;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
    }

    @Override protected void onResume() {
        super.onResume();
        AppLockGate.enforce(this);
    }

    private TextView label(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        t.setPadding(10, 12, 10, 12);
        return t;
    }

    private void addButton(String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setOnClickListener(v -> action.run());
        content.addView(b);
    }

    private boolean hasPermission(String permission) {
        return Build.VERSION.SDK_INT < 23
            || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isAccessibilityEnabled() {
        String enabled = Settings.Secure.getString(
            getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        String expected = getPackageName() + "/" + JarvisAccessibilityService.class.getName();
        for (String item : enabled.split(":")) {
            if (expected.equalsIgnoreCase(item)) return true;
        }
        return false;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(16, 16, 16, 20);
        content.setBackgroundColor(Color.rgb(7, 17, 31));
        scroll.addView(content);

        TextView title = label("JARVIS  //  SECURITY CENTER", 22);
        title.setGravity(Gravity.CENTER);
        content.addView(title);
        content.addView(label("यह स्क्रीन केवल JARVIS ऐप और इस फोन की दिखाई देने वाली सुरक्षा सेटिंग्स जाँचती है। यह पूरे फोन का antivirus scan या intrusion detection नहीं है।", 13));

        boolean appLockEnabled = AppLockGate.isEnabled(this);
        content.addView(label((appLockEnabled ? "✅" : "ℹ️") + " JARVIS App Lock: "
            + (appLockEnabled ? "चालू है — ऐप खोलने पर फोन की सुरक्षित पहचान माँगी जाएगी" : "बंद है"), 16));
        content.addView(label("App Lock फोन के अपने PIN/Pattern/Password या उपलब्ध मजबूत biometric prompt का उपयोग करता है। JARVIS आपका PIN या fingerprint नहीं रखता।", 12));
        addButton(appLockEnabled ? "🔓 App Lock बंद करें" : "🔐 App Lock चालू करें", () -> {
            if (appLockEnabled) {
                new AlertDialog.Builder(this)
                    .setTitle("App Lock बंद करें?")
                    .setMessage("पहचान की पुष्टि के बाद JARVIS App Lock बंद होगा।")
                    .setNegativeButton("रद्द करें", null)
                    .setPositiveButton("जारी रखें", (dialog, which) ->
                        AppLockGate.disableWithAuthentication(this,
                            () -> { content.removeAllViews(); buildUi(); },
                            error -> Toast.makeText(this, error, Toast.LENGTH_LONG).show()))
                    .show();
            } else {
                AppLockGate.enableWithAuthentication(this,
                    () -> { content.removeAllViews(); buildUi(); },
                    error -> Toast.makeText(this, error, Toast.LENGTH_LONG).show());
            }
        });

        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean deviceSecure = keyguard != null && keyguard.isDeviceSecure();
        content.addView(label((deviceSecure ? "✅" : "⚠️") + " फोन स्क्रीन लॉक: "
            + (deviceSecure ? "PIN/Pattern/Password सेट है" : "फोन पर सुरक्षित लॉक सेट नहीं दिख रहा"), 16));

        boolean mic = hasPermission(Manifest.permission.RECORD_AUDIO);
        content.addView(label((mic ? "✅" : "⚠️") + " Microphone अनुमति: "
            + (mic ? "मिली हुई है" : "अनुमति नहीं मिली"), 16));

        if (Build.VERSION.SDK_INT >= 33) {
            boolean notifications = hasPermission(Manifest.permission.POST_NOTIFICATIONS);
            content.addView(label((notifications ? "✅" : "⚠️") + " Notifications: "
                + (notifications ? "अनुमति मिली हुई है" : "अनुमति नहीं मिली"), 16));
        } else {
            content.addView(label("ℹ️ Notifications: इस Android version पर runtime अनुमति लागू नहीं है।", 14));
        }

        boolean accessibility = isAccessibilityEnabled();
        content.addView(label((accessibility ? "⚠️" : "✅") + " JARVIS Accessibility: "
            + (accessibility ? "चालू है — फोन स्क्रीन पर व्यापक नियंत्रण दे सकती है" : "बंद है"), 16));
        content.addView(label("Accessibility चालू करने से पहले इसकी क्षमता और स्क्रीन पर दिखने वाली जानकारी पढ़ लें। केवल तभी चालू करें जब फोन नियंत्रण फीचर चाहिए।", 12));

        addButton("App Permissions सेटिंग खोलें", () -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        addButton("Accessibility सेटिंग खोलें", () ->
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addButton("फोन की Lock Screen सेटिंग खोलें", () ->
            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        addButton("स्थिति दोबारा जाँचें", () -> {
            content.removeAllViews();
            buildUi();
        });
        addButton("वापस", this::finish);
        setContentView(scroll);
    }
}
