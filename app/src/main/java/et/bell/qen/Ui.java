package et.bell.qen;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Settings, language and colours shared by the screens and notifications. */
public final class Ui {
    private static final String PREFS = "settings";

    private Ui() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- Settings ----

    public static boolean amharic(Context c) { return sp(c).getBoolean("am", true); }
    public static void setAmharic(Context c, boolean v) { sp(c).edit().putBoolean("am", v).apply(); }

    public static boolean geez(Context c) { return sp(c).getBoolean("geez", false); }
    public static void setGeez(Context c, boolean v) { sp(c).edit().putBoolean("geez", v).apply(); }

    /** 1 = Monday, 7 = Sunday (java.time numbering). */
    public static int weekStart(Context c) { return sp(c).getInt("weekStart", 1); }
    public static void setWeekStart(Context c, int v) { sp(c).edit().putInt("weekStart", v).apply(); }

    public static String t(Context c, String am, String en) {
        return amharic(c) ? am : en;
    }

    /** Ethiopian numbers follow the Ge'ez setting; Gregorian numbers never do. */
    public static String num(Context c, int n) {
        return geez(c) ? EthDate.geez(n) : String.valueOf(n);
    }

    // ---- Dates in words ----

    public static String gregorian(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH));
    }

    public static String gregorianShort(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH));
    }

    public static String relative(Context c, LocalDate d) {
        long n = ChronoUnit.DAYS.between(LocalDate.now(), d);
        if (n == 0) return t(c, "ዛሬ", "Today");
        if (n == 1) return t(c, "ነገ", "Tomorrow");
        if (n == -1) return t(c, "ትናንት", "Yesterday");
        if (n > 0) return t(c, "በ" + n + " ቀን ውስጥ", "In " + n + " days");
        return t(c, "ከ" + (-n) + " ቀን በፊት", (-n) + " days ago");
    }

    /** Ethiopian clock: 08:00 is "ከጠዋቱ 2:00". */
    public static String ethTime(int h, int m) {
        int eh = (h + 6) % 12;
        if (eh == 0) eh = 12;
        String part;
        if (h >= 6 && h < 12) part = "ከጠዋቱ";
        else if (h >= 12 && h < 18) part = "ከቀኑ";
        else if (h >= 18) part = "ከምሽቱ";
        else part = "ከሌሊቱ";
        return part + " " + eh + ":" + (m < 10 ? "0" : "") + m;
    }

    public static String time(int h, int m) {
        return String.format(Locale.ROOT, "%02d:%02d", h, m) + " · " + ethTime(h, m);
    }

    // ---- Colours ----

    public static final class Palette {
        public int bg, card, text, muted, line, primary, onPrimary, red, feast, fastBg, memorial, accent;
    }

    public static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static Palette palette(Context c) {
        Palette p = new Palette();
        if (night(c)) {
            p.bg = 0xFF12161C; p.card = 0xFF1C222B; p.text = 0xFFE8ECF1; p.muted = 0xFF9AA5B4; p.line = 0xFF2C3440;
            p.primary = 0xFF6E9BEA; p.onPrimary = 0xFF0E1726; p.red = 0xFFFF7B72; p.feast = 0xFF8FB4F5;
            p.fastBg = 0xFF2E2840; p.memorial = 0xFF5FC2A8; p.accent = 0xFFF0B452;
        } else {
            p.bg = 0xFFF4F6F9; p.card = 0xFFFFFFFF; p.text = 0xFF17202B; p.muted = 0xFF66717F; p.line = 0xFFE1E5EB;
            p.primary = 0xFF2F5FC4; p.onPrimary = 0xFFFFFFFF; p.red = 0xFFC8362E; p.feast = 0xFF2F5FC4;
            p.fastBg = 0xFFEDE7F8; p.memorial = 0xFF1C8A6E; p.accent = 0xFFD98A12;
        }
        return p;
    }

    public static int kindColor(Palette p, int kind) {
        switch (kind) {
            case Holidays.PUBLIC: return p.red;
            case Holidays.FAST: return 0xFF8A63C9;
            case Holidays.MEMORIAL: return p.memorial;
            default: return p.feast;
        }
    }

    public static String kindName(Context c, int kind) {
        switch (kind) {
            case Holidays.PUBLIC: return t(c, "የሕዝብ በዓል (ዕረፍት)", "Public holiday");
            case Holidays.FAST: return t(c, "ጾም", "Fast");
            case Holidays.MEMORIAL: return t(c, "መታሰቢያ ቀን (ሥራ አለ)", "National day (working day)");
            default: return t(c, "ሃይማኖታዊ በዓል", "Religious feast");
        }
    }
}
