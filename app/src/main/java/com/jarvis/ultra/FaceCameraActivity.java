package com.jarvis.ultra;

import android.Manifest;
import androidx.activity.ComponentActivity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FaceCameraActivity extends ComponentActivity {
    private static final int CAMERA_PERMISSION = 601;
    private PreviewView previewView;
    private TextView status;
    private FaceDetector detector;
    private ExecutorService cameraExecutor;
    private TextToSpeech tts;
    private volatile long lastAnnouncement = 0L;
    private volatile boolean facePresent = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        cameraExecutor = Executors.newSingleThreadExecutor();
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .enableTracking()
            .build();
        detector = FaceDetection.getClient(options);
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("hi", "IN"));
        });
        buildUi();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) startCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12, 12, 12, 12);
        root.setBackgroundColor(Color.rgb(7,17,31));
        TextView title = new TextView(this);
        title.setText("JARVIS • Face Camera");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        previewView = new PreviewView(this);
        root.addView(previewView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        status = new TextView(this);
        status.setText("कैमरा अनुमति की प्रतीक्षा…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(17);
        status.setPadding(12, 16, 12, 16);
        root.addView(status);
        TextView privacy = new TextView(this);
        privacy.setText("गोपनीयता: कैमरा फ्रेम केवल फोन पर प्रोसेस होते हैं। कोई फोटो/फेस डेटा सेव या अपलोड नहीं होता। यह संस्करण केवल चेहरा detect करता है, व्यक्ति का नाम नहीं पहचानता।");
        privacy.setTextColor(Color.LTGRAY);
        privacy.setTextSize(13);
        root.addView(privacy);
        TextView close = new TextView(this);
        close.setText("कैमरा बंद करें");
        close.setTextColor(Color.WHITE);
        close.setTextSize(16);
        close.setGravity(Gravity.CENTER);
        close.setPadding(12, 18, 12, 18);
        close.setOnClickListener(v -> finish());
        root.addView(close);
        setContentView(root);
    }

    private void startCamera() {
        status.setText("कैमरा शुरू हो रहा है…");
        ProcessCameraProvider.getInstance(this).addListener(() -> {
            try {
                ProcessCameraProvider provider = ProcessCameraProvider.getInstance(this).get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build();
                analysis.setAnalyzer(cameraExecutor, imageProxy -> {
                    if (imageProxy.getImage() == null) { imageProxy.close(); return; }
                    InputImage image = InputImage.fromMediaImage(
                        imageProxy.getImage(), imageProxy.getImageInfo().getRotationDegrees());
                    detector.process(image)
                        .addOnSuccessListener(faces -> onFacesDetected(faces))
                        .addOnFailureListener(error -> runOnUiThread(
                            () -> status.setText("चेहरा detect नहीं हो पाया।")))
                        .addOnCompleteListener(task -> imageProxy.close());
                });
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis);
                status.setText("कैमरा चालू है। सामने देखें।");
            } catch (Exception e) {
                status.setText("कैमरा शुरू नहीं हुआ: " + e.getClass().getSimpleName());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void onFacesDetected(java.util.List<Face> faces) {
        boolean found = faces != null && !faces.isEmpty();
        runOnUiThread(() -> status.setText(found
            ? "चेहरा मिला • कुल चेहरे: " + faces.size()
            : "अभी कोई चेहरा दिखाई नहीं दे रहा।"));
        if (found && !facePresent && System.currentTimeMillis() - lastAnnouncement > 5000L) {
            lastAnnouncement = System.currentTimeMillis();
            if (tts != null) tts.speak("कैमरे में चेहरा दिखाई दे रहा है।", TextToSpeech.QUEUE_FLUSH, null, "face_detected");
        }
        facePresent = found;
    }

    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                                       @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) startCamera();
        else {
            Toast.makeText(this, "Face Camera के लिए कैमरा अनुमति आवश्यक है।", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onDestroy() {
        if (detector != null) detector.close();
        if (cameraExecutor != null) cameraExecutor.shutdown();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}