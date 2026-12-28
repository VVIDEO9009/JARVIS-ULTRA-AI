package com.jarvis.ultra;

import android.app.Activity;
import android.media.AudioManager;
import android.provider.AlarmClock;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PhoneAutomation {
    private PhoneAutomation() {}

    public static boolean handle(Activity activity, String raw, Consumer<String> reply) {
        String commandText = stripWakeWord(raw == null ? "" : raw.trim());
        String q = commandText.toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return false;

        if (q.contains("फोन कंट्रोल चालू") || q.contains("फोन ऑटोमेशन सेट") ||
            q.contains("enable phone control") || q.contains("automation setup")) {
            new android.app.AlertDialog.Builder(activity)
                .setTitle("JARVIS फोन नियंत्रण")
                .setMessage("JARVIS को स्क्रीन पर दिख रहे UI controls पर काम करने के लिए Android Accessibility अनुमति चाहिए। स्क्रीन का टेक्स्ट आपके फोन पर ही प्रोसेस होगा; इसे JARVIS सर्वर पर नहीं भेजा जाएगा।")
                .setPositiveButton("सेटिंग खोलें", (d, w) ->
                    activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("अभी नहीं", null).show();
            reply.accept("Android Accessibility सेटिंग में ‘JARVIS फोन नियंत्रण’ को आप स्वयं चालू करें।");
            return true;
        }

        String target = commandArgument(commandText, "दबाओ", "टैप करो", "टैप", "tap", "click", "press");
        if (target != null) {
            if (isSensitiveTarget(target)) {
                reply.accept("यह संवेदनशील बटन है। सुरक्षा के लिए JARVIS इसे अपने-आप नहीं दबाएगा। आप स्क्रीन पर खुद पुष्टि करें।");
                return true;
            }
            if (!requireAccessibility(activity, reply)) return true;
            boolean done = JarvisAccessibilityService.clickVisibleText(target);
            reply.accept(done ? "स्क्रीन पर ‘" + target + "’ चुना है।" :
                "‘" + target + "’ नाम का क्लिक करने योग्य कंट्रोल अभी नहीं मिला।");
            return true;
        }

        String value = commandArgument(commandText, "लिखो", "टाइप करो", "type", "enter text");
        if (value != null) {
            if (!requireAccessibility(activity, reply)) return true;
            boolean done = JarvisAccessibilityService.typeIntoFocusedField(value);
            reply.accept(done ? "चुने हुए टेक्स्ट फ़ील्ड में लिख दिया है। भेजने या सेव करने का अंतिम बटन आप स्वयं दबाएँ।" :
                "अभी कोई सुरक्षित editable फ़ील्ड चुना नहीं है। पासवर्ड, OTP और PIN फ़ील्ड में टाइपिंग बंद है।");
            return true;
        }

        String action = null;
        if (q.contains("वापस जाओ") || q.equals("back") || q.contains("गो बैक")) action = "back";
        else if (q.contains("होम स्क्रीन") || q.equals("home") || q.contains("होम जाओ")) action = "home";
        else if (q.contains("हाल के ऐप") || q.contains("recent apps") || q.contains("रीसेंट")) action = "recents";
        else if (q.contains("नोटिफिकेशन") || q.contains("सूचना पैनल")) action = "notifications";
        else if (q.contains("क्विक सेटिंग") || q.contains("quick settings")) action = "quick_settings";
        else if (q.contains("नीचे स्क्रॉल") || q.contains("scroll down") || q.contains("नीचे स्वाइप")) action = "scroll_down";
        else if (q.contains("ऊपर स्क्रॉल") || q.contains("scroll up") || q.contains("ऊपर स्वाइप")) action = "scroll_up";

        if (action != null) {
            if (!requireAccessibility(activity, reply)) return true;
            if (!JarvisAccessibilityService.performCommand(action)) {
                reply.accept("यह कंट्रोल अभी इस स्क्रीन या Android संस्करण पर उपलब्ध नहीं है।");
                return true;
            }
            reply.accept("ठीक है, फोन पर " + hindiAction(action) + " कमांड चला दिया है।");
            return true;
        }

        if (q.contains("फोन लॉक") || q.contains("स्क्रीन लॉक") || q.equals("lock screen")) action = "lock";
        else if (q.contains("पावर मेन्यू") || q.contains("power menu")) action = "power";
        else if (q.contains("स्प्लिट स्क्रीन") || q.contains("split screen")) action = "split_screen";
        if (action != null) {
            if (!requireAccessibility(activity, reply)) return true;
            if (!JarvisAccessibilityService.performCommand(action)) {
                reply.accept("यह नियंत्रण इस Android संस्करण पर उपलब्ध नहीं है।");
                return true;
            }
            reply.accept("ठीक है, " + hindiAction(action) + " कमांड चला दिया है।");
            return true;
        }

        if (q.contains("वॉल्यूम बढ़ाओ") || q.contains("आवाज़ बढ़ाओ") || q.contains("volume up")) {
            AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            reply.accept("मीडिया वॉल्यूम बढ़ा दिया है।");
            return true;
        }
        if (q.contains("वॉल्यूम कम") || q.contains("आवाज़ कम") || q.contains("volume down")) {
            AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            reply.accept("मीडिया वॉल्यूम कम कर दिया है।");
            return true;
        }
        if (q.contains("म्यूट") || q.equals("mute")) {
            AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            reply.accept("मीडिया आवाज़ म्यूट कर दी है।");
            return true;
        }
        if (q.contains("वाईफाई सेटिंग") || q.contains("wi-fi settings") || q.contains("wifi settings")) {
            activity.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
            reply.accept("Wi-Fi सेटिंग खोल दी है। नेटवर्क आप स्वयं चुनें।");
            return true;
        }
        if (q.contains("ब्लूटूथ सेटिंग") || q.contains("bluetooth settings")) {
            activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            reply.accept("Bluetooth सेटिंग खोल दी है। डिवाइस आप स्वयं चुनें।");
            return true;
        }
        if (q.startsWith("एसएमएस लिखो") || q.startsWith("संदेश लिखो") || q.startsWith("sms ")) {
            String original = raw == null ? "" : raw.trim().replaceFirst("^(?i:jarvis|जार्विस)[, ]*", "");
            Matcher sms = Pattern.compile("(?:\\+?91[- ]?)?[6-9][0-9 -]{8,13}").matcher(original);
            if (!sms.find()) {
                reply.accept("नंबर और संदेश बताइए। उदाहरण: SMS लिखो 9876543210 नमस्ते।");
                return true;
            }
            String number = sms.group().replaceAll("[^0-9+]", "");
            String body = (original.substring(0, sms.start()) + " " + original.substring(sms.end()))
                .replaceFirst("(?i)^(एसएमएस लिखो|संदेश लिखो|sms)\\s*", "").trim();
            if (body.isEmpty()) {
                reply.accept("संदेश का टेक्स्ट भी बताइए।");
                return true;
            }
            Intent compose = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + number));
            compose.putExtra("sms_body", body);
            try {
                activity.startActivity(compose);
                reply.accept("SMS लिखने की स्क्रीन खुल गई है। प्राप्तकर्ता और संदेश जाँचकर खुद भेजें।");
            } catch (Exception e) { reply.accept("SMS ऐप नहीं खुल पाया।"); }
            return true;
        }

        if (q.startsWith("कॉल करो") || q.startsWith("कॉल लगाओ") || q.startsWith("call ")) {
            Matcher m = Pattern.compile("(?:\\+?91[- ]?)?[6-9][0-9 -]{8,13}").matcher(q);
            String number = m.find() ? m.group().replaceAll("[^0-9+]", "") : "";
            Intent dial = new Intent(Intent.ACTION_DIAL);
            if (!number.isEmpty()) dial.setData(Uri.parse("tel:" + number));
            try {
                activity.startActivity(dial);
                reply.accept(number.isEmpty()
                    ? "डायलर खुल गया है। नंबर जाँचकर खुद कॉल बटन दबाएँ।"
                    : "नंबर डायलर में खोला है। नंबर जाँचकर खुद कॉल बटन दबाएँ।");
            } catch (Exception e) { reply.accept("इस फोन पर डायलर नहीं खुल पाया।"); }
            return true;
        }

        if (q.contains("अलार्म") || q.startsWith("set alarm")) {
            Matcher m = Pattern.compile("([0-1]?[0-9]|2[0-3])[:.]([0-5][0-9])").matcher(q);
            if (!m.find()) {
                reply.accept("समय बताइए, जैसे: JARVIS अलार्म 7:30 लगाओ।");
                return true;
            }
            int hour = Integer.parseInt(m.group(1));
            int minute = Integer.parseInt(m.group(2));
            Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS अलार्म");
            try {
                activity.startActivity(alarm);
                reply.accept("अलार्म सेट करने की स्क्रीन खुल गई है। समय जाँचकर पुष्टि करें।");
            } catch (Exception e) { reply.accept("इस फोन में अलार्म ऐप उपलब्ध नहीं मिला।"); }
            return true;
        }

        boolean openCommand = q.startsWith("खोलो ") || q.startsWith("ओपन ") || q.startsWith("open ")
            || q.endsWith(" खोलो") || q.endsWith(" ओपन") || q.endsWith(" open");
        if (openCommand) {
            String wanted = q.replaceFirst("^(खोलो|ओपन|open)\\s*", "")
                .replaceFirst("\\s+(खोलो|ओपन|open)$", "")
                .replace(" ऐप", "").trim();
            String packageName = knownPackage(wanted);
            Intent launch = packageName == null ? findLauncherApp(activity, wanted) :
                activity.getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    activity.startActivity(launch);
                    reply.accept("ठीक है, " + wanted + " खोल रहा हूँ।");
                } catch (Exception e) { reply.accept("यह ऐप अभी नहीं खुल पाया।"); }
            } else {
                reply.accept("यह ऐप नहीं मिला। ऐप का नाम साफ़ बोलकर फिर कोशिश करें।");
            }
            return true;
        }
        return false;
    }

    private static String stripWakeWord(String input) {
        if (input == null) return "";
        String value = input.trim();
        String lower = value.toLowerCase(Locale.ROOT);
        String[] wakeWords = {"jarvis", "जार्विस"};
        for (String wakeWord : wakeWords) {
            if (lower.startsWith(wakeWord)) {
                int end = wakeWord.length();
                if (end == lower.length() || Character.isWhitespace(lower.charAt(end)) ||
                    lower.charAt(end) == ',') {
                    while (end < value.length() &&
                        (Character.isWhitespace(value.charAt(end)) || value.charAt(end) == ',')) end++;
                    return value.substring(end).trim();
                }
            }
        }
        return value;
    }

    private static String commandArgument(String input, String... prefixes) {
        if (input == null) return null;
        String lower = input.toLowerCase(Locale.ROOT);
        for (String prefix : prefixes) {
            if (lower.startsWith(prefix) && lower.length() > prefix.length() &&
                Character.isWhitespace(lower.charAt(prefix.length()))) {
                String argument = input.substring(prefix.length()).trim();
                return argument.isEmpty() ? null : argument;
            }
        }
        return null;
    }

    private static boolean requireAccessibility(Activity activity, Consumer<String> reply) {
        if (isAccessibilityEnabled(activity)) return true;
        reply.accept("पहले ‘फोन कंट्रोल चालू’ बोलकर Android Accessibility अनुमति चालू करें।");
        return false;
    }

    private static boolean isSensitiveTarget(String target) {
        String t = target.toLowerCase(Locale.ROOT);
        String[] blocked = {"pay", "payment", "भुगतान", "भेजें", "send", "submit",
            "confirm", "पुष्टि", "delete", "हटाएं", "मिटाएं", "buy", "purchase",
            "खरीद", "allow", "अनुमति", "install", "uninstall", "otp", "पासवर्ड",
            "password", "pin", "transfer", "ट्रांसफर", "call", "कॉल"};
        for (String word : blocked) if (t.contains(word)) return true;
        return false;
    }

    private static boolean isAccessibilityEnabled(Context context) {
        String enabled = Settings.Secure.getString(
            context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String component = new ComponentName(context, JarvisAccessibilityService.class).flattenToString();
        return enabled != null && enabled.toLowerCase(Locale.ROOT)
            .contains(component.toLowerCase(Locale.ROOT));
    }

    private static String hindiAction(String action) {
        switch (action) {
            case "back": return "वापस जाने";
            case "home": return "होम स्क्रीन";
            case "recents": return "हाल के ऐप";
            case "notifications": return "नोटिफिकेशन पैनल";
            case "quick_settings": return "क्विक सेटिंग";
            case "scroll_down": return "नीचे स्क्रॉल";
            case "lock": return "फोन लॉक";
            case "power": return "पावर मेन्यू";
            case "split_screen": return "स्प्लिट स्क्रीन";
            default: return "ऊपर स्क्रॉल";
        }
    }

    private static String knownPackage(String name) {
        if (name.contains("whatsapp") || name.contains("व्हाट्सएप")) return "com.whatsapp";
        if (name.contains("youtube") || name.contains("यूट्यूब")) return "com.google.android.youtube";
        if (name.contains("camera") || name.contains("कैमरा")) return null;
        if (name.contains("chrome") || name.contains("क्रोम")) return "com.android.chrome";
        if (name.contains("maps") || name.contains("मैप")) return "com.google.android.apps.maps";
        if (name.contains("gmail")) return "com.google.android.gm";
        if (name.contains("settings") || name.contains("सेटिंग")) return "com.android.settings";
        return null;
    }

    private static Intent findLauncherApp(Context context, String wanted) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<android.content.pm.ResolveInfo> apps =
            context.getPackageManager().queryIntentActivities(query, 0);
        for (android.content.pm.ResolveInfo info : apps) {
            CharSequence label = info.loadLabel(context.getPackageManager());
            if (label != null && (label.toString().toLowerCase(Locale.ROOT).contains(wanted)
                || wanted.contains(label.toString().toLowerCase(Locale.ROOT)))) {
                return context.getPackageManager().getLaunchIntentForPackage(
                    info.activityInfo.packageName);
            }
        }
        return null;
    }
}
