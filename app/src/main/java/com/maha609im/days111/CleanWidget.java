package com.maha609im.days111;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;

/** Home screen widget: the Clean challenge page (notes, day wall card, urge button) as a scrollable list. */
public class CleanWidget extends AppWidgetProvider {

    static final String ACT = "com.maha609im.days111.REFRESH";
    static final long DAY = 86400000L;
    static final long HOUR = 3600000L;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
        schedule(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) {
        draw(c, m, id);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ACT.equals(a)
                || Intent.ACTION_DATE_CHANGED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            refreshAll(c);
        }
    }

    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, CleanWidget.class));
        for (int id : ids) draw(c, m, id);
        schedule(c);
    }

    /** The data the website last sent, or null. */
    static JSONObject snap(Context c) {
        try {
            String js = c.getSharedPreferences("w", Context.MODE_PRIVATE).getString("snap", null);
            return js == null ? null : new JSONObject(js);
        } catch (Exception e) {
            return null;
        }
    }

    static void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_clean);
        Intent si = new Intent(c, CleanService.class);
        si.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        si.setData(Uri.parse(si.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.list, si);

        Intent ti = new Intent(c, TapActivity.class);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        rv.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(c, 0, ti, fl));

        JSONObject j = snap(c);
        JSONObject th = j == null ? null : j.optJSONObject("th");
        if (th == null) th = new JSONObject();
        rv.setInt(R.id.bg, "setColorFilter", col(th, "bg", 0xFF090B0F));

        m.updateAppWidget(id, rv);
        m.notifyAppWidgetViewDataChanged(id, R.id.list);
    }

    static void bold(SpannableStringBuilder sb, String t, int color) {
        int a = sb.length();
        sb.append(t);
        sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length(), 0);
        sb.setSpan(new ForegroundColorSpan(color), a, sb.length(), 0);
    }

    // ---------------------------------------------------------------- bitmaps

    /** radii in CSS order: top-left, top-right, bottom-right, bottom-left */
    static Path roundPath(RectF r, float tl, float tr, float br, float bl) {
        Path path = new Path();
        path.addRoundRect(r, new float[]{tl, tl, tr, tr, br, br, bl, bl}, Path.Direction.CW);
        return path;
    }

    static Bitmap wallBitmap(String cells, int csDp, int wPx, float px, long oMid, long ts,
                             long now, int em, int emptyC, int red, int mode) {
        float gap = 4 * px;
        float cs = csDp * px;
        int cols = Math.max(1, (int) Math.floor((wPx + gap) / (cs + gap)));
        float cell = (wPx - gap * (cols - 1)) / cols;
        int n = Math.max(1, cells.length());
        int rows = (n + cols - 1) / cols;
        int h = Math.max(1, Math.round(rows * cell + (rows - 1) * gap));
        Bitmap b = Bitmap.createBitmap(wPx, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(oMid);
        long today = mid(now);
        long snap = mid(ts);
        RectF r = new RectF();

        for (int i = 0; i < cells.length(); i++) {
            long t0 = k.getTimeInMillis();
            k.add(Calendar.DAY_OF_MONTH, 1);
            char ch = cells.charAt(i);
            int color;
            if (ch == 'x') color = red;                      // slip
            else if (t0 > now) color = emptyC;               // still ahead
            else if (t0 == today) color = em;                // today
            else if (ch == 'k' || t0 >= snap) color = em;    // clean day (or became past since last sync)
            else color = emptyC;                             // outside the run
            float left = (i % cols) * (cell + gap);
            float top = (i / cols) * (cell + gap);
            boolean isToday = t0 == today && ch != 'x' && t0 <= now;
            if (mode == 0 && isToday) color = emptyC;        // base layer: today's cell is drawn by the overlay
            if (mode != 0 && !isToday) continue;             // overlay layers: only today's cell
            r.set(left, top, left + cell, top + cell);
            if (mode == 2) {                                  // dim, slightly smaller frame (the "breath")
                float in = cell * .09f;
                r.inset(in, in);
                color = blend(emptyC, em, .45f);
            }
            p.setColor(color);
            cv.drawPath(roundPath(r, cell * .35f, cell * .12f, cell * .35f, cell * .12f), p);
        }
        return b;
    }

    static Bitmap statsBitmap(int wPx, float px, int boxColor, int ink, int mute,
                              String[] nums, String[] labels) {
        float gap = 8 * px;
        float bw = (wPx - gap * 2) / 3f;
        int h = Math.round(58 * px);
        Bitmap b = Bitmap.createBitmap(wPx, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint tn = new Paint(Paint.ANTI_ALIAS_FLAG);
        tn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tn.setTextSize(21 * px);
        tn.setColor(ink);
        tn.setTextAlign(Paint.Align.CENTER);
        Paint tl = new Paint(Paint.ANTI_ALIAS_FLAG);
        tl.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        tl.setTextSize(11.5f * px);
        tl.setColor(mute);
        tl.setTextAlign(Paint.Align.CENTER);
        RectF r = new RectF();
        for (int i = 0; i < 3; i++) {
            float left = i * (bw + gap);
            r.set(left, 0, left + bw, h);
            p.setColor(boxColor);
            cv.drawPath(roundPath(r, 16 * px, 5 * px, 16 * px, 5 * px), p);
            cv.drawText(nums[i], left + bw / 2f, 26 * px, tn);
            cv.drawText(labels[i], left + bw / 2f, 46 * px, tl);
        }
        return b;
    }

    // ---------------------------------------------------------------- helpers

    static long mid(long t) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(t);
        k.set(Calendar.HOUR_OF_DAY, 0);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }

    static int blend(int base, int top, float a) {
        int r = Math.round(Color.red(base) * (1 - a) + Color.red(top) * a);
        int g = Math.round(Color.green(base) * (1 - a) + Color.green(top) * a);
        int bl = Math.round(Color.blue(base) * (1 - a) + Color.blue(top) * a);
        return Color.rgb(r, g, bl);
    }

    static int col(JSONObject th, String key, int def) {
        try {
            return Color.parseColor(th.optString(key).trim());
        } catch (Exception e) {
            return def;
        }
    }

    // ---------------------------------------------------------------- refresh alarm

    /** Wakes the widget at the next moment something visible must change (hour marks of the timer, day change). */
    static void schedule(Context c) {
        try {
            long now = System.currentTimeMillis();
            long next = mid(now) + DAY;
            String js = c.getSharedPreferences("w", Context.MODE_PRIVATE).getString("snap", null);
            if (js != null) {
                JSONObject j = new JSONObject(js);
                if (j.optInt("on") == 1) {
                    long s = j.getLong("s");
                    if (s > now) {
                        next = Math.min(next, s);
                    } else {
                        long el = (now - s) % DAY;
                        long base = now - el;
                        long mark = el < HOUR ? base + HOUR : el < 10 * HOUR ? base + 10 * HOUR : base + DAY;
                        next = Math.min(next, mark);
                    }
                }
            }
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 1,
                    new Intent(c, CleanWidget.class).setAction(ACT),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            am.setAndAllowWhileIdle(AlarmManager.RTC, next + 2000, pi);
        } catch (Exception ignored) {
        }
    }
}
