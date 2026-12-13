package et.bell.qen;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Minimal iCalendar (.ics) reader: the VEVENT fields a calendar view needs. */
public final class Ics {
    public static final class Event {
        public String uid = "", title = "", where = "", url = "", description = "";
        public LocalDateTime start, end; // local (phone) time
        public boolean allDay;
        public String feed = "";
        public int color;

        public LocalDate startDate() {
            return start.toLocalDate();
        }

        /** Last day the event covers (DTEND is exclusive). */
        public LocalDate lastDate() {
            if (end == null || !end.isAfter(start)) return startDate();
            LocalDateTime e = end.minusSeconds(1);
            LocalDate d = e.toLocalDate();
            return d.isBefore(startDate()) ? startDate() : d;
        }

        /** "All day", "Dec 3 – Dec 6", or "17:00–22:00 · ከቀኑ 11:00". */
        public String when(android.content.Context c) {
            String range = "";
            if (!lastDate().equals(startDate()))
                range = Ui.gregorianShort(startDate()) + " – " + Ui.gregorianShort(lastDate()) + (allDay ? "" : " · ");
            if (allDay) return range.isEmpty() ? Ui.t(c, "ሙሉ ቀን", "All day") : range;
            String t = String.format(Locale.ROOT, "%02d:%02d", start.getHour(), start.getMinute());
            if (end != null && end.toLocalDate().equals(start.toLocalDate()))
                t += String.format(Locale.ROOT, "–%02d:%02d", end.getHour(), end.getMinute());
            return range + t + " · " + Ui.ethTime(start.getHour(), start.getMinute());
        }
    }

    private Ics() {}

    public static List<Event> parse(String text) {
        List<Event> out = new ArrayList<>();
        // Unfold: a line starting with space or tab continues the previous one.
        String unfolded = text.replace("\r\n", "\n").replace("\r", "\n").replaceAll("\n[ \t]", "");
        Event cur = null;
        int depth = 0; // skip VALARM etc. inside VEVENT
        for (String line : unfolded.split("\n")) {
            if (line.equals("BEGIN:VEVENT")) { cur = new Event(); depth = 0; continue; }
            if (cur == null) continue;
            if (line.startsWith("BEGIN:")) { depth++; continue; }
            if (line.startsWith("END:") && depth > 0) { depth--; continue; }
            if (line.equals("END:VEVENT")) {
                if (cur.start != null) {
                    if (cur.end == null) cur.end = cur.allDay ? cur.start.plusDays(1) : cur.start;
                    out.add(cur);
                }
                cur = null;
                continue;
            }
            if (depth > 0) continue;
            int colon = colonIndex(line);
            if (colon < 0) continue;
            String head = line.substring(0, colon), value = line.substring(colon + 1);
            String name = head, params = "";
            int semi = head.indexOf(';');
            if (semi >= 0) { name = head.substring(0, semi); params = head.substring(semi + 1); }
            switch (name.toUpperCase(Locale.ROOT)) {
                case "SUMMARY": cur.title = unescape(value); break;
                case "LOCATION": cur.where = unescape(value); break;
                case "URL": cur.url = value.trim(); break;
                case "UID": cur.uid = value.trim(); break;
                case "DESCRIPTION": cur.description = unescape(value); break;
                case "DTSTART": {
                    boolean dateOnly = params.toUpperCase(Locale.ROOT).contains("VALUE=DATE") && !params.toUpperCase(Locale.ROOT).contains("VALUE=DATE-TIME")
                            || value.trim().length() == 8;
                    cur.allDay = dateOnly;
                    cur.start = time(value, params, dateOnly);
                    break;
                }
                case "DTEND": {
                    boolean dateOnly = value.trim().length() == 8;
                    cur.end = time(value, params, dateOnly);
                    break;
                }
                default:
            }
        }
        return out;
    }

    /** The colon that ends the property name and parameters (parameters may hold quoted colons). */
    private static int colonIndex(String line) {
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') quoted = !quoted;
            else if (ch == ':' && !quoted) return i;
        }
        return -1;
    }

    private static LocalDateTime time(String value, String params, boolean dateOnly) {
        String v = value.trim();
        try {
            if (dateOnly) return LocalDate.parse(v.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay();
            boolean utc = v.endsWith("Z");
            if (utc) v = v.substring(0, v.length() - 1);
            LocalDateTime t = LocalDateTime.parse(v.length() == 13 ? v + "00" : v.substring(0, 15),
                    DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.ROOT));
            ZoneId src = null;
            if (utc) src = ZoneOffset.UTC;
            else {
                String tzid = param(params, "TZID");
                if (tzid != null) {
                    try { src = ZoneId.of(tzid.replace("\"", "")); } catch (Exception ignored) {}
                }
            }
            if (src == null) return t; // floating time: as written
            return t.atZone(src).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception e) {
            try {
                return LocalDate.parse(v.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE).atTime(LocalTime.MIDNIGHT);
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private static String param(String params, String key) {
        for (String p : params.split(";")) {
            int eq = p.indexOf('=');
            if (eq > 0 && p.substring(0, eq).equalsIgnoreCase(key)) return p.substring(eq + 1);
        }
        return null;
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 'n' || n == 'N') b.append('\n');
                else b.append(n);
            } else b.append(ch);
        }
        return b.toString().trim();
    }
}
