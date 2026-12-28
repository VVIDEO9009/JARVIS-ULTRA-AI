package com.jarvis.ultra;

import android.accessibilityservice.AccessibilityService;
import android.os.Bundle;
import android.text.InputType;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;
import java.util.Locale;

public class JarvisAccessibilityService extends AccessibilityService {
    private static JarvisAccessibilityService activeInstance;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        activeInstance = this;
    }

    public static boolean performCommand(String command) {
        JarvisAccessibilityService service = activeInstance;
        if (service == null || command == null) return false;
        switch (command) {
            case "back": return service.performGlobalAction(GLOBAL_ACTION_BACK);
            case "home": return service.performGlobalAction(GLOBAL_ACTION_HOME);
            case "recents": return service.performGlobalAction(GLOBAL_ACTION_RECENTS);
            case "notifications": return service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            case "quick_settings": return service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
            case "scroll_down": return service.scrollActiveWindow(true);
            case "scroll_up": return service.scrollActiveWindow(false);
            case "lock":
                return android.os.Build.VERSION.SDK_INT >= 28 &&
                    service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            case "power": return service.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
            case "split_screen":
                return android.os.Build.VERSION.SDK_INT >= 24 &&
                    service.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
            default: return false;
        }
    }

    public static boolean clickVisibleText(String label) {
        JarvisAccessibilityService service = activeInstance;
        return service != null && label != null && !label.trim().isEmpty()
            && service.clickTextOnScreen(label.trim());
    }

    public static boolean typeIntoFocusedField(String value) {
        JarvisAccessibilityService service = activeInstance;
        return service != null && value != null && service.typeIntoFocusedNode(value);
    }

    private boolean scrollActiveWindow(boolean forward) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try { return scrollNode(root, forward); }
        finally { root.recycle(); }
    }

    private boolean scrollNode(AccessibilityNodeInfo node, boolean forward) {
        if (node == null) return false;
        if (node.isScrollable() && node.performAction(forward
            ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return true;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                boolean done = scrollNode(child, forward);
                child.recycle();
                if (done) return true;
            }
        }
        return false;
    }

    private boolean clickTextOnScreen(String label) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(label);
            if (matches == null) return false;
            for (AccessibilityNodeInfo match : matches) {
                if (match == null) continue;
                AccessibilityNodeInfo current = match;
                boolean owned = false;
                for (int depth = 0; current != null && depth < 6; depth++) {
                    if (current.isClickable() &&
                        current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        if (owned) current.recycle();
                        match.recycle();
                        return true;
                    }
                    AccessibilityNodeInfo parent = current.getParent();
                    if (owned) current.recycle();
                    current = parent;
                    owned = true;
                }
                if (owned && current != null) current.recycle();
                match.recycle();
            }
            return false;
        } finally { root.recycle(); }
    }

    private boolean typeIntoFocusedNode(String value) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo focused = null;
        try {
            focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused == null || focused.isPassword() || !focused.isEditable()) return false;
            // Block sensitive input types even when the app hides or omits its field hint.
            int inputType = focused.getInputType();
            int variation = inputType & InputType.TYPE_MASK_VARIATION;
            int inputClass = inputType & InputType.TYPE_MASK_CLASS;
            if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    || variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    || (inputClass == InputType.TYPE_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)) {
                return false;
            }
            CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? focused.getHintText() : null;
            CharSequence description = focused.getContentDescription();
            String hintText = ((hint == null ? "" : hint.toString()) + " "
                + (description == null ? "" : description.toString())).toLowerCase(Locale.ROOT);
            String[] sensitiveLabels = {"password", "पासवर्ड", "otp", "pin", "ओटीपी",
                "amount", "राशि", "account", "खाता", "card", "cvv", "upi", "bank",
                "verification", "security code", "पासकोड", "पास कोड", "transaction",
                "लेनदेन", "transfer", "भुगतान"};
            for (String sensitiveLabel : sensitiveLabels) {
                if (hintText.contains(sensitiveLabel)) return false;
            }
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
            return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } finally {
            if (focused != null) focused.recycle();
            root.recycle();
        }
    }

    @Override public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        if (activeInstance == this) activeInstance = null;
        super.onDestroy();
    }
}
