package com.jarvis.ultra;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.widget.Toast;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.Executor;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public class AppLockActivity extends FragmentActivity {
    private static final int DEVICE_CREDENTIAL_REQUEST = 88;
    private static final String BIOMETRIC_KEY_ALIAS = "JARVIS_App_Lock_Biometric_Key";
    private static final byte[] AUTH_CHALLENGE =
        "JARVIS_APP_LOCK_AUTHENTICATED".getBytes(StandardCharsets.UTF_8);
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

    private SecretKey getOrCreateBiometricKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (!keyStore.containsAlias(BIOMETRIC_KEY_ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(
                BIOMETRIC_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .build());
            generator.generateKey();
        }
        return (SecretKey) keyStore.getKey(BIOMETRIC_KEY_ALIAS, null);
    }

    private Cipher createAuthenticationCipher() throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        try {
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateBiometricKey());
        } catch (android.security.keystore.KeyPermanentlyInvalidatedException invalidated) {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(BIOMETRIC_KEY_ALIAS)) {
                keyStore.deleteEntry(BIOMETRIC_KEY_ALIAS);
            }
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateBiometricKey());
        }
        return cipher;
    }

    private void showBiometricPrompt() {
        try {
            Cipher cipher = createAuthenticationCipher();
            Executor executor = ContextCompat.getMainExecutor(this);
            BiometricPrompt prompt = new BiometricPrompt(this, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        try {
                            BiometricPrompt.CryptoObject cryptoObject = result.getCryptoObject();
                            Cipher authenticatedCipher = cryptoObject == null ? null : cryptoObject.getCipher();
                            if (authenticatedCipher == null) {
                                throw new IllegalStateException("Authenticated cipher unavailable");
                            }
                            // Complete a real Android Keystore operation after biometric authentication.
                            authenticatedCipher.doFinal(AUTH_CHALLENGE);
                            unlock();
                        } catch (Exception e) {
                            Toast.makeText(AppLockActivity.this,
                                "Biometric सत्यापन पूरा नहीं हुआ। फोन PIN से कोशिश करें।",
                                Toast.LENGTH_LONG).show();
                            requestDeviceCredential();
                        }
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
                .setDescription("Biometric सत्यापन Android Keystore की सुरक्षित कुंजी से जुड़ा है।")
                .setNegativeButtonText("फोन PIN / Pattern")
                .build();
            prompt.authenticate(info, new BiometricPrompt.CryptoObject(cipher));
        } catch (Exception e) {
            Toast.makeText(this, "सुरक्षित biometric सत्यापन शुरू नहीं हो सका। फोन PIN से कोशिश करें।",
                Toast.LENGTH_LONG).show();
            requestDeviceCredential();
        }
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