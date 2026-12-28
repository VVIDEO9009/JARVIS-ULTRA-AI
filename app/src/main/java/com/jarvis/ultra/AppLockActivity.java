package com.jarvis.ultra;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import java.util.concurrent.Executor;

public class AppLockActivity extends FragmentActivity {
    private static final int DEVICE_CREDENTIAL_REQUEST = 88;
    private boolean finished = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF07111F);
        getWindow().setNavigationBarColor(0xFF07111F);

        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (keyguard == null || !keyguard.isDeviceSecure()) {
            getSharedPreferences("jarvis_local", MODE_PRIVATE).edit()
                .putBoolean("app_lock_enabled", false).apply();
            Toast.makeText(this, "फोन का सुरक्षित लॉक हट गया है। JARVIS App Lock बंद किया गया।", Toast.LENGTH_LONG).show();
            unlock();
            return;
        }

        if (Build.VERSION.SDK_INT >= 28) {
            BiometricManager manager = BiometricManager.from(this);
            if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                    == BiometricManager.BIOMETRIC_SUCCESS) {
                showBiometricPrompt();
                return;
            }
        }
        requestDeviceCredential();
    }

    private void showBiometricPrompt() {
        Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt prompt = new BiometricPrompt(this, executor,
            new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(
                        BiometricPrompt.AuthenticationResult result) {
                    super.onAuthenticationSucceeded(result);
                    unlock();
                }

                @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                    super.onAuthenticationError(errorCode, errString);
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        requestDeviceCredential();
                    } else {
                        Toast.makeText(AppLockActivity.this,
                            "JARVIS लॉक है। दोबारा biometric या फोन PIN से कोशिश करें।",
                            Toast.LENGTH_SHORT).show();
                        finish();
                    }
                }
            });

        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
            .setTitle("JARVIS ULTRA AI")
            .setSubtitle("अपनी पहचान सत्यापित करके ऐप खोलें")
            .setDescription("आपका biometric डेटा Android द्वारा सुरक्षित रूप से सत्यापित होता है।")
            .setNegativeButtonText("फोन PIN / Pattern")
            .build();
        prompt.authenticate(info);
    }

    private void requestDeviceCredential() {
        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        Intent intent = keyguard == null ? null
            : keyguard.createConfirmDeviceCredentialIntent(
                "JARVIS ULTRA AI खोलें", "फोन का PIN, Pattern या Password दर्ज करें");
        if (intent == null) {
            Toast.makeText(this, "फोन का सुरक्षित लॉक उपलब्ध नहीं है।", Toast.LENGTH_LONG).show();
            getSharedPreferences("jarvis_local", MODE_PRIVATE).edit()
                .putBoolean("app_lock_enabled", false).apply();
            unlock();
            return;
        }
        try {
            startActivityForResult(intent, DEVICE_CREDENTIAL_REQUEST);
        } catch (Exception e) {
            Toast.makeText(this, "फोन का लॉक सत्यापन शुरू नहीं हो सका।", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == DEVICE_CREDENTIAL_REQUEST) {
            if (resultCode == Activity.RESULT_OK) unlock();
            else finish();
        }
    }

    private void unlock() {
        if (finished) return;
        finished = true;
        setResult(Activity.RESULT_OK);
        finish();
    }
}
