package et.bell.qen;

import java.time.LocalDate;

/**
 * ባሕረ ሐሳብ — the traditional reckoning of the movable feasts, step by step,
 * as taught in the Ethiopian Orthodox Tewahedo Church.
 */
public final class BahireHasab {
    public static final String[] EVANGELISTS_AM = {"ዮሐንስ", "ማቴዎስ", "ማርቆስ", "ሉቃስ"};
    public static final String[] EVANGELISTS_EN = {"John", "Matthew", "Mark", "Luke"};
    /** ተውሳክ of the day of Metqe, Monday first. */
    private static final int[] TEWSAK = {6, 5, 4, 3, 2, 8, 7};

    /** Movable feasts and fasts: days after Nineveh. */
    public static final int[] OFFSETS = {0, 14, 41, 62, 67, 69, 93, 108, 118, 119, 121};
    public static final String[] FEASTS_AM = {"ጾመ ነነዌ", "ዐቢይ ጾም", "ደብረ ዘይት", "ሆሣዕና", "ስቅለት", "ትንሣኤ (ፋሲካ)",
            "ርክበ ካህናት", "ዕርገት", "ጰራቅሊጦስ", "ጾመ ሐዋርያት", "ጾመ ድኅነት"};
    public static final String[] FEASTS_EN = {"Fast of Nineveh", "Great Lent", "Debre Zeit", "Hosanna", "Siklet (Good Friday)",
            "Fasika (Easter)", "Rikbe Kahnat", "Erget (Ascension)", "Pentecost", "Fast of the Apostles", "Tsome Dihnet"};

    public final int year;          // Amete Mihret
    public final int ameteAlem;     // year + 5500
    public final int evangelist;    // ameteAlem % 4: 1 Matthew, 2 Mark, 3 Luke, 0 John
    public final int rabeet;        // ameteAlem / 4
    public final int tinteQemer;    // weekday of Meskerem 1, 0 = Monday
    public final int wenber, abeqte, metqe;
    public final int metqeMonth, metqeDay, metqeWeekday; // በዓለ መጥቅዕ
    public final int tewsak, mebajaHamer;
    public final int ninevehMonth, ninevehDay;

    private BahireHasab(int y) {
        year = y;
        ameteAlem = y + 5500;
        evangelist = ameteAlem % 4;
        rabeet = ameteAlem / 4;
        tinteQemer = (ameteAlem + rabeet) % 7;
        wenber = (ameteAlem - 1) % 19;
        abeqte = (wenber * 11) % 30;
        metqe = (wenber * 19) % 30;

        int m = metqe == 0 ? 30 : metqe;   // a Metqe of 0 is kept on Meskerem 30
        metqeMonth = m > 14 ? 1 : 2;       // over 14: Meskerem; under: Tikimt
        metqeDay = m;
        int dayOfYear = (metqeMonth - 1) * 30 + metqeDay;
        metqeWeekday = (tinteQemer + dayOfYear - 1) % 7;
        tewsak = TEWSAK[metqeWeekday];
        mebajaHamer = metqeDay + tewsak;

        int nm = metqeMonth == 1 ? 5 : 6;  // Meskerem → Nineveh in Tir; Tikimt → Yekatit
        int nd = mebajaHamer;
        if (nd > 30) { nd -= 30; nm++; }
        ninevehMonth = nm;
        ninevehDay = nd;
    }

    public static BahireHasab of(int year) {
        return new BahireHasab(year);
    }

    public LocalDate nineveh() {
        return EthDate.toGregorian(year, ninevehMonth, ninevehDay);
    }

    public LocalDate feast(int i) {
        return nineveh().plusDays(OFFSETS[i]);
    }
}
