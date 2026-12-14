package et.bell.qen;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Holidays, feasts and fasts for an Ethiopian year.
 * Movable feasts follow the Bahire Hasab (same Easter as the Julian computus).
 * Muslim holidays are computed and can move a day with the moon sighting.
 */
public final class Holidays {
    public static final int PUBLIC = 0;    // day off
    public static final int RELIGIOUS = 1; // feast, not a day off
    public static final int FAST = 2;      // start of a fasting season
    public static final int MEMORIAL = 3;  // national day, offices open

    public static final class Event {
        public final LocalDate date;
        public final int kind;
        public final String am, en;
        public final boolean approx;

        Event(LocalDate date, int kind, String am, String en, boolean approx) {
            this.date = date;
            this.kind = kind;
            this.am = am;
            this.en = en;
            this.approx = approx;
        }
    }

    private Holidays() {}

    private static final Map<Integer, List<Event>> CACHE = new HashMap<>();

    /** Fasika of the Ethiopian year y, by the Bahire Hasab (Nineveh + 69 days). */
    public static LocalDate easter(int ethYear) {
        return BahireHasab.of(ethYear).feast(5);
    }

    /** Julian-computus Easter of the Ethiopian year y; gives the same date, kept as a cross-check. */
    static LocalDate easterComputus(int ethYear) {
        int y = ethYear + 8; // Easter falls in Gregorian year y
        int a = y % 4, b = y % 7, c = y % 19;
        int d = (19 * c + 15) % 30;
        int e = (2 * a + 4 * b - d + 34) % 7;
        int month = (d + e + 114) / 31;
        int day = (d + e + 114) % 31 + 1;
        return julianToGregorian(y, month, day);
    }

    static LocalDate julianToGregorian(int y, int m, int d) {
        long jdn = 367L * y - (7L * (y + 5001 + (m - 9) / 7)) / 4 + (275L * m) / 9 + d + 1729777L;
        return LocalDate.ofEpochDay(jdn - 2440588L);
    }

    /** Genna is kept on 7 January: Tahsas 28 in years that start on 12 September. */
    public static LocalDate genna(int y) {
        return EthDate.toGregorian(y, 4, Math.floorMod(y, 4) == 0 ? 28 : 29);
    }

    public static LocalDate timket(int y) {
        return EthDate.toGregorian(y, 5, 11);
    }

