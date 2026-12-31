package app.jarvis;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Uygulama kapalıyken de zamanlayıcı ve hatırlatıcıları çaldırır. */
public class Alarm extends BroadcastReceiver {
    static final String CHANNEL = "timers";

    static PendingIntent pending(Context c, String id, String label, int flags) {
        Intent i = new Intent(c, Alarm.class).setAction("ring." + id).putExtra("label", label).putExtra("id", id);
        return PendingIntent.getBroadcast(c, 0, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Eski alarmları iptal eder, verilen listeyi yeniden kurar. */
    static void sync(Context c, String json) throws JSONException {
        SharedPreferences prefs = c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        JSONArray next = new JSONArray(json), old = new JSONArray(prefs.getString("list", "[]"));
        for (int n = 0; n < old.length(); n++) {
            PendingIntent p = pending(c, old.getJSONObject(n).getString("id"), "", PendingIntent.FLAG_NO_CREATE);
            if (p != null) { am.cancel(p); p.cancel(); }
        }
        for (int n = 0; n < next.length(); n++) {
            JSONObject t = next.getJSONObject(n);
            long at = Math.max(t.getLong("at"), System.currentTimeMillis() + 1000);
            PendingIntent p = pending(c, t.getString("id"), t.getString("label"), PendingIntent.FLAG_UPDATE_CURRENT);
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open(c)), p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        }
        prefs.edit().putString("list", next.toString()).apply();
    }

    @Override public void onReceive(Context c, Intent in) {
        SharedPreferences prefs = c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
        try {
            if (Intent.ACTION_BOOT_COMPLETED.equals(in.getAction())) { sync(c, prefs.getString("list", "[]")); return; }
            String id = in.getStringExtra("id");
            JSONArray old = new JSONArray(prefs.getString("list", "[]")), left = new JSONArray();
            for (int n = 0; n < old.length(); n++) if (!old.getJSONObject(n).getString("id").equals(id)) left.put(old.get(n));
            prefs.edit().putString("list", left.toString()).apply();
        } catch (JSONException ignored) { }
        if (Main.visible) return;                       // ekran açıkken sayfanın kendisi çalar
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Zamanlayıcı ve hatırlatıcılar", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        String label = in.getStringExtra("label");
        nm.notify(label == null ? 0 : label.hashCode(), new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.bell).setColor(0xFF3FC3F5)
            .setContentTitle("Süre doldu").setContentText(label).setContentIntent(open(c)).setAutoCancel(true).setCategory(Notification.CATEGORY_ALARM).build());
    }
}
