package com.jarvis.ultra;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;
import androidx.biometric.BiometricPrompt;
import androidx.fragment.app.FragmentActivity;
import androidx.core.content.ContextCompat;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

final class AppLockGate {
    private static final String PREFS = "jarvis_local";
    private static final String KEY_ENABLED = "app_lock_enabled";
    private static volatile boolean authenticated = false;
    private static volatile boolean promptShowing = false;

    private AppLockGate() {}

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false);
    }

    static void onAppBackgrounded() {
        authenticated = false;
    }

    static boolean isSessionAuthenticated() {
        return authenticated;
    }

    static void enforce(FragmentActivity activity) {
        if (!isEnabled(activity) || authenticated || activity.isFinishing()) return;
        if (promptShowing) return;
        promptShowing = true;
        showPrompt(activity, "JARVIS अनलॉक करें",
            "फोन के PIN/Pattern/Password या उपलब्ध biometric से पुष्टि करें।",
            true, () -> {
                if (activity instanceof MainActivity) {
                    ((MainActivity) activity).onAppLockAuthenticated();
                }
            }, error -> activity.runOnUiThread(activity::finish));
    }

    static void enableWithAuthentication(FragmentActivity activity,
            Runnable onEnabled, Consumer<String> onError) {
        if (!hasSecureDeviceLock(activity)) {
            onError.accept("पहले फोन की Settings में PIN, Pattern या Password सेट करें।");
            return;
        }
        showPrompt(activity, "JARVIS App Lock चालू करें",
            "फोन की सुरक्षित पहचान से पुष्टि करें।", false, () -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, true).apply();
                onEnabled.run();
            }, onError);
    }

    static void disableWithAuthentication(FragmentActivity activity,
            Runnable onDisabled, Consumer<String> onError) {
        if (!hasSecureDeviceLock(activity)) {
            onError.accept("फोन पर सुरक्षित स्क्रीन लॉक उपलब्ध नहीं है।");
            return;
        }
        showPrompt(activity, "JARVIS App Lock बंद करें",
            "बंद करने से पहले अपनी पहचान की पुष्टि करें।", false, () -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, false).apply();
                onDisabled.run();
            }, onError);
    }

    private static boolean hasSecureDeviceLock(Context context) {
        KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return manager != null && manager.isDeviceSecure();
    }

    private static void showPrompt(FragmentActivity activity, String title, String subtitle,
            boolean lockGate, Runnable onSuccess, Consumer<String> onError) {
        promptShowing = true;
        if (activity.isFinishing()) {
            promptShowing = false;
            return;
        }
        try {
            Executor executor = ContextCompat.getMainExecutor(activity);
            BiometricPrompt prompt = new BiometricPrompt(activity, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        promptShowing = false;
                        authenticated = true;
                        onSuccess.run();
                    }

                    @Override public void onAuthenticationError(int code, CharSequence message) {
                        promptShowing = false;
                        String error = message == null ? "पहचान की पुष्टि नहीं हुई।" : message.toString();
                        if (lockGate) activity.runOnUiThread(activity::finish);
                        else onError.accept("पहचान की पुष्टि नहीं हुई: " + error);
                    }
                });

            BiometricPrompt.PromptInfo.Builder builder = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle);
            if (Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(
                    androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            } else {
                builder.setDeviceCredentialAllowed(true);
            }
            prompt.authenticate(builder.build());
        } catch (Exception e) {
            promptShowing = false;
            if (lockGate) activity.finish();
            else onError.accept("फोन का सुरक्षित पहचान विकल्प शुरू नहीं हो पाया।");
        }
    }
}