    /** Everything in Ethiopian year y, in date order. */
    public static synchronized List<Event> forYear(int y) {
        List<Event> cached = CACHE.get(y);
        if (cached != null) return cached;
        List<Event> ev = new ArrayList<>();

        // Fixed dates
        add(ev, y, 1, 1, PUBLIC, "እንቁጣጣሽ (አዲስ ዓመት)", "Enkutatash (New Year)");
        add(ev, y, 1, 16, RELIGIOUS, "ደመራ", "Demera (Meskel eve)");
        add(ev, y, 1, 17, PUBLIC, "መስቀል", "Meskel (Finding of the True Cross)");
        add(ev, y, 3, 15, FAST, "ጾመ ነቢያት ይጀምራል", "Fast of the Prophets begins");
        add(ev, y, 3, 29, MEMORIAL, "የብሔር ብሔረሰቦች ቀን", "Nations, Nationalities and Peoples' Day");
        ev.add(new Event(genna(y), PUBLIC, "ገና (ልደት)", "Genna (Christmas)", false));
        add(ev, y, 5, 10, RELIGIOUS, "ከተራ", "Ketera (Timket eve)");
        add(ev, y, 5, 11, PUBLIC, "ጥምቀት", "Timket (Epiphany)");
        add(ev, y, 6, 23, PUBLIC, "የዓድዋ ድል በዓል", "Victory of Adwa");
        ev.add(new Event(LocalDate.of(y + 8, 5, 1), PUBLIC, "የሠራተኞች ቀን", "International Labour Day", false));
        add(ev, y, 8, 27, PUBLIC, "የአርበኞች ቀን", "Patriots' Victory Day");
        add(ev, y, 9, 20, PUBLIC, "ግንቦት ፳", "Downfall of the Derg");
        add(ev, y, 12, 1, FAST, "ጾመ ፍልሰታ ይጀምራል", "Filseta fast begins");
        add(ev, y, 12, 13, RELIGIOUS, "ቡሄ (ደብረ ታቦር)", "Buhe (Transfiguration)");
        add(ev, y, 12, 16, RELIGIOUS, "ፍልሰታ ለማርያም", "Assumption of Mary");

        // Movable feasts (Bahire Hasab)
        LocalDate e = easter(y);
        ev.add(new Event(e.minusDays(69), FAST, "ጾመ ነነዌ", "Fast of Nineveh", false));
        ev.add(new Event(e.minusDays(55), FAST, "ዐቢይ ጾም (ሁዳዴ) ይጀምራል", "Great Lent begins", false));
        ev.add(new Event(e.minusDays(28), RELIGIOUS, "ደብረ ዘይት", "Debre Zeit (mid-Lent)", false));
        ev.add(new Event(e.minusDays(7), RELIGIOUS, "ሆሣዕና", "Hosanna (Palm Sunday)", false));
        ev.add(new Event(e.minusDays(2), PUBLIC, "ስቅለት", "Siklet (Good Friday)", false));
        ev.add(new Event(e, PUBLIC, "ፋሲካ (ትንሣኤ)", "Fasika (Easter)", false));
        ev.add(new Event(e.plusDays(24), RELIGIOUS, "ርክበ ካህናት", "Rikbe Kahnat", false));
        ev.add(new Event(e.plusDays(39), RELIGIOUS, "ዕርገት", "Erget (Ascension)", false));
        ev.add(new Event(e.plusDays(49), RELIGIOUS, "ጰራቅሊጦስ", "Pentecost", false));
        ev.add(new Event(e.plusDays(50), FAST, "ጾመ ሐዋርያት ይጀምራል", "Fast of the Apostles begins", false));
        ev.add(new Event(e.plusDays(52), FAST, "ጾመ ድኅነት ይጀምራል", "Wednesday and Friday fasts resume", false));
        add(ev, y, 11, 5, RELIGIOUS, "ጴጥሮስ ወጳውሎስ", "Saints Peter and Paul");

        // Muslim holidays falling within this Ethiopian year
        LocalDate from = EthDate.toGregorian(y, 1, 1);
        LocalDate to = EthDate.toGregorian(y, 13, EthDate.daysInMonth(y, 13));
        int[] hy = hijriYears(from, to);
        for (int h = hy[0]; h <= hy[1]; h++) {
            addHijri(ev, from, to, h, 9, 1, RELIGIOUS, "ረመዳን ይጀምራል", "Ramadan begins");
            addHijri(ev, from, to, h, 10, 1, PUBLIC, "ኢድ አል ፈጥር", "Eid al-Fitr");
            addHijri(ev, from, to, h, 12, 10, PUBLIC, "ኢድ አል አድሐ (አረፋ)", "Eid al-Adha (Arefa)");
            addHijri(ev, from, to, h, 3, 12, PUBLIC, "መውሊድ", "Mawlid (Prophet's Birthday)");
        }

        Collections.sort(ev, (a, b) -> a.date.compareTo(b.date));
        List<Event> out = Collections.unmodifiableList(ev);
        CACHE.put(y, out);
        return out;
    }

    /** Holidays on one day (looked up in that day's Ethiopian year). */
    public static List<Event> on(LocalDate d) {
        List<Event> out = new ArrayList<>();
        for (Event e : forYear(EthDate.of(d).year)) if (e.date.equals(d)) out.add(e);
        return out;
    }

    private static void add(List<Event> ev, int y, int m, int d, int kind, String am, String en) {
        ev.add(new Event(EthDate.toGregorian(y, m, d), kind, am, en, false));
    }

