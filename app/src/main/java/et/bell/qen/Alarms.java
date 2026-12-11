package et.bell.qen;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Reminder storage and on-phone alarms. No internet, no account. */
public final class Alarms {
    private static final String PREFS = "reminders";
    private static final String CHANNEL = "reminders";
    private static final long DAY = 86_400_000L;

    private Alarms() {}

    // ---- Storage ----

    public static synchronized List<Reminder> load(Context c) {
        return Reminder.fromJson(prefs(c).getString("list", "[]"));
    }

    public static synchronized void save(Context c, List<Reminder> list) {
        prefs(c).edit().putString("list", Reminder.toJson(list)).commit();
        schedule(c);
    }

    public static synchronized void put(Context c, Reminder r) {
        List<Reminder> list = load(c);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == r.id) { list.set(i, r); found = true; }
        }
        if (!found) {
            r.id = System.currentTimeMillis();
            list.add(r);
        }
        save(c, list);
    }

    public static synchronized void delete(Context c, long id) {
        List<Reminder> list = load(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        save(c, list);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- Alarms ----

    /** Set the alarm for the next alert. Called after every change, after each alarm, on reboot and after updates. */
    public static void schedule(Context c) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        if (sp.getLong("lastFired", 0) == 0) sp.edit().putLong("lastFired", now).commit();

        long next = Long.MAX_VALUE;
        for (Reminder r : load(c)) {
            for (long[] a : r.alerts(now, now + 400 * DAY)) next = Math.min(next, a[0]);
            if (next == Long.MAX_VALUE && r.repeat == Reminder.YEARLY) {
                for (long[] a : r.alerts(now, now + 3000 * DAY)) next = Math.min(next, a[0]);
            }
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = alarmIntent(c);
        am.cancel(pi);
        if (next == Long.MAX_VALUE) return;
        if (canExact(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        }
    }

    public static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Show every alert that came due since the last check (up to a day back, so a phone that was off catches up). */
    public static void fire(Context c) {
        SharedPreferences sp = prefs(c);
        long now = System.currentTimeMillis();
        long from = Math.max(sp.getLong("lastFired", now - DAY), now - DAY);
        long to = now + 60_000L;
        sp.edit().putLong("lastFired", to).commit();
        for (Reminder r : load(c)) {
            for (long[] a : r.alerts(from, to)) post(c, r, a[1] == 1, LocalDate.ofEpochDay(a[2]));
        }
    }

    // ---- Notifications ----

    public static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, Ui.t(c, "ማስታወሻዎች", "Reminders"), NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(ch);
    }

    public static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    private static void post(Context c, Reminder r, boolean before, LocalDate date) {
        if (!allowed(c)) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        ensureChannel(c);
        EthDate e = EthDate.of(date);
        String when = before ? Ui.t(c, "ነገ፣ ", "Tomorrow, ") : Ui.t(c, "ዛሬ፣ ", "Today, ");
        String text = when + EthDate.dayName(date) + " " + e.format(false);
        if (!r.note.isEmpty()) text += "\n" + r.note;

        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(r.title.isEmpty() ? Ui.t(c, "ማስታወሻ", "Reminder") : r.title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify((int) (r.id % 100000) * 2 + (before ? 1 : 0), n);
        } catch (SecurityException ignored) {
        }
    }

    /** Next upcoming reminders, soonest first. */
    public static List<Reminder> sorted(Context c) {
        List<Reminder> list = new ArrayList<>(load(c));
        LocalDate today = LocalDate.now();
        list.sort((a, b) -> {
            LocalDate x = a.next(today), y = b.next(today);
            if (x == null && y == null) return Long.compare(b.id, a.id);
            if (x == null) return 1;
            if (y == null) return -1;
            int k = x.compareTo(y);
            return k != 0 ? k : Integer.compare(a.hour * 60 + a.minute, b.hour * 60 + b.minute);
        });
        return list;
    }
}
