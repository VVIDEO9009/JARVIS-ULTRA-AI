package com.jarvis.ultra;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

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
            case "back": service.performGlobalAction(GLOBAL_ACTION_BACK); return true;
            case "home": service.performGlobalAction(GLOBAL_ACTION_HOME); return true;
            case "recents": service.performGlobalAction(GLOBAL_ACTION_RECENTS); return true;
            case "notifications": service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); return true;
            case "quick_settings": service.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); return true;
            case "scroll_down": service.scrollActiveWindow(true); return true;
            case "scroll_up": service.scrollActiveWindow(false); return true;
            case "lock":
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); return true;
                }
                return false;
            case "power": service.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG); return true;
            case "split_screen":
                if (android.os.Build.VERSION.SDK_INT >= 24) {
                    service.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN); return true;
                }
                return false;
            default: return false;
        }
    }

    private void scrollActiveWindow(boolean forward) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (!scrollNode(root, forward)) {
                android.widget.Toast.makeText(this, "स्क्रॉल करने योग्य स्क्रीन नहीं मिली", android.widget.Toast.LENGTH_SHORT).show();
            }
        } finally {
            root.recycle();
        }
    }

    private boolean scrollNode(AccessibilityNodeInfo node, boolean forward) {
        if (node == null) return false;
        if (node.isScrollable()) {
            return node.performAction(forward
                ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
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

    @Override public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        if (activeInstance == this) activeInstance = null;
        super.onDestroy();
    }
}
