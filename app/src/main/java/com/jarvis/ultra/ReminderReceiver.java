package com.jarvis.ultra;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        int id = intent.getIntExtra("reminder_id", 0);
        String title = intent.getStringExtra("reminder_title");
        if (id > 0 && title != null && !title.trim().isEmpty()) {
            ReminderScheduler.showNotification(context, id, title);
        }
    }
}
