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
    static final int TODAY = 0, SMALL = 1, RANK = 2, OCCASION = 3, MOON = 4;
    static final String ACT_TOGGLE = "com.fastabiqu.app.TOGGLE";

    static void save(Context ctx, String data) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("data", data).apply();
    }

    static void refreshAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, TodayWidget.class))) m.updateAppWidget(id, build(ctx, TODAY));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, SmallWidget.class))) m.updateAppWidget(id, build(ctx, SMALL));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, RankWidget.class))) m.updateAppWidget(id, build(ctx, RANK));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, OccasionWidget.class))) m.updateAppWidget(id, build(ctx, OCCASION));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, MoonWidget.class))) m.updateAppWidget(id, build(ctx, MOON));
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


    /** Hijri day of month (1..30), month length and month name, or null below Android 7. */
    static Object[] hijriInfo(int adj, String lang) {
        if (Build.VERSION.SDK_INT < 24) return null;
        try {
            String tag = "ar".equals(lang) ? "ar" : ("fr".equals(lang) ? "fr" : "en");
            android.icu.util.ULocale loc = new android.icu.util.ULocale(tag + "@calendar=islamic-umalqura;numbers=latn");
            android.icu.util.IslamicCalendar cal = new android.icu.util.IslamicCalendar(loc);
            cal.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            cal.setTimeInMillis(System.currentTimeMillis() + adj * 86400000L);
            int d = cal.get(android.icu.util.Calendar.DAY_OF_MONTH);
            int len = cal.getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH);
            android.icu.text.SimpleDateFormat f = new android.icu.text.SimpleDateFormat("MMMM", loc);
            f.setCalendar(cal);
            return new Object[]{d, len, f.format(cal.getTime())};
        } catch (Exception e) {
            return null;
        }
    }

    /** Draws the moon for a Hijri day: gold lit part, soft blue dark part, gentle glow. */
    static Bitmap moon(Context ctx, int day, int dp) {
        float dens = ctx.getResources().getDisplayMetrics().density;
        int px = Math.max(48, (int) (dp * dens));
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float cx = px / 2f, cy = px / 2f, r = px * 0.36f;
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new android.graphics.RadialGradient(cx, cy, px / 2f, new int[]{0x55F3D98F, 0x00F3D98F}, null, android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, px / 2f, glow);
        Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        dark.setColor(0xFF2A3D78);
        c.drawCircle(cx, cy, r, dark);
        double f = day / 29.53;
        if (f > 1) f = 1;
        double ph = f * 2 * Math.PI;
        float k = (float) (Math.cos(ph) * r);
        boolean waxing = f < 0.5;
        Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        lit.setColor(0xFFF3D98F);
        if (day >= 29 || day <= 0) { /* new moon: thin outline only */
            Paint o = new Paint(Paint.ANTI_ALIAS_FLAG); o.setStyle(Paint.Style.STROKE); o.setStrokeWidth(px * 0.02f); o.setColor(0x88F3D98F);
            c.drawCircle(cx, cy, r, o);
            return b;
        }
        c.save();
        if (!waxing) c.scale(-1, 1, cx, cy);
        android.graphics.Path p = new android.graphics.Path();
        p.addArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, 180);
        float ex = Math.abs(k);
        RectF er = new RectF(cx - ex, cy - r, cx + ex, cy + r);
        if (k > 0) { /* crescent: remove an ellipse from the lit half */
            android.graphics.Path e = new android.graphics.Path();
            e.addOval(er, android.graphics.Path.Direction.CW);
            p.op(e, android.graphics.Path.Op.DIFFERENCE);
        } else { /* gibbous: add an ellipse to the lit half */
            android.graphics.Path e = new android.graphics.Path();
            e.addOval(er, android.graphics.Path.Direction.CW);
            p.op(e, android.graphics.Path.Op.UNION);
        }
        c.drawPath(p, lit);
        c.restore();
        return b;
    }

    static String phaseName(int d, JSONObject L) {
        JSONArray a = L == null ? null : L.optJSONArray("ph");
        int i = d <= 2 ? 0 : d <= 6 ? 1 : d <= 8 ? 2 : d <= 13 ? 3 : d <= 16 ? 4 : d <= 21 ? 5 : d <= 23 ? 6 : d <= 27 ? 7 : 8;
        String[] ar = {"هلال", "هلال متزايد", "تربيع أول", "أحدب متزايد", "بدر", "أحدب متناقص", "تربيع ثانٍ", "هلال متناقص", "محاق"};
        return (a != null && a.length() == 9) ? a.optString(i, ar[i]) : ar[i];
    }

    static String lbl(JSONObject L, String k, String def) { return L == null ? def : L.optString(k, def); }

    static long daysUntil(String key) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            long t = f.parse(key).getTime(), n = f.parse(f.format(new Date())).getTime();
            return Math.round((t - n) / 86400000.0);
        } catch (Exception e) { return -1; }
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
        Typeface tf = Typeface.DEFAULT_BOLD;
        if (Build.VERSION.SDK_INT >= 26) { try { tf = ctx.getResources().getFont(R.font.plex_bold); } catch (Exception ignored) { } }
        t.setTypeface(tf);
        t.setTextSize(px * 0.25f);
        c.drawText(done + "/" + total, px / 2f, px / 2f + px * 0.09f, t);
        return b;
    }

    static RemoteViews build(Context ctx, int type) {
        int layout = type == TODAY ? R.layout.widget_today : type == SMALL ? R.layout.widget_small : type == RANK ? R.layout.widget_rank : type == OCCASION ? R.layout.widget_occasion : R.layout.widget_moon;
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
        if (type != OCCASION) v.setTextViewText(R.id.w_date, hd);
        JSONObject L = o == null ? null : o.optJSONObject("L");
        String lang = o == null ? "ar" : o.optString("lang", "ar");
        Object[] hi = hijriInfo(adj, lang);
        int hday = hi != null ? (Integer) hi[0] : (o == null ? 15 : o.optInt("hday", 15));
        int hlen = hi != null ? (Integer) hi[1] : 30;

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
                String cid = it.optString("c", "");
                if (cid.length() > 0 && !it.optBoolean("q", false)) {
                    Intent ti = new Intent(ctx, TodayWidget.class).setAction(ACT_TOGGLE).putExtra("cid", cid).putExtra("i", i);
                    int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
                    v.setOnClickPendingIntent(pills[i], PendingIntent.getBroadcast(ctx, 100 + i, ti, fl));
                }
                int ic = ctx.getResources().getIdentifier("wi_" + it.optString("i", "star8"), "drawable", ctx.getPackageName());
                v.setImageViewResource(icons[i], ic != 0 ? ic : R.drawable.wi_star8);
            }
        } else if (type == SMALL) {
            v.setImageViewBitmap(R.id.w_ring, ring(ctx, done, total));
            v.setTextViewText(R.id.w_streak, streak > 0 ? ("سلسلة " + streak) : (total == 0 ? "لا تحديات اليوم" : "إنجاز اليوم"));
        } else if (type == OCCASION) {
            v.setImageViewBitmap(R.id.w_moon, moon(ctx, hday, 58));
            JSONArray ev = o == null ? null : o.optJSONArray("ev");
            java.util.List<JSONObject> up = new java.util.ArrayList<>();
            if (ev != null) for (int i = 0; i < ev.length(); i++) { JSONObject e = ev.optJSONObject(i); if (e != null && daysUntil(e.optString("k")) >= 0) up.add(e); }
            v.setTextViewText(R.id.w_lbl, lbl(L, "next", "المناسبة القادمة"));
            if (up.isEmpty()) {
                v.setTextViewText(R.id.w_ev, phaseName(hday, L));
                v.setTextViewText(R.id.w_sub, (hi != null ? (hday + " " + hi[2]) : hd));
                v.setTextViewText(R.id.w_days, ""); v.setTextViewText(R.id.w_dayl, "");
            } else {
                JSONObject e0 = up.get(0); long dl = daysUntil(e0.optString("k"));
                v.setTextViewText(R.id.w_ev, e0.optString("n"));
                v.setTextViewText(R.id.w_sub, phaseName(hday, L) + " · " + (hi != null ? (hday + " " + hi[2]) : hd));
                if (dl == 0) { v.setTextViewText(R.id.w_days, lbl(L, "today", "اليوم")); v.setTextViewText(R.id.w_dayl, ""); }
                else { v.setTextViewText(R.id.w_days, String.valueOf(dl)); v.setTextViewText(R.id.w_dayl, lbl(L, "days", "يومًا")); }
            }
            int[] es = {R.id.w_e1, R.id.w_e2, R.id.w_e3};
            for (int i = 0; i < 3; i++) {
                JSONObject e = i + 1 < up.size() ? up.get(i + 1) : null;
                v.setTextViewText(es[i], e == null ? "" : (e.optString("n") + "\n" + daysUntil(e.optString("k")) + " " + lbl(L, "days", "يومًا")));
            }
        } else if (type == MOON) {
            v.setTextViewText(R.id.w_date, hi != null ? (hday + " " + hi[2]) : hd);
            v.setImageViewBitmap(R.id.w_moon, moon(ctx, hday, 70));
            v.setTextViewText(R.id.w_phase, phaseName(hday, L));
            String w;
            if (hday >= 13 && hday <= 15) w = lbl(L, "wnow", "من الأيام البيض");
            else { int dd = hday < 13 ? 13 - hday : (hlen - hday) + 13; w = lbl(L, "win", "الأيام البيض بعد %d").replace("%d", String.valueOf(dd)); }
            v.setTextViewText(R.id.w_white, w);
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