    // ---- Fasting days of the Ethiopian Orthodox Tewahedo Church ----

    /** Name of the fast on this day, in Amharic and English, or null if not a fasting day. */
    public static String[] fast(LocalDate d) {
        EthDate et = EthDate.of(d);
        int y = et.year;
        LocalDate e = easter(y);
        LocalDate genna = genna(y);

        if (in(d, e.minusDays(55), e.minusDays(1))) return new String[]{"ዐቢይ ጾም", "Great Lent"};
        if (in(d, e.minusDays(69), e.minusDays(67))) return new String[]{"ጾመ ነነዌ", "Fast of Nineveh"};
        if (in(d, e.plusDays(50), EthDate.toGregorian(y, 11, 4))) return new String[]{"ጾመ ሐዋርያት", "Fast of the Apostles"};
        if (et.month == 12 && et.day <= 15) return new String[]{"ጾመ ፍልሰታ", "Filseta fast"};
        if (in(d, EthDate.toGregorian(y, 3, 15), genna.minusDays(1))) return new String[]{"ጾመ ነቢያት", "Fast of the Prophets"};
        if (et.month == 5 && et.day == 10) return new String[]{"ገሀድ", "Gahad (Timket eve)"};

        DayOfWeek w = d.getDayOfWeek();
        if (w == DayOfWeek.WEDNESDAY || w == DayOfWeek.FRIDAY) {
            if (in(d, e, e.plusDays(49))) return null;            // the 50 days after Easter
            if (d.equals(genna) || d.equals(timket(y))) return null; // feast overrides the fast
            return new String[]{"ረቡዕና ዓርብ", "Wednesday and Friday fast"};
        }
        return null;
    }

    private static boolean in(LocalDate d, LocalDate from, LocalDate to) {
        return !d.isBefore(from) && !d.isAfter(to);
    }

    // ---- Hijri dates ----

    private static int[] hijriYears(LocalDate from, LocalDate to) {
        int a, b;
        try {
            a = HijrahDate.from(from).get(ChronoField.YEAR);
            b = HijrahDate.from(to).get(ChronoField.YEAR);
        } catch (Throwable t) {
            a = Tabular.of(from)[0];
            b = Tabular.of(to)[0];
        }
        return new int[]{a, b};
    }

    private static void addHijri(List<Event> ev, LocalDate from, LocalDate to, int hy, int hm, int hd,
                                 int kind, String am, String en) {
        LocalDate g;
        try {
            g = LocalDate.from(HijrahDate.of(hy, hm, hd));
        } catch (Throwable t) {
            g = Tabular.toGregorian(hy, hm, hd);
        }
        if (in(g, from, to)) ev.add(new Event(g, kind, am, en, true));
    }

    /** Arithmetic Islamic calendar, used if the phone has no Umm al-Qura table. */
    static final class Tabular {
        private static final long EPOCH = 1948439L; // JDN of 1 Muharram 1 AH

        static LocalDate toGregorian(int y, int m, int d) {
            long jdn = d + (long) Math.ceil(29.5 * (m - 1)) + (y - 1) * 354L + (3 + 11L * y) / 30 + EPOCH - 1;
            return LocalDate.ofEpochDay(jdn - 2440588L);
        }

        static int[] of(LocalDate g) {
            long jdn = g.toEpochDay() + 2440588L;
            int y = (int) ((30 * (jdn - EPOCH) + 10646) / 10631);
            int m = (int) Math.min(12, Math.ceil((jdn - (29 + toJdn(y, 1, 1))) / 29.5) + 1);
            int d = (int) (jdn - toJdn(y, m, 1) + 1);
            return new int[]{y, m, d};
        }

        private static long toJdn(int y, int m, int d) {
            return toGregorian(y, m, d).toEpochDay() + 2440588L;
        }
    }
}
