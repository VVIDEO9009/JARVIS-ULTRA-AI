package com.jarvis.ultra;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.accessibility.AccessibilityNodeInfo;

public class JarvisAccessibilityService extends AccessibilityService {
    private BroadcastReceiver commandReceiver;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        commandReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String command = intent.getStringExtra(PhoneAutomation.EXTRA_COMMAND);
                if (command == null) return;
                switch (command) {
                    case "back": performGlobalAction(GLOBAL_ACTION_BACK); break;
                    case "home": performGlobalAction(GLOBAL_ACTION_HOME); break;
                    case "recents": performGlobalAction(GLOBAL_ACTION_RECENTS); break;
                    case "notifications": performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); break;
                    case "quick_settings": performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); break;
                    case "scroll_down": scrollActiveWindow(true); break;
                    case "scroll_up": scrollActiveWindow(false); break;
                }
            }
        };
        IntentFilter filter = new IntentFilter(PhoneAutomation.ACTION_COMMAND);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(commandReceiver, filter);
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
        if (commandReceiver != null) {
            try { unregisterReceiver(commandReceiver); } catch (Exception ignored) { }
        }
        super.onDestroy();
    }
}
