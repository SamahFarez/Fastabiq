package com.fastabiqu.app;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Checks for friend reminders and invitations in the background (every ~15 min, Android's minimum) and shows a notification. */
public class NudgeWorker extends Worker {
    static final String PREFS = "fastabiqu_push";
    static final String CHANNEL = "friends";

    public NudgeWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    public static void schedule(Context ctx) {
        try {
            Constraints cons = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
            PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(NudgeWorker.class, 15, TimeUnit.MINUTES).setConstraints(cons).build();
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("fastabiqu_nudges", ExistingPeriodicWorkPolicy.KEEP, req);
        } catch (Exception ignored) { }
    }

    static String http(String url, String method, String body, String type) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(15000); c.setRequestMethod(method);
        if (body != null) {
            c.setDoOutput(true); c.setRequestProperty("Content-Type", type);
            OutputStream o = c.getOutputStream(); o.write(body.getBytes("UTF-8")); o.close();
        }
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String l; while ((l = r.readLine()) != null) sb.append(l); r.close();
        return sb.toString();
    }

    @NonNull @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String uid = sp.getString("uid", ""), rt = sp.getString("rt", ""), key = sp.getString("key", ""), db = sp.getString("db", "");
        if (uid.isEmpty() || rt.isEmpty() || key.isEmpty() || db.isEmpty()) return Result.success();
        if (!db.endsWith("/")) db += "/";
        try {
            JSONObject tok = new JSONObject(http("https://securetoken.googleapis.com/v1/token?key=" + key, "POST",
                    "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(rt, "UTF-8"), "application/x-www-form-urlencoded"));
            String idt = tok.optString("id_token", "");
            if (idt.isEmpty()) return Result.success();
            String nrt = tok.optString("refresh_token", ""); if (!nrt.isEmpty()) sp.edit().putString("rt", nrt).apply();
            String raw = http(db + "cw/nudges/" + uid + ".json?auth=" + idt, "GET", null, null);
            if (raw == null || raw.equals("null")) return Result.success();
            JSONObject all = new JSONObject(raw);
            Set<String> seen = new HashSet<>(sp.getStringSet("seen", new HashSet<String>()));
            long now = System.currentTimeMillis(); boolean changed = false;
            Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String id = it.next(); JSONObject n = all.optJSONObject(id);
                if (n == null || seen.contains(id)) continue;
                seen.add(id); changed = true;
                boolean inv = "inv".equals(n.optString("t"));
                long at = n.optLong("at", 0);
                if (now - at > (inv ? 14L : 2L) * 86400000L) continue;
                String from = n.optString("fn", "");
                if (from.isEmpty()) {
                    try { String nm = http(db + "cw/users/" + n.optString("from") + "/name.json?auth=" + idt, "GET", null, null); from = new JSONObject("{\"v\":" + nm + "}").optString("v", ""); } catch (Exception ignored) { }
                }
                if (from.isEmpty()) from = "صديقك";
                String ch = n.optString("n", "");
                String title = inv ? from + " يدعوك" : "تذكير من " + from;
                String text = inv ? "إلى تحدي «" + ch + "» في فاستبقوا الخيرات" : (ch.isEmpty() ? "لا تنسَ تسجيل يومك اليوم" : "لا تنسَ «" + ch + "» اليوم");
                show(ctx, id.hashCode(), title, text);
            }
            if (changed) {
                if (seen.size() > 300) seen.clear();
                sp.edit().putStringSet("seen", seen).apply();
            }
        } catch (Exception e) { return Result.success(); }
        return Result.success();
    }

    static void show(Context ctx, int id, String title, String text) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel chn = new NotificationChannel(CHANNEL, "الأصدقاء", NotificationManager.IMPORTANCE_HIGH);
            chn.setDescription("الدعوات وتذكيرات الأصدقاء");
            nm.createNotificationChannel(chn);
        }
        Intent open = new Intent(ctx, MainActivity.class); open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        int icon = ctx.getResources().getIdentifier("ic_stat_notify", "drawable", ctx.getPackageName());
        if (icon == 0) icon = ctx.getApplicationInfo().icon;
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(icon).setContentTitle(title).setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text)).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(pi);
        try { NotificationManagerCompat.from(ctx).notify(id, b.build()); } catch (SecurityException ignored) { }
    }
}
