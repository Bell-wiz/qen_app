package et.bell.qen;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

/**
 * Read-only view of the calendars synced on the phone (Google Calendar and any others),
 * through Android's calendar provider. Nothing is written back.
 */
public final class GCal {
    private static final String PREFS = "settings";

    public static final class Ev {
        public long id, begin, end;
        public String title, where, calendar;
        public boolean allDay;
        public int color;
        public LocalDateTime start; // local start (all-day: midnight of its first day)
    }

    private GCal() {}

    /** The user turned it on and the phone allows it. */
    public static boolean on(Context c) {
        return wanted(c) && permitted(c);
    }

    public static boolean wanted(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("gcal", false);
    }

    public static void setWanted(Context c, boolean v) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("gcal", v).apply();
    }

    /** A calendar synced on the phone. */
    public static final class Cal {
        public long id;
        public String name, account;
        public int color;
    }

    /** Calendars the user switched off in ቀን. */
    public static Set<Long> hidden(Context c) {
        Set<Long> out = new HashSet<>();
        String s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("gcalHidden", "");
        for (String p : s.split(",")) {
            try { if (!p.isEmpty()) out.add(Long.parseLong(p)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    public static void setHidden(Context c, Set<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("gcalHidden", sb.toString()).apply();
    }

    /** Calendars shown in the phone's calendar app, by account. */
    public static List<Cal> calendars(Context c) {
        List<Cal> out = new ArrayList<>();
        if (!permitted(c)) return out;
        String[] cols = {
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR,
        };
        try (Cursor cur = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, cols,
                CalendarContract.Calendars.VISIBLE + "=1", null,
                CalendarContract.Calendars.ACCOUNT_NAME + "," + CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                Cal k = new Cal();
                k.id = cur.getLong(0);
                k.name = cur.isNull(1) ? "" : cur.getString(1);
                k.account = cur.isNull(2) ? "" : cur.getString(2);
                k.color = cur.isNull(3) ? 0xFF33B679 : (cur.getInt(3) | 0xFF000000);
                out.add(k);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
        }
        return out;
    }

    public static boolean permitted(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Events by day between a and b inclusive. A multi-day event is listed on each of its days. */
    public static Map<LocalDate, List<Ev>> between(Context c, LocalDate a, LocalDate b) {
        Map<LocalDate, List<Ev>> out = new HashMap<>();
        if (!on(c)) return out;
        ZoneId z = ZoneId.systemDefault();
        long from = a.minusDays(1).atStartOfDay(z).toInstant().toEpochMilli();
        long to = b.plusDays(2).atStartOfDay(z).toInstant().toEpochMilli();
        String[] cols = {
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.VISIBLE,
        };
        Set<Long> hide = hidden(c);
        Set<String> seen = new HashSet<>();
        ContentResolver cr = c.getContentResolver();
        try (Cursor cur = CalendarContract.Instances.query(cr, cols, from, to)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                if (hide.contains(cur.getLong(8)) || cur.getInt(9) == 0) continue;
                // The same event can come from two calendars (shared calendars, an account synced twice): show it once.
                String key = (cur.isNull(1) ? "" : cur.getString(1).trim().toLowerCase(java.util.Locale.ROOT))
                        + "|" + cur.getLong(2) + "|" + cur.getLong(3) + "|" + cur.getInt(4);
                if (!seen.add(key)) continue;
                Ev e = new Ev();
                e.id = cur.getLong(0);
                e.title = cur.isNull(1) ? "" : cur.getString(1);
                e.begin = cur.getLong(2);
                e.end = cur.getLong(3);
                e.allDay = cur.getInt(4) == 1;
                e.where = cur.isNull(5) ? "" : cur.getString(5);
                e.calendar = cur.isNull(6) ? "" : cur.getString(6);
                e.color = cur.isNull(7) ? 0xFF33B679 : (cur.getInt(7) | 0xFF000000);
                // All-day events are stored at UTC midnight; timed events are real instants.
                ZoneId ez = e.allDay ? ZoneOffset.UTC : z;
                e.start = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.begin), ez);
                LocalDate first = e.start.toLocalDate();
                long endMs = Math.max(e.begin, e.end - 1); // end is exclusive
                LocalDate last = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMs), ez).toLocalDate();
                if (last.isBefore(first)) last = first;
                for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
                    if (d.isBefore(a) || d.isAfter(b)) continue;
                    List<Ev> l = out.get(d);
                    if (l == null) out.put(d, l = new ArrayList<>());
                    l.add(e);
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
        }
        for (List<Ev> l : out.values()) {
            l.sort((x, y) -> {
                if (x.allDay != y.allDay) return x.allDay ? -1 : 1;
                return Long.compare(x.begin, y.begin);
            });
        }
        return out;
    }

    /** "All day" or "14:00–15:00 · ከቀኑ 8:00". */
    public static String when(Context c, Ev e) {
        if (e.allDay) return Ui.t(c, "ሙሉ ቀን", "All day");
        ZoneId z = ZoneId.systemDefault();
        LocalDateTime s = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.begin), z);
        LocalDateTime f = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.end), z);
        return String.format(java.util.Locale.ROOT, "%02d:%02d–%02d:%02d", s.getHour(), s.getMinute(), f.getHour(), f.getMinute())
                + " · " + Ui.ethTime(s.getHour(), s.getMinute());
    }

    /** Open the event in the phone's calendar app (Google Calendar). */
    public static Intent open(Ev e) {
        Uri u = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id);
        return new Intent(Intent.ACTION_VIEW, u)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end);
    }

    /** Open the calendar app on a day, to add an event there. */
    public static Intent openDay(LocalDate d) {
        long ms = d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Uri.Builder b = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
        ContentUris.appendId(b, ms);
        return new Intent(Intent.ACTION_VIEW, b.build());
    }
}
