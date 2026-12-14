package et.bell.qen;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.widget.RemoteViews;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/** Today's Ethiopian date on the home-screen widget and in the status bar, refreshed just after midnight. */
public final class Today {
    private static final String CHANNEL = "today";
    private static final int NOTIFY_ID = 1;
    private static final String PREFS = "settings";

    private Today() {}

    public static boolean statusBar(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("statusDate", false);
    }

    public static void setStatusBar(Context c, boolean v) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("statusDate", v).apply();
        refresh(c);
    }

    /** Update everything that shows today's date, and set the next midnight refresh. */
    public static void refresh(Context c) {
        try { updateWidgets(c); } catch (Throwable ignored) {}
        try { updateNotification(c); } catch (Throwable ignored) {}
        scheduleMidnight(c);
    }

    // ---- Midnight tick ----

    private static void scheduleMidnight(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5_000L;
        PendingIntent pi = PendingIntent.getBroadcast(c, 2, new Intent(c, TickReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (Alarms.canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
    }

    // ---- Text ----

    static String ethLine(Context c, LocalDate d) {
        EthDate e = EthDate.of(d);
        return EthDate.dayName(d) + "፣ " + e.monthAm() + " " + Ui.num(c, e.day) + " ቀን " + Ui.num(c, e.year);
    }

    /** Both dates as dd/mm/yyyy: "05/04/2019 ዓ.ም. · 14/12/2026 እ.ኤ.አ." */
    static String numeric(Context c, LocalDate d) {
        EthDate e = EthDate.of(d);
        String eth = String.format(Locale.ROOT, "%02d/%02d/%04d", e.day, e.month, e.year);
        String greg = String.format(Locale.ROOT, "%02d/%02d/%04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
        return eth + Ui.t(c, " ዓ.ም. · ", " E.C. · ") + greg + Ui.t(c, " እ.ኤ.አ.", " G.C.");
    }

    /** Today's holidays and fast, if any. */
    static String note(Context c, LocalDate d) {
        StringBuilder sb = new StringBuilder();
        List<Holidays.Event> ev = Holidays.on(d);
        for (Holidays.Event h : ev) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(Ui.amharic(c) ? h.am : h.en);
        }
        String[] f = Holidays.fast(d);
        if (f != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(Ui.t(c, f[0], f[1]));
        }
        return sb.toString();
    }

    /** Ethiopian clock time is local time minus six hours. */
    static String ethZone() {
        int secs = ZoneId.systemDefault().getRules().getOffset(Instant.now()).getTotalSeconds() - 6 * 3600;
        int h = Math.abs(secs) / 3600, m = Math.abs(secs) % 3600 / 60;
        return String.format(Locale.ROOT, "GMT%s%02d:%02d", secs < 0 ? "-" : "+", h, m);
    }

    // ---- Widget ----

    static void updateWidgets(Context c) {
        AppWidgetManager wm = AppWidgetManager.getInstance(c);
        int[] ids = wm.getAppWidgetIds(new ComponentName(c, DateWidget.class));
        if (ids == null || ids.length == 0) return;
        LocalDate d = LocalDate.now();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_date);
        v.setTextViewText(R.id.w_eth, ethLine(c, d));
        v.setTextViewText(R.id.w_greg, numeric(c, d));
        v.setString(R.id.w_ethtime, "setTimeZone", ethZone());
        String n = note(c, d);
        v.setTextViewText(R.id.w_note, n);
        v.setViewVisibility(R.id.w_note, n.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 3, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        wm.updateAppWidget(ids, v);
    }

    // ---- Status bar ----

    static void updateNotification(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (!statusBar(c) || !Alarms.allowed(c)) {
            nm.cancel(NOTIFY_ID);
            return;
        }
        // Low importance: icon in the status bar, no sound, no pop-up.
        NotificationChannel ch = new NotificationChannel(CHANNEL, Ui.t(c, "የዛሬ ቀን", "Today's date"), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);

        LocalDate d = LocalDate.now();
        EthDate e = EthDate.of(d);
        String n = note(c, d);
        String text = Ui.gregorian(d) + (n.isEmpty() ? "" : "\n" + n);
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Notification notif = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(dayIcon(c, e.monthAm().substring(0, Math.min(2, e.monthAm().length())), Ui.num(c, e.day)))
                .setContentTitle(ethLine(c, d))
                .setContentText(Ui.gregorian(d) + (n.isEmpty() ? "" : " · " + n))
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(c, 4, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
        try {
            nm.notify(NOTIFY_ID, notif);
        } catch (SecurityException ignored) {
        }
    }

    /** Status-bar icon: first two letters of the month on top, the day number below (e.g. ታኅ over ፪). */
    private static Icon dayIcon(Context c, String month, String day) {
        int size = (int) (24 * c.getResources().getDisplayMetrics().density);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        // Top 42%: month; bottom 58%: day
        drawFit(cv, p, month, 0, size * 0.42f, size);
        drawFit(cv, p, day, size * 0.44f, size, size);
        return Icon.createWithBitmap(b);
    }

    /** Draw s centred in the band top..bottom, as large as fits the width. */
    private static void drawFit(Canvas cv, Paint p, String s, float top, float bottom, int width) {
        float h = bottom - top;
        float ts = h * 1.3f;
        p.setTextSize(ts);
        Rect r = new Rect();
        p.getTextBounds(s, 0, s.length(), r);
        float scale = Math.min(width * 0.98f / Math.max(1, r.width()), h * 0.98f / Math.max(1, r.height()));
        p.setTextSize(ts * scale);
        p.getTextBounds(s, 0, s.length(), r);
        cv.drawText(s, width / 2f, (top + bottom) / 2f - r.exactCenterY(), p);
    }
}
