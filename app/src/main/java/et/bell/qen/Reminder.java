package et.bell.qen;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** A reminder set on an Ethiopian date: once, every Ethiopian month, or every Ethiopian year. */
public final class Reminder {
    public static final int ONCE = 0, MONTHLY = 1, YEARLY = 2;

    public long id;
    public String title = "";
    public String note = "";
    public int year, month, day;   // Ethiopian date (year and month unused for MONTHLY after the start)
    public int repeat = ONCE;
    public int hour = 8, minute = 0;
    public boolean dayBefore;

    /** Gregorian dates this reminder falls on between a and b, inclusive. */
    public List<LocalDate> occurrences(LocalDate a, LocalDate b) {
        List<LocalDate> out = new ArrayList<>();
        int y0 = EthDate.of(a).year, y1 = EthDate.of(b).year;
        LocalDate start = EthDate.toGregorian(year, month, Math.min(day, EthDate.daysInMonth(year, month)));
        for (int y = y0; y <= y1; y++) {
            if (repeat == ONCE && y != year) continue;
            for (int m = 1; m <= 13; m++) {
                if (repeat != MONTHLY && m != month) continue;
                if (day > EthDate.daysInMonth(y, m)) continue; // e.g. day 30 skips Pagume; Pagume 6 only in leap years
                LocalDate g = EthDate.toGregorian(y, m, day);
                if (g.isBefore(a) || g.isAfter(b) || g.isBefore(start)) continue;
                out.add(g);
            }
        }
        return out;
    }

    /** Alert times (epoch ms) between fromMs (exclusive) and toMs (inclusive), with whether each is the day-before alert. */
    public List<long[]> alerts(long fromMs, long toMs) {
        ZoneId z = ZoneId.systemDefault();
        LocalDate a = LocalDate.ofEpochDay(Math.floorDiv(fromMs, 86_400_000L)).minusDays(2);
        LocalDate b = LocalDate.ofEpochDay(Math.floorDiv(toMs, 86_400_000L)).plusDays(2);
        List<long[]> out = new ArrayList<>();
        for (LocalDate d : occurrences(a, b)) {
            long on = LocalDateTime.of(d, java.time.LocalTime.of(hour, minute)).atZone(z).toInstant().toEpochMilli();
            if (on > fromMs && on <= toMs) out.add(new long[]{on, 0, d.toEpochDay()});
            if (dayBefore) {
                long before = LocalDateTime.of(d.minusDays(1), java.time.LocalTime.of(hour, minute)).atZone(z).toInstant().toEpochMilli();
                if (before > fromMs && before <= toMs) out.add(new long[]{before, 1, d.toEpochDay()});
            }
        }
        return out;
    }

    /** Next date on or after today, or null if it has passed. */
    public LocalDate next(LocalDate today) {
        List<LocalDate> o = occurrences(today, today.plusYears(repeat == YEARLY ? 9 : 2));
        return o.isEmpty() ? null : o.get(0);
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("title", title).put("note", note)
                .put("y", year).put("m", month).put("d", day)
                .put("repeat", repeat).put("h", hour).put("min", minute).put("before", dayBefore);
        return o;
    }

    static Reminder fromJson(JSONObject o) {
        Reminder r = new Reminder();
        r.id = o.optLong("id");
        r.title = o.optString("title");
        r.note = o.optString("note");
        r.year = o.optInt("y");
        r.month = o.optInt("m", 1);
        r.day = o.optInt("d", 1);
        r.repeat = o.optInt("repeat");
        r.hour = o.optInt("h", 8);
        r.minute = o.optInt("min");
        r.dayBefore = o.optBoolean("before");
        return r;
    }

    static String toJson(List<Reminder> list) {
        JSONArray a = new JSONArray();
        for (Reminder r : list) {
            try { a.put(r.toJson()); } catch (JSONException ignored) {}
        }
        return a.toString();
    }

    static List<Reminder> fromJson(String s) {
        List<Reminder> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) out.add(fromJson(a.getJSONObject(i)));
        } catch (JSONException ignored) {}
        return out;
    }
}
