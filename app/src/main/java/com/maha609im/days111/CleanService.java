package com.maha609im.days111;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the scrollable widget: notes card, the Clean challenge card, and the urge button. */
public class CleanService extends RemoteViewsService {

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent i) {
        return new Factory(getApplicationContext(), i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    static final int K_NOTES = 0, K_HERO = 1, K_URGE = 2, K_MSG = 3;

    static class Factory implements RemoteViewsFactory {
        final Context c;
        final int id;
        JSONObject j;
        final List<Integer> kinds = new ArrayList<Integer>();
        String msg = "";

        Factory(Context c, int id) {
            this.c = c;
            this.id = id;
        }

        @Override public void onCreate() { load(); }
        @Override public void onDataSetChanged() { load(); }
        @Override public void onDestroy() { }
        @Override public int getCount() { return kinds.size(); }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 4; }
        @Override public long getItemId(int p) { return p; }
        @Override public boolean hasStableIds() { return false; }

        void load() {
            j = CleanWidget.snap(c);
            kinds.clear();
            if (j == null) {
                msg = "Open the 111 Days app once to load your page.";
                kinds.add(K_MSG);
                return;
            }
            JSONArray ns = j.optJSONArray("notes");
            if (ns != null && ns.length() > 0) kinds.add(K_NOTES);
            if (j.optInt("on") == 1) {
                kinds.add(K_HERO);
                kinds.add(K_URGE);
            } else {
                msg = "No clean challenge is running. Start one in the app.";
                kinds.add(K_MSG);
            }
        }

        @Override
        public RemoteViews getViewAt(int pos) {
            try {
                int k = kinds.get(pos);
                if (k == K_NOTES) return notes();
                if (k == K_HERO) return hero();
                if (k == K_URGE) return urge();
            } catch (Exception e) {
                msg = "Open the 111 Days app to load your page.";
            }
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.item_msg);
            r.setTextViewText(R.id.mtxt, msg);
            r.setOnClickFillInIntent(R.id.mroot, new Intent().putExtra("t", "app"));
            return r;
        }

        // ------------------------------------------------------------ theme

        JSONObject th() {
            JSONObject t = j == null ? null : j.optJSONObject("th");
            return t == null ? new JSONObject() : t;
        }

        int[] widths() {
            Bundle o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id);
            float dens = c.getResources().getDisplayMetrics().density;
            int wdp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250);
            if (wdp < 100) wdp = 250;
            float sc = Math.min(1f, 900f / (wdp * dens));
            float px = dens * sc;
            // [item width px, hero inner width px, px per dp * 1000]
            return new int[]{Math.max(50, Math.round((wdp - 20) * px)), Math.max(50, Math.round((wdp - 20 - 32) * px)), Math.round(px * 1000)};
        }

        // ------------------------------------------------------------ notes

        RemoteViews notes() throws Exception {
            JSONObject th = th();
            int em = CleanWidget.col(th, "em", 0xFF3B82F6);
            int ink = CleanWidget.col(th, "ink", 0xFFEEF4F2);
            int mute = CleanWidget.col(th, "mute", 0xFF8A9A96);
            int bg = CleanWidget.col(th, "bg", 0xFF090B0F);
            int[] w = widths();
            float px = w[2] / 1000f;

            JSONArray ns = j.getJSONArray("notes");
            int n = ns.length();
            SharedPreferences sp = c.getSharedPreferences("w", Context.MODE_PRIVATE);
            int ni = ((sp.getInt("ni", 0) % n) + n) % n;
            boolean open = sp.getBoolean("open", false);
            JSONObject nt = ns.getJSONObject(ni);
            int nc = CleanWidget.col(nt, "c", em);

            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.item_notes);
            r.setTextColor(R.id.noteHd, mute);
            r.setInt(R.id.wbg, "setColorFilter", CleanWidget.blend(bg, em, .16f));
            r.setTextColor(R.id.wtxt, em);
            r.setInt(R.id.nbg, "setColorFilter", CleanWidget.blend(bg, nc, .15f));
            r.setTextViewText(R.id.ntxt, noteText(nt.optJSONArray("b"), nc));
            r.setTextColor(R.id.ntxt, ink);
            r.setInt(R.id.ntxt, "setMaxLines", open ? 1000 : 5);
            r.setTextViewText(R.id.nmore, open ? "Show less" : "Tap to read");
            r.setTextColor(R.id.nmore, nc);

            if (n > 1) {
                r.setViewVisibility(R.id.dots, View.VISIBLE);
                int[] cols = new int[n];
                for (int i = 0; i < n; i++) cols[i] = CleanWidget.col(ns.getJSONObject(i), "c", em);
                r.setImageViewBitmap(R.id.dots, dotsBitmap(w[0], px, cols, ni, mute));
            } else {
                r.setViewVisibility(R.id.dots, View.GONE);
            }
            r.setOnClickFillInIntent(R.id.wbtn, new Intent().putExtra("t", "app"));
            r.setOnClickFillInIntent(R.id.ncard, new Intent().putExtra("t", "note"));
            r.setOnClickFillInIntent(R.id.dots, new Intent().putExtra("t", "next"));
            return r;
        }

        CharSequence noteText(JSONArray bl, int nc) {
            SpannableStringBuilder sb = new SpannableStringBuilder();
            if (bl == null) return sb;
            for (int i = 0; i < bl.length(); i++) {
                JSONObject b = bl.optJSONObject(i);
                if (b == null) continue;
                String k = b.optString("k"), t = b.optString("t");
                if (sb.length() > 0) sb.append("\n");
                int a = sb.length();
                if ("l".equals(k)) {
                    int num = b.optInt("n", 0);
                    String mk = num > 0 ? digits(num, b.optInt("bn") == 1) + "." : "•";
                    sb.append(mk).append("  ");
                    sb.setSpan(new ForegroundColorSpan(nc), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.append(t);
                } else {
                    sb.append(t);
                    if ("h".equals(k)) {
                        sb.setSpan(new ForegroundColorSpan(nc), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new RelativeSizeSpan(1.08f), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else if (b.optInt("b") == 1) {
                        sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
            return sb;
        }

        String digits(int n, boolean bn) {
            String s = String.valueOf(n);
            if (!bn) return s;
            StringBuilder o = new StringBuilder();
            for (int i = 0; i < s.length(); i++) o.append((char) ('০' + (s.charAt(i) - '0')));
            return o.toString();
        }

        Bitmap dotsBitmap(int wPx, float px, int[] cols, int on, int mute) {
            int h = Math.round(26 * px);
            Bitmap b = Bitmap.createBitmap(wPx, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            int n = cols.length;
            float total = (n - 1) * 14 * px + 26 * px;
            float x = (wPx - total) / 2f;
            for (int i = 0; i < n; i++) {
                float slot = (i == on ? 26 : 14) * px;
                float cx = x + slot / 2f, cy = h / 2f;
                p.setColor(cols[i]);
                if (i == on) {
                    p.setAlpha(255);
                    cv.drawRoundRect(new RectF(cx - 9 * px, cy - 3 * px, cx + 9 * px, cy + 3 * px), 3 * px, 3 * px, p);
                } else {
                    p.setAlpha(130);
                    cv.drawCircle(cx, cy, 3 * px, p);
                }
                x += slot;
            }
            return b;
        }

        // ------------------------------------------------------------ urge button

        RemoteViews urge() {
            JSONObject th = th();
            int em = CleanWidget.col(th, "em", 0xFF3B82F6);
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.item_urge);
            r.setInt(R.id.ubg, "setColorFilter", em);
            r.setTextColor(R.id.utxt, CleanWidget.col(th, "onem", 0xFFFFFFFF));
            r.setOnClickFillInIntent(R.id.uroot, new Intent().putExtra("t", "app"));
            return r;
        }

        // ------------------------------------------------------------ hero card

        RemoteViews hero() throws Exception {
            JSONObject th = th();
            int em = CleanWidget.col(th, "em", 0xFF3B82F6);
            int card = CleanWidget.col(th, "card", 0xFF0F131A);
            int ink = CleanWidget.col(th, "ink", 0xFFEEF4F2);
            int mute = CleanWidget.col(th, "mute", 0xFF8A9A96);
            int red = CleanWidget.col(th, "red", 0xFFEF4444);
            int bgc = CleanWidget.blend(card, em, .06f);
            int emptyC = CleanWidget.blend(bgc, em, .12f);
            int boxC = CleanWidget.blend(bgc, em, .10f);
            int[] w = widths();
            float px = w[2] / 1000f;
            int contentW = w[1];

            long now = System.currentTimeMillis();
            long s = j.getLong("s");
            long oMid = j.getLong("o");
            long tMid = j.optLong("t", 0);
            boolean hasT = tMid > 0;
            boolean future = s > now;
            int d = future ? 0 : (int) Math.max(0, (now - s) / CleanWidget.DAY);

            RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.item_hero);
            rv.setInt(R.id.hbg, "setColorFilter", bgc);

            rv.setTextViewText(R.id.num, String.valueOf(d));
            rv.setTextColor(R.id.num, ink);
            rv.setTextViewText(R.id.lbl, (d == 1 ? "day" : "days") + " clean");
            rv.setTextColor(R.id.lbl, mute);

            if (future) {
                rv.setViewVisibility(R.id.timer, View.GONE);
                rv.setViewVisibility(R.id.timerTxt, View.VISIBLE);
                rv.setTextViewText(R.id.timerTxt,
                        "Starts " + new SimpleDateFormat("d MMM, h:mm a", Locale.UK).format(s));
                rv.setTextColor(R.id.timerTxt, em);
            } else {
                long el = (now - s) % CleanWidget.DAY;
                String fmt = el < CleanWidget.HOUR ? "+ 00:%s" : el < 10 * CleanWidget.HOUR ? "+ 0%s" : "+ %s";
                rv.setViewVisibility(R.id.timerTxt, View.GONE);
                rv.setViewVisibility(R.id.timer, View.VISIBLE);
                rv.setChronometer(R.id.timer, SystemClock.elapsedRealtime() - el, fmt, true);
                rv.setTextColor(R.id.timer, em);
            }

            SimpleDateFormat df = new SimpleDateFormat("d MMM", Locale.UK);
            rv.setTextViewText(R.id.dl, hasT ? df.format(oMid) : "");
            rv.setTextViewText(R.id.dr, hasT ? df.format(tMid) : "");
            rv.setTextColor(R.id.dl, mute);
            rv.setTextColor(R.id.dr, mute);

            SpannableStringBuilder mid = new SpannableStringBuilder();
            if (hasT) {
                int total = (int) Math.round((tMid - oMid) / (double) CleanWidget.DAY) + 1;
                int idx = (int) Math.round((CleanWidget.mid(now) - oMid) / (double) CleanWidget.DAY) + 1;
                idx = Math.min(total, Math.max(0, idx));
                int left = Math.max(0, total - idx);
                if (future) {
                    int n = (int) Math.ceil((s - now) / (double) CleanWidget.DAY);
                    mid.append("Starts in " + n + " " + (n == 1 ? "day" : "days"));
                } else if (idx >= total && now >= tMid + CleanWidget.DAY) {
                    CleanWidget.bold(mid, "Challenge complete", ink);
                } else {
                    CleanWidget.bold(mid, "Day " + idx + " of " + total, ink);
                    mid.append(" · " + left + " " + (left == 1 ? "day" : "days") + " left");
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
                CleanWidget.bold(mid, "Next: " + nx + " " + (nx == 1 ? "day" : "days"), ink);
            }
            rv.setTextViewText(R.id.dm, mid);
            rv.setTextColor(R.id.dm, mute);

            String cells = j.optString("cells", "");
            for (int mode = 0; mode < 3; mode++) {
                rv.setImageViewBitmap(mode == 0 ? R.id.wall : mode == 1 ? R.id.wallA : R.id.wallB,
                        CleanWidget.wallBitmap(cells, j.optInt("cs", 15), contentW, px,
                                oMid, j.optLong("ts", now), now, em, emptyC, red, mode));
            }

            int best = Math.max(j.optInt("pb", 0), d);
            rv.setImageViewBitmap(R.id.stats, CleanWidget.statsBitmap(contentW, px, boxC, ink, mute,
                    new String[]{String.valueOf(j.optInt("n", 0)), String.valueOf(best), String.valueOf(j.optInt("u", 0))},
                    new String[]{"Slips", "Best run", "Urges won"}));

            rv.setOnClickFillInIntent(R.id.hroot, new Intent().putExtra("t", "app"));
            return rv;
        }
    }
}
