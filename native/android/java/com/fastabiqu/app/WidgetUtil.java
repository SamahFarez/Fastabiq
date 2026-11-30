package com.fastabiqu.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class WidgetUtil {
    static final String PREFS = "fastabiqu_widget";
    static final int TODAY = 0, SMALL = 1, RANK = 2;

    static void save(Context ctx, String data) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", data).apply();
    }

    static void refreshAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, TodayWidget.class))) m.updateAppWidget(id, build(ctx, TODAY));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, SmallWidget.class))) m.updateAppWidget(id, build(ctx, SMALL));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, RankWidget.class))) m.updateAppWidget(id, build(ctx, RANK));
    }

    static String hijri(int adj) {
        if (Build.VERSION.SDK_INT < 24) return null;
        try {
            android.icu.util.ULocale loc = new android.icu.util.ULocale("ar@calendar=islamic-umalqura;numbers=latn");
            android.icu.util.IslamicCalendar cal = new android.icu.util.IslamicCalendar(loc);
            cal.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            android.icu.text.SimpleDateFormat f = new android.icu.text.SimpleDateFormat("d MMMM", loc);
            f.setCalendar(cal);
            return f.format(new Date(System.currentTimeMillis() + adj * 86400000L));
        } catch (Exception e) {
            return null;
        }
    }

    static int pill(int s) {
        if (s == 2) return R.drawable.w_pill_done;
        if (s == 3) return R.drawable.w_pill_exc;
        if (s == 1) return R.drawable.w_pill_part;
        if (s == 0) return R.drawable.w_pill_no;
        return R.drawable.w_pill_wait;
    }

    static String label(int s) {
        if (s == 2) return "أنجزته";
        if (s == 3) return "معذور";
        if (s == 1) return "جزئيًا";
        if (s == 0) return "لم أنجزه";
        return "لم تسجّل";
    }

    static Bitmap ring(Context ctx, int done, int total) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int px = Math.max(64, (int) (84 * d));
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float st = px * 0.1f;
        RectF r = new RectF(st / 2 + 2, st / 2 + 2, px - st / 2 - 2, px - st / 2 - 2);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(st);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x33FFFFFF);
        c.drawArc(r, 0, 360, false, p);
        if (total > 0 && done > 0) {
            p.setShader(new SweepGradient(px / 2f, px / 2f, new int[]{0xFFF3D98F, 0xFF6FA2FF, 0xFFF3D98F}, null));
            c.save();
            c.rotate(-90, px / 2f, px / 2f);
            c.drawArc(r, 0, 360f * Math.min(done, total) / total, false, p);
            c.restore();
        }
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xFFFFFFFF);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(px * 0.25f);
        c.drawText(done + "/" + total, px / 2f, px / 2f + px * 0.09f, t);
        return b;
    }

    static RemoteViews build(Context ctx, int type) {
        int layout = type == TODAY ? R.layout.widget_today : type == SMALL ? R.layout.widget_small : R.layout.widget_rank;
        RemoteViews v = new RemoteViews(ctx.getPackageName(), layout);
        String json = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        JSONObject o = null;
        try { if (json != null) o = new JSONObject(json); } catch (Exception ignored) { }
        boolean stale = o == null || !today.equals(o.optString("date", ""));
        int adj = o == null ? 0 : o.optInt("hadj", 0);
        String hd = o == null ? "" : o.optString("hd", "");
        String h = hijri(adj);
        if (h != null) hd = h;
        v.setTextViewText(R.id.w_date, hd);

        int total = o == null ? 0 : o.optInt("total", 0);
        int done = stale ? 0 : o.optInt("done", 0);
        int streak = o == null ? 0 : o.optInt("streak", 0);

        if (type == TODAY) {
            if (o == null) v.setTextViewText(R.id.w_count, "افتح التطبيق للبدء");
            else if (total == 0) v.setTextViewText(R.id.w_count, "لا تحديات اليوم");
            else v.setTextViewText(R.id.w_count, "سجّلت " + done + " من " + total);
            v.setTextViewText(R.id.w_streak, streak > 0 ? ("سلسلة " + streak) : "");
            v.setProgressBar(R.id.w_bar, Math.max(total, 1), Math.min(done, Math.max(total, 1)), false);
            JSONArray items = o == null ? null : o.optJSONArray("items");
            int[] rows = {R.id.w_r1, R.id.w_r2, R.id.w_r3};
            int[] icons = {R.id.w_i1, R.id.w_i2, R.id.w_i3};
            int[] names = {R.id.w_n1, R.id.w_n2, R.id.w_n3};
            int[] pills = {R.id.w_s1, R.id.w_s2, R.id.w_s3};
            for (int i = 0; i < 3; i++) {
                JSONObject it = (items != null && i < items.length()) ? items.optJSONObject(i) : null;
                if (it == null) { v.setViewVisibility(rows[i], View.GONE); continue; }
                int s = stale ? -1 : it.optInt("s", -1);
                v.setViewVisibility(rows[i], View.VISIBLE);
                v.setTextViewText(names[i], it.optString("n", ""));
                v.setTextViewText(pills[i], label(s));
                v.setInt(pills[i], "setBackgroundResource", pill(s));
                v.setTextColor(pills[i], s < 0 ? 0xFFFFFFFF : 0xFF0B1A3D);
                int ic = ctx.getResources().getIdentifier("wi_" + it.optString("i", "star8"), "drawable", ctx.getPackageName());
                v.setImageViewResource(icons[i], ic != 0 ? ic : R.drawable.wi_star8);
            }
        } else if (type == SMALL) {
            v.setImageViewBitmap(R.id.w_ring, ring(ctx, done, total));
            v.setTextViewText(R.id.w_streak, streak > 0 ? ("سلسلة " + streak) : (total == 0 ? "لا تحديات اليوم" : "إنجاز اليوم"));
        } else {
            int rt = (o == null || stale) ? 0 : o.optInt("rt", 0), rtn = o == null ? 0 : o.optInt("rtn", 0);
            int rm = o == null ? 0 : o.optInt("rm", 0), rmn = o == null ? 0 : o.optInt("rmn", 0);
            v.setTextViewText(R.id.w_rt, rt > 0 ? ("#" + rt) : "–");
            v.setTextViewText(R.id.w_rtn, rtn > 0 ? ("من " + rtn) : "");
            v.setTextViewText(R.id.w_rm, rm > 0 ? ("#" + rm) : "–");
            v.setTextViewText(R.id.w_rmn, rmn > 0 ? ("من " + rmn) : "");
            String lead = o == null ? "" : o.optString("lm", "");
            v.setTextViewText(R.id.w_lead, lead.length() > 0 ? ("متصدّر الشهر: " + lead) : "افتح التطبيق لتحديث ترتيبك");
        }

        Intent open = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
        if (open != null) {
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 10 + type, open, flags));
        }
        return v;
    }
}
