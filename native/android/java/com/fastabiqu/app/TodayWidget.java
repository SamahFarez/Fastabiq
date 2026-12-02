package com.fastabiqu.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class TodayWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, WidgetUtil.build(ctx, WidgetUtil.TODAY));
    }

    /** Tapping a challenge's status on the widget marks it done (or undoes it) without opening the app. */
    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (!WidgetUtil.ACT_TOGGLE.equals(intent.getAction())) return;
        final String cid = intent.getStringExtra("cid");
        if (cid == null) return;
        final Context app = ctx.getApplicationContext();
        SharedPreferences wp = app.getSharedPreferences(WidgetUtil.PREFS, Context.MODE_PRIVATE);
        final String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String val = "\"g\"";
        try {
            JSONObject o = new JSONObject(wp.getString("data", "{}"));
            if (!today.equals(o.optString("date"))) { o.put("date", today); o.put("done", 0); JSONArray it0 = o.optJSONArray("items"); if (it0 != null) for (int i = 0; i < it0.length(); i++) it0.optJSONObject(i).put("s", -1); }
            JSONArray items = o.optJSONArray("items");
            int done = o.optInt("done", 0);
            if (items != null) for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.optJSONObject(i);
                if (it != null && cid.equals(it.optString("c"))) {
                    int s = it.optInt("s", -1);
                    if (s == 2) { it.put("s", -1); done = Math.max(0, done - 1); val = "null"; }
                    else { if (s < 1) done++; it.put("s", 2); val = "\"g\""; }
                }
            }
            o.put("done", done);
            wp.edit().putString("data", o.toString()).apply();
        } catch (Exception ignored) { }
        WidgetUtil.refreshAll(app);
        final String body = val;
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                SharedPreferences sp = app.getSharedPreferences(NudgeWorker.PREFS, Context.MODE_PRIVATE);
                String uid = sp.getString("uid", ""), rt = sp.getString("rt", ""), key = sp.getString("key", ""), db = sp.getString("db", "");
                if (!uid.isEmpty() && !rt.isEmpty() && !key.isEmpty() && !db.isEmpty()) {
                    if (!db.endsWith("/")) db += "/";
                    JSONObject tok = new JSONObject(NudgeWorker.http("https://securetoken.googleapis.com/v1/token?key=" + key, "POST",
                            "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(rt, "UTF-8"), "application/x-www-form-urlencoded"));
                    String idt = tok.optString("id_token", "");
                    if (!idt.isEmpty()) NudgeWorker.http(db + "cw/scores/" + cid + "/" + today + "/" + uid + ".json?auth=" + idt, "PUT", body, "application/json");
                }
            } catch (Exception ignored) { }
            pr.finish();
        }).start();
    }
}
