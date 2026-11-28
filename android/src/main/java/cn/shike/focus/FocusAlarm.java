package cn.shike.focus;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;

public final class FocusAlarm extends BroadcastReceiver {
    static final String RECORD_ID = "record_id";
    static final String RECORD_SAVED = "cn.shike.focus.RECORD_SAVED";
    private static final String CHANNEL = "focus_completion";

    static JSONObject load(Context context) {
        String value = context.getSharedPreferences("focus", 0).getString("state", "{}");
        try {
            JSONObject data = new JSONObject(value);
            if (!data.has("records")) put(data, "records", new JSONObject());
            return data;
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    static void put(JSONObject object, String key, Object value) {
        try {
            object.put(key, value);
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    static void save(Context context, JSONObject data) {
        if (!context.getSharedPreferences("focus", 0).edit().putString("state", data.toString()).commit()) {
            throw new IllegalStateException("无法保存专注记录");
        }
    }

    static void update(Context context, JSONObject session) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, new Intent(context, FocusAlarm.class),
                PendingIntent.FLAG_IMMUTABLE);
        manager.cancel(alarm);
        if (session == null || session.optBoolean("paused")) return;
        long deadline = session.optLong("deadline");
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, alarm);
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, alarm);
        }
    }

    // The activity and receiver both settle on the application main thread.
    static boolean settleIfDue(Context context, JSONObject data) {
        JSONObject session = data.optJSONObject("session");
        if (session == null || session.optBoolean("paused")
                || SystemClock.elapsedRealtime() < session.optLong("deadline")) return false;
        if (session.optBoolean("rest")) {
            put(data, "session", null);
            put(data, "restFinished", true);
            save(context, data);
            update(context, null);
            notifyCompletion(context, session);
            return true;
        }
        put(session, "actual", session.optLong("target"));
        put(session, "ended", session.optLong("wallEnd"));
        put(session, "complete", true);
        String id = session.optString("id");
        JSONObject records = data.optJSONObject("records");
        boolean newRecord = !records.has(id);
        if (newRecord) put(records, id, session);
        put(data, "session", null);
        save(context, data);
        update(context, null);
        if (newRecord) notifyCompletion(context, session);
        return true;
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (settleIfDue(context, load(context))) {
            context.sendBroadcast(new Intent(RECORD_SAVED).setPackage(context.getPackageName()));
        }
    }

    private static void notifyCompletion(Context context, JSONObject record) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "专注完成", NotificationManager.IMPORTANCE_HIGH));
        String id = record.optString("id");
        Intent open = new Intent(context, MainActivity.class)
                .setData(Uri.parse("shike://focus/record/" + id))
                .putExtra(RECORD_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        boolean rest = record.optBoolean("rest");
        if (rest) {
            open.removeExtra(RECORD_ID);
            open.putExtra("restFinished", true);
        }
        PendingIntent destination = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(rest ? "休息结束" : "专注完成")
                .setContentText(rest ? "可以开始下一轮专注了" : record.optString("task") + " · 已保存，点击查看记录")
                .setContentIntent(destination)
                .setAutoCancel(true)
                .build();
        manager.notify(id, 1, notification);
    }
}
