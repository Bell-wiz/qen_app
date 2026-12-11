package et.bell.qen;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** Ethiopian calendar (Amete Mihret era): conversion, names and Ge'ez numerals. */
public final class EthDate {
    public static final String[] MONTHS_AM = {
            "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት", "መጋቢት",
            "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜን"};
    public static final String[] MONTHS_EN = {
            "Meskerem", "Tikimt", "Hidar", "Tahsas", "Tir", "Yekatit", "Megabit",
            "Miyazia", "Ginbot", "Sene", "Hamle", "Nehase", "Pagume"};
    /** Monday first, as java.time numbers them (1 = Monday). */
    public static final String[] DAYS_AM = {"ሰኞ", "ማክሰኞ", "ረቡዕ", "ሐሙስ", "ዓርብ", "ቅዳሜ", "እሑድ"};
    public static final String[] DAYS_AM_SHORT = {"ሰኞ", "ማክ", "ረቡ", "ሐሙ", "ዓር", "ቅዳ", "እሑ"};

    private static final long UNIX_TO_JDN = 2440588L;
    private static final long ETH_EPOCH_JDN = 1724221L; // 1 Meskerem 1 A.M.

    public final int year, month, day;

    public EthDate(int year, int month, int day) {
        this.year = year;
        this.month = month;
        this.day = day;
    }

    public static EthDate of(LocalDate g) {
        long jdn = g.toEpochDay() + UNIX_TO_JDN;
        long base = jdn - (ETH_EPOCH_JDN - 365);
        long r = Math.floorMod(base, 1461L);
        long n = r % 365 + 365 * (r / 1460);
        long y = 4 * Math.floorDiv(base, 1461L) + r / 365 - r / 1460;
        return new EthDate((int) y, (int) (n / 30) + 1, (int) (n % 30) + 1);
    }

    public static EthDate today() {
        return of(LocalDate.now());
    }

    public LocalDate toGregorian() {
        return toGregorian(year, month, day);
    }

    public static LocalDate toGregorian(int y, int m, int d) {
        long jdn = ETH_EPOCH_JDN + 365L * (y - 1) + Math.floorDiv(y, 4) + 30L * (m - 1) + d - 1;
        return LocalDate.ofEpochDay(jdn - UNIX_TO_JDN);
    }

    /** Pagume has 6 days in the year before the Gregorian leap year (year % 4 == 3). */
    public static boolean isLeap(int y) {
        return Math.floorMod(y, 4) == 3;
    }

    public static int daysInMonth(int y, int m) {
        if (m < 13) return 30;
        return isLeap(y) ? 6 : 5;
    }

    public static String dayName(LocalDate g) {
        return DAYS_AM[g.getDayOfWeek().getValue() - 1];
    }

    public static String dayNameShort(DayOfWeek d) {
        return DAYS_AM_SHORT[d.getValue() - 1];
    }

    public String monthAm() {
        return MONTHS_AM[month - 1];
    }

    public String monthEn() {
        return MONTHS_EN[month - 1];
    }

    /** "ታኅሣሥ ፪ ቀን ፳፻፲፱" or "ታኅሣሥ 2, 2019". */
    public String format(boolean geez) {
        if (geez) return monthAm() + " " + geez(day) + " ቀን " + geez(year) + " ዓ.ም.";
        return monthAm() + " " + day + ", " + year;
    }

    public String formatEn() {
        return monthEn() + " " + day + ", " + year;
    }

    private static final String[] ONES = {"", "፩", "፪", "፫", "፬", "፭", "፮", "፯", "፰", "፱"};
    private static final String[] TENS = {"", "፲", "፳", "፴", "፵", "፶", "፷", "፸", "፹", "፺"};

    /** Ge'ez numerals: 2019 → ፳፻፲፱, 100 → ፻, 10000 → ፼. */
    public static String geez(int n) {
        if (n <= 0) return String.valueOf(n);
        String s = String.valueOf(n);
        if (s.length() % 2 == 1) s = "0" + s;
        int pairs = s.length() / 2;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pairs; i++) {
            int t = s.charAt(2 * i) - '0';
            int o = s.charAt(2 * i + 1) - '0';
            int val = t * 10 + o;
            int pos = pairs - 1 - i; // 0 = rightmost pair
            if (!(val == 1 && pos > 0)) out.append(TENS[t]).append(ONES[o]);
            if (pos > 0) {
                if (pos % 2 == 1) {
                    if (val > 0) out.append('፻');
                } else {
                    out.append('፼');
                }
            }
        }
        return out.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof EthDate)) return false;
        EthDate e = (EthDate) o;
        return e.year == year && e.month == month && e.day == day;
    }

    @Override
    public int hashCode() {
        return (year * 13 + month) * 31 + day;
    }
}
