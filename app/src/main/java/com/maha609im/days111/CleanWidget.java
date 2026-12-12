package com.maha609im.days111;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Home screen widget: the Clean challenge card, drawn from the data the website sends. */
public class CleanWidget extends AppWidgetProvider {

    static final String ACT = "com.maha609im.days111.REFRESH";
    static final String ACT_NOTE = "com.maha609im.days111.NEXT_NOTE";
    static final long DAY = 86400000L;
    static final long HOUR = 3600000L;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
        schedule(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        draw(c, m, id);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ACT_NOTE.equals(a)) {
            SharedPreferences sp = c.getSharedPreferences("w", Context.MODE_PRIVATE);
            sp.edit().putInt("ni", sp.getInt("ni", 0) + 1).apply();
            refreshAll(c);
            return;
        }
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

    // ---------------------------------------------------------------- drawing

    static void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_clean);
        rv.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        try {
            fill(c, m, id, rv);
        } catch (Exception e) {
            empty(rv, "Open the 111 Days app to load your counter.");
        }
        m.updateAppWidget(id, rv);
    }

    static void empty(RemoteViews rv, String msg) {
        rv.setViewVisibility(R.id.content, View.GONE);
        rv.setViewVisibility(R.id.empty, View.VISIBLE);
        rv.setTextViewText(R.id.empty, msg);
        int card = blend(0xFF0F131A, 0xFF3B82F6, .06f);
        rv.setImageViewBitmap(R.id.bg, cardBitmap(600, 500, card, 1f));
    }

    static void fill(Context c, AppWidgetManager m, int id, RemoteViews rv) throws Exception {
        String js = c.getSharedPreferences("w", Context.MODE_PRIVATE).getString("snap", null);
        if (js == null) {
            empty(rv, "Open the 111 Days app once to load your counter.");
            return;
        }
        JSONObject j = new JSONObject(js);
        if (j.optInt("on") != 1) {
            empty(rv, "No clean challenge is running. Start one in the app.");
            return;
        }

        Bundle o = m.getAppWidgetOptions(id);
        float dens = c.getResources().getDisplayMetrics().density;
        int wdp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250);
        int hdp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 260);
        if (wdp < 100) wdp = 250;
        if (hdp < 100) hdp = 260;
        float sc = Math.min(1f, 900f / (wdp * dens));
        float px = dens * sc; // bitmap pixels per dp
        int W = Math.round(wdp * px), H = Math.round(hdp * px);
        int contentW = Math.max(50, W - Math.round(32 * px));

        JSONObject th = j.optJSONObject("th");
        if (th == null) th = new JSONObject();
        int em = col(th, "em", 0xFF3B82F6);
        int card = col(th, "card", 0xFF0F131A);
        int ink = col(th, "ink", 0xFFEEF4F2);
        int mute = col(th, "mute", 0xFF8A9A96);
        int red = col(th, "red", 0xFFEF4444);
        int bgc = blend(card, em, .06f);
        int emptyC = blend(bgc, em, .12f);
        int boxC = blend(bgc, em, .10f);

        long now = System.currentTimeMillis();
        long s = j.getLong("s");
        long oMid = j.getLong("o");
        long tMid = j.optLong("t", 0);
        boolean hasT = tMid > 0;
        boolean future = s > now;
        int d = future ? 0 : (int) Math.max(0, (now - s) / DAY);

        rv.setViewVisibility(R.id.content, View.VISIBLE);
        rv.setViewVisibility(R.id.empty, View.GONE);

        // notes to myself: one note at a time, tap the note to see the next
        JSONArray notes = j.optJSONArray("notes");
        if (notes != null && notes.length() > 0) {
            int ni = c.getSharedPreferences("w", Context.MODE_PRIVATE).getInt("ni", 0) % notes.length();
            JSONObject nt = notes.getJSONObject(ni);
            rv.setViewVisibility(R.id.noteBox, View.VISIBLE);
            rv.setTextViewText(R.id.noteTxt, nt.optString("h"));
            rv.setTextColor(R.id.noteTxt, ink);
            rv.setTextViewText(R.id.noteCnt, notes.length() > 1 ? (ni + 1) + " / " + notes.length() + " \u00b7 tap for next" : "");
            rv.setInt(R.id.noteBar, "setBackgroundColor", col(nt, "c", em));
            rv.setInt(R.id.noteBg, "setColorFilter", blend(bgc, em, .12f));
            rv.setOnClickPendingIntent(R.id.noteBox, PendingIntent.getBroadcast(c, 2,
                    new Intent(c, CleanWidget.class).setAction(ACT_NOTE),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            rv.setViewVisibility(R.id.noteBox, View.GONE);
        }
        rv.setImageViewBitmap(R.id.bg, cardBitmap(W, H, bgc, px));

        // big number + label
        rv.setTextViewText(R.id.num, String.valueOf(d));
        rv.setTextColor(R.id.num, ink);
        rv.setTextViewText(R.id.lbl, (d == 1 ? "day" : "days") + " clean");
        rv.setTextColor(R.id.lbl, mute);

        // live timer: a Chronometer ticks by itself, no updates needed
        if (future) {
            rv.setViewVisibility(R.id.timer, View.GONE);
            rv.setViewVisibility(R.id.timerTxt, View.VISIBLE);
            rv.setTextViewText(R.id.timerTxt,
                    "Starts " + new SimpleDateFormat("d MMM, h:mm a", Locale.UK).format(s));
            rv.setTextColor(R.id.timerTxt, em);
        } else {
            long el = (now - s) % DAY;
            String fmt = el < HOUR ? "+ 00:%s" : el < 10 * HOUR ? "+ 0%s" : "+ %s";
            rv.setViewVisibility(R.id.timerTxt, View.GONE);
            rv.setViewVisibility(R.id.timer, View.VISIBLE);
            rv.setChronometer(R.id.timer, SystemClock.elapsedRealtime() - el, fmt, true);
            rv.setTextColor(R.id.timer, em);
        }

        // dates row
        SimpleDateFormat df = new SimpleDateFormat("d MMM", Locale.UK);
        rv.setTextViewText(R.id.dl, hasT ? df.format(oMid) : "");
        rv.setTextViewText(R.id.dr, hasT ? df.format(tMid) : "");
        rv.setTextColor(R.id.dl, mute);
        rv.setTextColor(R.id.dr, mute);

        SpannableStringBuilder mid = new SpannableStringBuilder();
        if (hasT) {
            int total = (int) Math.round((tMid - oMid) / (double) DAY) + 1;
            int idx = (int) Math.round((mid(now) - oMid) / (double) DAY) + 1;
            idx = Math.min(total, Math.max(0, idx));
            int left = Math.max(0, total - idx);
            if (future) {
                int n = (int) Math.ceil((s - now) / (double) DAY);
                mid.append("Starts in " + n + " " + (n == 1 ? "day" : "days"));
            } else if (idx >= total && now >= tMid + DAY) {
                bold(mid, "Challenge complete", ink);
            } else {
                bold(mid, "Day " + idx + " of " + total, ink);
                mid.append(" \u00b7 " + left + " " + (left == 1 ? "day" : "days") + " left");
            }
        } else {
            int nx = d + 365;
            JSONArray ms = j.optJSONArray("ms");
            if (ms != null) {
                for (int i = 0; i < ms.length(); i++) {
                    if (ms.getInt(i) > d) {
                        nx = ms.getInt(i);
                        break;
                    }
                }
            }
            bold(mid, "Next: " + nx + " " + (nx == 1 ? "day" : "days"), ink);
        }
        rv.setTextViewText(R.id.dm, mid);
        rv.setTextColor(R.id.dm, mute);

        // dot wall
        String cells = j.optString("cells", "");
        // static wall (today's cell left empty) + two overlay frames of today's cell that fade into each other
        for (int mode = 0; mode < 3; mode++) {
            rv.setImageViewBitmap(mode == 0 ? R.id.wall : mode == 1 ? R.id.wallA : R.id.wallB,
                    wallBitmap(cells, j.optInt("cs", 15), contentW, px,
                            oMid, j.optLong("ts", now), now, em, emptyC, red, mode));
        }

        // stats row
        int best = Math.max(j.optInt("pb", 0), d);
        rv.setImageViewBitmap(R.id.stats, statsBitmap(contentW, px, boxC, ink, mute,
                new String[]{String.valueOf(j.optInt("n", 0)), String.valueOf(best), String.valueOf(j.optInt("u", 0))},
                new String[]{"Slips", "Best run", "Urges won"}));
    }

    static void bold(SpannableStringBuilder sb, String t, int color) {
        int a = sb.length();
        sb.append(t);
        sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length(), 0);
        sb.setSpan(new ForegroundColorSpan(color), a, sb.length(), 0);
    }

    // ---------------------------------------------------------------- bitmaps

    static Bitmap cardBitmap(int w, int h, int color, float px) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawPath(roundPath(new RectF(0, 0, w, h), 34 * px, 8 * px, 34 * px, 8 * px), p);
        return b;
    }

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
