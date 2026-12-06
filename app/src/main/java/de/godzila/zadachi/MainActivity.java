package de.godzila.zadachi;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.os.Build;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView web;
    private boolean askedNotif = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
        if (sp.contains("bg")) paint(sp.getInt("bg", 0), sp.getBoolean("dark", false));
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);   // localStorage: задачи хранятся на телефоне
        s.setAllowFileAccess(true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setBackgroundColor(sp.contains("bg") ? sp.getInt("bg", 0) : getResources().getColor(R.color.bg, getTheme()));
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void paint(int c, boolean dark) {
        Window w = getWindow();
        w.getDecorView().setBackgroundColor(c);
        w.setStatusBarColor(c);
        w.setNavigationBarColor(c);
        if (web != null) web.setBackgroundColor(c);
        View d = w.getDecorView();
        int f = d.getSystemUiVisibility();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        d.setSystemUiVisibility(dark ? (f & ~light) : (f | light));
    }

    class Bridge {
        @JavascriptInterface
        public void setTheme(final String bg, final boolean dark) {
            final int c = Color.parseColor(bg);
            getSharedPreferences("ui", MODE_PRIVATE).edit().putInt("bg", c).putBoolean("dark", dark).apply();
            runOnUiThread(() -> paint(c, dark));
        }
        @JavascriptInterface
        public void syncReminders(final String json) {
            Reminders.sync(getApplicationContext(), json);
            if (json.length() > 2) askOnce();
        }
        @JavascriptInterface
        public void syncPins(final String json) {
            Pins.sync(getApplicationContext(), json);
            if (json.length() > 2) askOnce();
        }
        @JavascriptInterface
        public String takeDone() {
            return Pins.takeDone(getApplicationContext());
        }
        @JavascriptInterface
        public String notifState() {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            return "{\"on\":" + nm.areNotificationsEnabled() + ",\"exact\":" + exact + ",\"sdk\":" + Build.VERSION.SDK_INT
                    + ",\"maker\":\"" + Build.MANUFACTURER.replace("\"", "") + "\"}";
        }
        @JavascriptInterface
        public void enableNotif() {
            runOnUiThread(() -> {
                boolean on = ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();
                if (!on && Build.VERSION.SDK_INT >= 33 && !getSharedPreferences("ui", MODE_PRIVATE).getBoolean("askedPerm", false)) {
                    getSharedPreferences("ui", MODE_PRIVATE).edit().putBoolean("askedPerm", true).apply();
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
                } else {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                    i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    try { startActivity(i); } catch (Exception e) { openDetails(); }
                }
            });
        }
        @JavascriptInterface
        public void openAppSettings() { runOnUiThread(() -> openDetails()); }
        @JavascriptInterface
        public void testNow() {
            Intent i = new Intent(getApplicationContext(), ReminderReceiver.class);
            i.setAction("de.godzila.zadachi.TEST");
            i.putExtra("id", "test-now");
            i.putExtra("title", "Уведомления работают ✓");
            i.putExtra("body", "Так будут выглядеть напоминания о задачах");
            sendBroadcast(i);
        }
        @JavascriptInterface
        public void testLater() {
            Reminders.scheduleOne(getApplicationContext(), "test-later", System.currentTimeMillis() + 60_000,
                    "Напоминание через минуту ✓", "Фоновые напоминания работают, даже при закрытом приложении");
        }
        @JavascriptInterface
        public void setDark(final boolean dark) {
            setTheme(dark ? "#0F0F0E" : "#F3F1EC", dark);
        }
    }

    private void askOnce() {
        if (askedNotif || Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
        askedNotif = true;
        sp.edit().putBoolean("askedPerm", true).apply();
        runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1));
    }

    private void openDetails() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
        try { startActivity(i); } catch (Exception ignored) { }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (web != null) web.evaluateJavascript("window.onNativeResume && window.onNativeResume()", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.onNativeResume && window.onNativeResume()", null);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.onAndroidBack && window.onAndroidBack()", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }
}
