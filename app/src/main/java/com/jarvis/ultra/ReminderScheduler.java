package com.jarvis.ultra;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ReminderScheduler {
    private static final String CHANNEL_ID = "jarvis_reminders";
    private static final String PREFS = "jarvis_local";
    private static final String REMINDERS_KEY = "local_reminders_json";

    private ReminderScheduler() {}

    public static synchronized int schedule(Context context, String title, long dueAtMillis) throws Exception {
        if (title == null || title.trim().isEmpty()) throw new IllegalArgumentException("Reminder title is empty");
        if (dueAtMillis <= System.currentTimeMillis()) throw new IllegalArgumentException("Reminder time must be in the future");
        int id = (int) (System.currentTimeMillis() & 0x7fffffff);
        if (id == 0) id = 1;
        scheduleAlarm(context, id, title.trim(), dueAtMillis);
        JSONArray rows = readRows(context);
        JSONObject row = new JSONObject();
        row.put("id", id);
        row.put("title", title.trim());
        row.put("due_at", dueAtMillis);
        rows.put(row);
        prefs(context).edit().putString(REMINDERS_KEY, rows.toString()).apply();
        return id;
    }

    private static void scheduleAlarm(Context context, int id, String title, long dueAtMillis) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(context.getPackageName() + ".REMINDER");
        intent.putExtra("reminder_id", id);
        intent.putExtra("reminder_title", title);
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) throw new IllegalStateException("Alarm service unavailable");
        // Inexact-and-idle avoids the restricted exact-alarm permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtMillis, pending);
    }

    static synchronized void rescheduleAll(Context context) {
        JSONArray rows = readRows(context);
        JSONArray future = new JSONArray();
        long now = System.currentTimeMillis();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            int id = row.optInt("id", 0);
            String title = row.optString("title", "");
            long due = row.optLong("due_at", 0L);
            if (id > 0 && !title.isEmpty() && due > now) {
                try {
                    scheduleAlarm(context, id, title, due);
                    future.put(row);
                } catch (Exception ignored) {}
            }
        }
        prefs(context).edit().putString(REMINDERS_KEY, future.toString()).apply();
    }

    static void showNotification(Context context, int id, String title) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "JARVIS Reminders", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("आपके JARVIS reminders और alerts");
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent content = PendingIntent.getActivity(context, id, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("JARVIS Reminder")
            .setContentText(title)
            .setStyle(new Notification.BigTextStyle().bigText(title))
            .setContentIntent(content)
            .setAutoCancel(true)
            .build();
        manager.notify(id, notification);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONArray readRows(Context context) {
        String raw = prefs(context).getString(REMINDERS_KEY, "[]");
        try { return new JSONArray(raw); }
        catch (Exception ignored) { return new JSONArray(); }
    }
}
