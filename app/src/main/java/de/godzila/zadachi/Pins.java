package de.godzila.zadachi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Icon;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/** Закреплённые задачи: постоянные уведомления в шторке с кнопкой «Готово». */
public class Pins {
    static final String ACTION_DONE = "de.godzila.zadachi.PIN_DONE";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pins", Context.MODE_PRIVATE);
    }

    static int nid(String id) { return id.hashCode() ^ 0x5A5A5A; }

    public static synchronized void sync(Context c, String json) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("pinned", "Закреплённые задачи", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        SharedPreferences sp = prefs(c);
        Set<String> old = new HashSet<>(sp.getStringSet("ids", new HashSet<>()));
        Set<String> ids = new HashSet<>();
        try {
            JSONArray arr = new JSONArray(json);
            for (int k = 0; k < arr.length(); k++) {
                JSONObject o = arr.getJSONObject(k);
                String id = o.getString("id");
                ids.add(id);
                post(c, nm, id, o.optString("title", "Задача"), o.optString("text", ""), k);
            }
        } catch (Exception ignored) { }
        for (String id : old) if (!ids.contains(id)) nm.cancel(nid(id));
        sp.edit().putString("json", json).putStringSet("ids", ids).apply();
    }

    private static void post(Context c, NotificationManager nm, String id, String title, String text, int order) {
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent done = new Intent(c, ReminderReceiver.class);
        done.setAction(ACTION_DONE + "." + id);
        done.putExtra("id", id);
        PendingIntent donePi = PendingIntent.getBroadcast(c, nid(id), done, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, "pinned")
                .setSmallIcon(R.drawable.ic_pin)
                .setColor(Color.parseColor("#FF5A1F"))
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setSortKey(String.format("%03d", order))
                .setGroup("pinned_tasks")
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "✓ Готово", donePi).build());
        if (text != null && !text.isEmpty()) b.setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text));
        try { nm.notify(nid(id), b.build()); } catch (SecurityException ignored) { }
    }

    /** Нажали «Готово» в шторке: убрать уведомление и запомнить, чтобы приложение отметило задачу. */
    public static synchronized void markDone(Context c, String id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancel(nid(id));
        SharedPreferences sp = prefs(c);
        Set<String> pend = new HashSet<>(sp.getStringSet("done", new HashSet<>()));
        pend.add(id);
        Set<String> ids = new HashSet<>(sp.getStringSet("ids", new HashSet<>()));
        ids.remove(id);
        String json = sp.getString("json", "[]");
        try {
            JSONArray arr = new JSONArray(json), out = new JSONArray();
            for (int k = 0; k < arr.length(); k++) if (!id.equals(arr.getJSONObject(k).optString("id"))) out.put(arr.getJSONObject(k));
            json = out.toString();
        } catch (Exception ignored) { }
        sp.edit().putStringSet("done", pend).putStringSet("ids", ids).putString("json", json).apply();
    }

    public static synchronized String takeDone(Context c) {
        SharedPreferences sp = prefs(c);
        JSONArray a = new JSONArray();
        for (String id : sp.getStringSet("done", new HashSet<>())) a.put(id);
        sp.edit().remove("done").apply();
        return a.toString();
    }

    public static void restore(Context c) { sync(c, prefs(c).getString("json", "[]")); }
}
