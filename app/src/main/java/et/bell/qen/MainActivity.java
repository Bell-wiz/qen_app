package et.bell.qen;

import android.Manifest;
import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int TAB_MONTH = 0, TAB_CONVERT = 1, TAB_HOLIDAYS = 2, TAB_REMINDERS = 3;
    private static final int MENU_TODAY = 1, MENU_GEEZ = 2, MENU_WEEK = 3, MENU_LANG = 4, MENU_GCAL = 5, MENU_STATUS = 6, MENU_CALS = 7, MENU_FEEDS = 8;
    private static final int REQ_NOTIFY = 7, REQ_CAL = 8, REQ_LOC = 9;
    private static final int MIN_YEAR = 1800, MAX_YEAR = 2200;

    private Ui.Palette p;
    private FrameLayout content;
    private LinearLayout nav;
    private GestureDetector swipe;

    private int tab = TAB_MONTH;
    private int viewYear, viewMonth; // Ethiopian month on the month screen
    private int holYear;             // Ethiopian year on the holidays screen
    private EthDate convE;           // converter state
    private LocalDate convG;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = Ui.palette(this);
        EthDate t = EthDate.today();
        viewYear = t.year;
        viewMonth = t.month;
        holYear = t.year;
        convE = t;
        convG = LocalDate.now();
        if (state != null) {
            tab = state.getInt("tab", TAB_MONTH);
            viewYear = state.getInt("vy", viewYear);
            viewMonth = state.getInt("vm", viewMonth);
            holYear = state.getInt("hy", holYear);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bg);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        View sep = new View(this);
        sep.setBackgroundColor(p.line);
        root.addView(sep, new LinearLayout.LayoutParams(-1, dp(1)));
        nav = new LinearLayout(this);
        nav.setBackgroundColor(p.card);
        root.addView(nav, new LinearLayout.LayoutParams(-1, dp(60)));
        setContentView(root);
        fitSystemBars(root);

        ActionBar ab = getActionBar();
        if (ab != null) ab.setBackgroundDrawable(new ColorDrawable(Ui.night(this) ? 0xFF1C222B : p.primary));

        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || tab != TAB_MONTH) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > dp(70) && Math.abs(dx) > Math.abs(dy) * 1.5f && Math.abs(vx) > dp(150)) {
                    shiftMonth(dx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });

        Alarms.ensureChannel(this);
        Alarms.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        Today.refresh(this);
        refreshFeeds(false);
    }

    /** Download event feeds in the background; redraw if anything new came in. */
    private void refreshFeeds(boolean force) {
        if (!Feeds.on(this)) return;
        new Thread(() -> {
            boolean changed = Feeds.refresh(getApplicationContext(), force);
            if (changed) runOnUiThread(() -> { if (!isFinishing()) render(); });
        }).start();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putInt("vy", viewYear);
        out.putInt("vm", viewMonth);
        out.putInt("hy", holYear);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (swipe != null && tab == TAB_MONTH) swipe.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    // ---------------------------------------------------------------- menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_TODAY, 0, t("ዛሬ", "Today")).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(0, MENU_GEEZ, 1, t("የግዕዝ ቁጥሮች", "Ge'ez numerals")).setCheckable(true).setChecked(Ui.geez(this));
        menu.add(0, MENU_WEEK, 2, t("ሳምንቱ በእሑድ ይጀምር", "Week starts on Sunday")).setCheckable(true).setChecked(Ui.weekStart(this) == 7);
        menu.add(0, MENU_GCAL, 3, t("የGoogle ቀን መቁጠሪያ ክስተቶች", "Google Calendar events")).setCheckable(true).setChecked(GCal.on(this));
        if (GCal.on(this)) menu.add(0, MENU_CALS, 3, t("የትኞቹ ቀን መቁጠሪያዎች", "Choose calendars"));
        menu.add(0, MENU_FEEDS, 3, t("በአካባቢዬ ያሉ ዝግጅቶች…", "Events around me…"));
        menu.add(0, MENU_STATUS, 4, t("ቀኑን በስልኩ ላይኛው መስመር አሳይ", "Date in status bar")).setCheckable(true).setChecked(Today.statusBar(this) && Alarms.allowed(this));
        menu.add(0, MENU_LANG, 5, Ui.amharic(this) ? "English" : "አማርኛ");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case MENU_TODAY:
                EthDate t = EthDate.today();
                viewYear = t.year;
                viewMonth = t.month;
                holYear = t.year;
                convE = t;
                convG = LocalDate.now();
                tab = tab == TAB_REMINDERS ? TAB_MONTH : tab;
                break;
            case MENU_GEEZ:
                Ui.setGeez(this, !Ui.geez(this));
                break;
            case MENU_WEEK:
                Ui.setWeekStart(this, Ui.weekStart(this) == 7 ? 1 : 7);
                break;
            case MENU_GCAL:
                if (GCal.on(this)) GCal.setWanted(this, false);
                else turnOnGCal();
                break;
            case MENU_CALS:
                chooseCalendars();
                return true;
            case MENU_FEEDS:
                if (Feeds.on(this)) manageFeeds(); else turnOnFeeds();
                return true;
            case MENU_STATUS:
                boolean st = !(Today.statusBar(this) && Alarms.allowed(this));
                Today.setStatusBar(this, st);
                if (st) askNotifications(true);
                break;
            case MENU_LANG:
                Ui.setAmharic(this, !Ui.amharic(this));
                Alarms.ensureChannel(this);
                break;
            default:
                return super.onOptionsItemSelected(item);
        }
        invalidateOptionsMenu();
        render();
        Today.refresh(this);
        return true;
    }

    // ---------------------------------------------------------------- frame

    private void render() {
        setTitle(t("ቀን", "Qen") + " · " + EthDate.today().format(Ui.geez(this)));
        renderNav();
        content.removeAllViews();
        switch (tab) {
            case TAB_CONVERT: content.addView(renderConvert()); break;
            case TAB_HOLIDAYS: content.addView(renderHolidays()); break;
            case TAB_REMINDERS: content.addView(renderReminders()); break;
            default: content.addView(renderMonth());
        }
    }

    private void renderNav() {
        nav.removeAllViews();
        String[][] labels = {{"▦", t("ወር", "Month")}, {"⇄", t("መቀየሪያ", "Convert")},
                {"✦", t("በዓላት", "Holidays")}, {"⏰", t("ማስታወሻ", "Reminders")}};
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            boolean on = k == tab;
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            TextView icon = tv(labels[i][0], 18, on ? p.primary : p.muted, false);
            icon.setGravity(Gravity.CENTER);
            TextView name = tv(labels[i][1], 12, on ? p.primary : p.muted, on);
            name.setGravity(Gravity.CENTER);
            b.addView(icon);
            b.addView(name);
            b.setOnClickListener(v -> { tab = k; render(); });
            nav.addView(b, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    private void shiftMonth(int by) {
        viewMonth += by;
        if (viewMonth > 13) { viewMonth = 1; viewYear++; }
        if (viewMonth < 1) { viewMonth = 13; viewYear--; }
        render();
    }

    // ---------------------------------------------------------------- month

    private View renderMonth() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = column();
        col.setPadding(dp(10), dp(8), dp(10), dp(16));
        sv.addView(col);

        // Header: ‹ month year ›
        LocalDate first = EthDate.toGregorian(viewYear, viewMonth, 1);
        int days = EthDate.daysInMonth(viewYear, viewMonth);
        LocalDate last = first.plusDays(days - 1);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(arrow("‹", v -> shiftMonth(-1)));
        LinearLayout titles = column();
        titles.setGravity(Gravity.CENTER);
        TextView title = tv(EthDate.MONTHS_AM[viewMonth - 1] + " " + Ui.num(this, viewYear), 24, p.text, true);
        title.setGravity(Gravity.CENTER);
        String range = gMonth(first) + (first.getMonth() == last.getMonth() ? "" : " – " + gMonth(last));
        TextView sub = tv((Ui.amharic(this) ? "" : EthDate.MONTHS_EN[viewMonth - 1] + " · ") + range, 13, p.muted, false);
        sub.setGravity(Gravity.CENTER);
        titles.addView(title);
        titles.addView(sub);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(arrow("›", v -> shiftMonth(1)));
        col.addView(head);

        // Weekday names
        int ws = Ui.weekStart(this);
        LinearLayout wk = new LinearLayout(this);
        wk.setPadding(0, dp(10), 0, dp(4));
        for (int i = 0; i < 7; i++) {
            DayOfWeek d = DayOfWeek.of((ws - 1 + i) % 7 + 1);
            TextView w = tv(Ui.amharic(this) ? EthDate.dayNameShort(d) : d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    12, d == DayOfWeek.SUNDAY ? p.red : p.muted, true);
            w.setGravity(Gravity.CENTER);
            wk.addView(w, new LinearLayout.LayoutParams(0, -2, 1));
        }
        col.addView(wk);

        // What happens this month
        Map<LocalDate, List<Holidays.Event>> ev = new HashMap<>();
        for (Holidays.Event e : Holidays.forYear(viewYear)) {
            if (!e.date.isBefore(first) && !e.date.isAfter(last)) {
                List<Holidays.Event> l = ev.get(e.date);
                if (l == null) ev.put(e.date, l = new ArrayList<>());
                l.add(e);
            }
        }
        List<Reminder> rems = Alarms.load(this);
        Set<LocalDate> remDays = new HashSet<>();
        for (Reminder r : rems) remDays.addAll(r.occurrences(first, last));
        Map<LocalDate, List<GCal.Ev>> gcal = GCal.between(this, first, last);
        Map<LocalDate, List<Ics.Event>> local = Feeds.between(this, first, last);

        // Grid
        LocalDate today = LocalDate.now();
        int offset = (first.getDayOfWeek().getValue() - ws + 7) % 7;
        int rows = (offset + days + 6) / 7;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            for (int c = 0; c < 7; c++) {
                int dayNum = r * 7 + c - offset + 1;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(58), 1);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (dayNum < 1 || dayNum > days) {
                    row.addView(new View(this), lp);
                    continue;
                }
                LocalDate g = first.plusDays(dayNum - 1);
                row.addView(dayCell(dayNum, g, today, ev.get(g), remDays.contains(g), gcal.get(g), local.get(g)), lp);
            }
            col.addView(row);
        }

        col.addView(legend());
        View hint = gcalHint();
        if (hint != null) col.addView(hint);
        View fhint = feedsHint();
        if (fhint != null) col.addView(fhint);

        // List of the month's holidays, fasts and reminders
        List<Object[]> items = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Holidays.Event>> e : ev.entrySet())
            for (Holidays.Event h : e.getValue()) items.add(new Object[]{e.getKey(), h});
        for (Reminder r : rems)
            for (LocalDate d : r.occurrences(first, last)) items.add(new Object[]{d, r});
        Set<Long> seen = new HashSet<>();
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            List<GCal.Ev> l = gcal.get(d);
            if (l == null) continue;
            for (GCal.Ev e : l) if (seen.add(e.id * 31 + e.begin)) items.add(new Object[]{d, e});
        }
        Set<String> seenLocal = new HashSet<>();
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            List<Ics.Event> l = local.get(d);
            if (l == null) continue;
            for (Ics.Event e : l) if (seenLocal.add(e.feed + "|" + e.uid + "|" + e.title + "|" + e.start)) items.add(new Object[]{d, e});
        }
        items.sort((a, b) -> ((LocalDate) a[0]).compareTo((LocalDate) b[0]));
        if (!items.isEmpty()) {
            col.addView(sectionTitle(t("በዚህ ወር", "This month")));
            LinearLayout card = card();
            for (Object[] it : items) {
                LocalDate d = (LocalDate) it[0];
                if (it[1] instanceof Holidays.Event) {
                    Holidays.Event h = (Holidays.Event) it[1];
                    card.addView(eventRow(h, false));
                } else if (it[1] instanceof Ics.Event) {
                    Ics.Event le = (Ics.Event) it[1];
                    card.addView(localRow(le, dayLabel(d) + " · " + le.when(this)));
                } else if (it[1] instanceof GCal.Ev) {
                    GCal.Ev g = (GCal.Ev) it[1];
                    card.addView(gcalRow(g, dayLabel(d) + " · " + GCal.when(this, g)));
                } else {
                    Reminder r = (Reminder) it[1];
                    View row = listRow(p.accent, "⏰ " + label(r),
                            dayLabel(d) + " · " + Ui.time(r.hour, r.minute));
                    row.setOnClickListener(v -> editReminder(r, null));
                    card.addView(row);
                }
            }
            col.addView(card);
        }
        return sv;
    }

    private View dayCell(int dayNum, LocalDate g, LocalDate today, List<Holidays.Event> events, boolean hasReminder, List<GCal.Ev> gevents, List<Ics.Event> levents) {
        LinearLayout cell = column();
        cell.setGravity(Gravity.CENTER);
        boolean isToday = g.equals(today);
        boolean isPublic = false, isFeast = false;
        if (events != null) for (Holidays.Event e : events) {
            if (e.kind == Holidays.PUBLIC) isPublic = true;
            else if (e.kind == Holidays.RELIGIOUS) isFeast = true;
        }
        String[] fast = Holidays.fast(g);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        if (isToday) bg.setColor(p.primary);
        else if (fast != null) bg.setColor(p.fastBg);
        else bg.setColor(0x00000000);
        if (isPublic && !isToday) bg.setStroke(dp(1), p.red);
        cell.setBackground(bg);

        int big = isToday ? p.onPrimary
                : isPublic || g.getDayOfWeek() == DayOfWeek.SUNDAY ? p.red
                : isFeast ? p.feast : p.text;
        TextView n = tv(Ui.num(this, dayNum), 18, big, isPublic || isToday);
        n.setGravity(Gravity.CENTER);
        String small = (g.getDayOfMonth() == 1 || dayNum == 1)
                ? g.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + g.getDayOfMonth()
                : String.valueOf(g.getDayOfMonth());
        TextView s = tv(small, 10, isToday ? p.onPrimary : p.muted, false);
        s.setGravity(Gravity.CENTER);
        cell.addView(n);
        cell.addView(s);
        if (hasReminder || gevents != null || levents != null) {
            SpannableStringBuilder dots = new SpannableStringBuilder();
            if (hasReminder) dot(dots, isToday ? p.onPrimary : p.accent);
            if (gevents != null) {
                Set<Integer> colors = new HashSet<>();
                for (GCal.Ev e : gevents) if (colors.size() < 3 && colors.add(e.color)) dot(dots, isToday ? p.onPrimary : e.color);
            }
            if (levents != null) {
                int st = dots.length();
                dots.append("◆");
                dots.setSpan(new ForegroundColorSpan(isToday ? p.onPrimary : levents.get(0).color), st, dots.length(), 0);
            }
            TextView dt = tv("", 7, p.muted, false);
            dt.setText(dots);
            dt.setGravity(Gravity.CENTER);
            cell.addView(dt);
        }
        cell.setOnClickListener(v -> showDay(g));
        return cell;
    }

    private static void dot(SpannableStringBuilder sb, int color) {
        int st = sb.length();
        sb.append("●");
        sb.setSpan(new ForegroundColorSpan(color), st, sb.length(), 0);
    }

    private View gcalRow(GCal.Ev e, String sub) {
        String where = e.where.isEmpty() ? "" : "\n" + e.where;
        View row = listRow(e.color, e.title.isEmpty() ? t("(ርዕስ የለውም)", "(No title)") : e.title, sub + where);
        row.setOnClickListener(v -> {
            try { startActivity(GCal.open(e)); } catch (Exception ex) {
                Toast.makeText(this, t("የቀን መቁጠሪያ መተግበሪያ አልተገኘም", "No calendar app found"), Toast.LENGTH_SHORT).show();
            }
        });
        return row;
    }

    private View localRow(Ics.Event e, String sub) {
        String where = e.where.isEmpty() ? "" : "\n" + e.where;
        View row = listRow(e.color, "◆ " + (e.title.isEmpty() ? t("(ርዕስ የለውም)", "(No title)") : e.title), sub + where);
        row.setOnClickListener(v -> showLocalEvent(e));
        return row;
    }

    private void showLocalEvent(Ics.Event e) {
        LinearLayout col = column();
        col.setPadding(dp(22), dp(16), dp(22), dp(4));
        col.addView(tv(e.title, 18, p.text, true));
        EthDate et = EthDate.of(e.startDate());
        col.addView(tv(EthDate.dayName(e.startDate()) + "፣ " + et.format(Ui.geez(this)), 14, p.text, false));
        col.addView(tv(Ui.gregorian(e.startDate()) + "\n" + e.when(this), 13, p.muted, false));
        if (!e.where.isEmpty()) col.addView(tv("📍 " + e.where, 14, p.text, false));
        if (!e.description.isEmpty()) {
            String d = e.description.length() > 800 ? e.description.substring(0, 800) + "…" : e.description;
            TextView dv = tv(d, 13, p.muted, false);
            dv.setPadding(0, dp(8), 0, 0);
            col.addView(dv);
        }
        col.addView(tv(t("ምንጭ፦ ", "Source: ") + e.feed, 12, p.muted, false));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setView(sv)
                .setNegativeButton(t("ዝጋ", "Close"), null)
                .setNeutralButton(t("ማስታወሻ ጨምር", "Remind me"), (d, w) -> {
                    Reminder r = new Reminder();
                    r.title = e.title;
                    r.note = e.where;
                    EthDate sd = EthDate.of(e.startDate());
                    r.year = sd.year; r.month = sd.month; r.day = sd.day;
                    if (!e.allDay) { r.hour = e.start.getHour(); r.minute = e.start.getMinute(); }
                    editReminder(r, null);
                });
        if (!e.url.isEmpty()) b.setPositiveButton(t("ክፈት", "Open"), (d, w) -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(e.url))); } catch (Exception ignored) {}
        });
        b.show();
    }

    /** Offer local events once. */
    private View feedsHint() {
        if (Feeds.on(this) || getSharedPreferences("settings", MODE_PRIVATE).getBoolean("feedsHintDone", false)) return null;
        LinearLayout c = card();
        c.addView(tv(t("በአካባቢዎ ያሉ ዝግጅቶችን ያሳይ?", "Show events happening around you?"), 15, p.text, true));
        c.addView(tv(t("ከCulture Club Addis የዝግጅቶች ቀን መቁጠሪያ፤ በአዲስ አበባ ሲሆኑ ብቻ ይታያሉ።",
                "From the Culture Club Addis events calendar; shown only while you're in Addis."), 13, p.muted, false));
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        btns.addView(smallButton(t("አሁን አይደለም", "Not now"), v -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("feedsHintDone", true).apply();
            render();
        }));
        btns.addView(smallButton(t("አብራ", "Turn on"), v -> turnOnFeeds()));
        c.addView(btns);
        return c;
    }

    private void turnOnFeeds() {
        Feeds.setOn(this, true);
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("feedsHintDone", true).apply();
        refreshFeeds(true);
        if (!Feeds.locationPermitted(this)) requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
        render();
    }

    /** Feeds on/off, area rule, refresh, add and remove. */
    private void manageFeeds() {
        List<Feeds.Feed> feeds = Feeds.list(this);
        LinearLayout col = column();
        col.setPadding(dp(20), dp(12), dp(20), dp(4));
        android.location.Location here = Feeds.location(this);
        col.addView(tv(here == null
                ? t("አካባቢዎ አልታወቀም፤ ሁሉም ይታያሉ።", "Your location isn't known, so all feeds show.")
                : t("አካባቢዎ ታውቋል።", "Your location is known."), 13, p.muted, false));
        List<CheckBox> boxes = new ArrayList<>();
        AlertDialog[] dlg = new AlertDialog[1];
        for (Feeds.Feed f : feeds) {
            CheckBox cb = new CheckBox(this);
            String status;
            if (f.fetchedMs == 0) status = t("ገና አልወረደም", "Not downloaded yet");
            else if (!f.error.isEmpty()) status = t("ስህተት፦ ", "Error: ") + f.error;
            else {
                int n = Feeds.upcoming(this, f);
                status = (n == 0 ? t("የሚመጣ ዝግጅት የለም", "No upcoming events") : t(n + " የሚመጡ ዝግጅቶች", n + " upcoming events"))
                        + " · " + t("የታደሰው፦ ", "updated ")
                        + Ui.relative(this, java.time.Instant.ofEpochMilli(f.fetchedMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()).toLowerCase(java.util.Locale.ROOT);
            }
            String area = Feeds.nearby(this, f) ? t("በአካባቢዎ", "in your area") : t("ከአካባቢዎ ውጭ", "outside your area");
            SpannableStringBuilder sb = new SpannableStringBuilder();
            dot(sb, f.color);
            sb.append(" ").append(f.name);
            int st = sb.length();
            sb.append("\n").append(status).append(" · ").append(area);
            sb.setSpan(new ForegroundColorSpan(p.muted), st, sb.length(), 0);
            cb.setText(sb);
            cb.setChecked(f.enabled);
            cb.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setMessage(t("«" + f.name + "» ይሰረዝ?", "Remove \"" + f.name + "\"?"))
                        .setPositiveButton(t("ሰርዝ", "Remove"), (d, w) -> {
                            Feeds.remove(this, f.id);
                            if (dlg[0] != null) dlg[0].dismiss();
                            render();
                            manageFeeds();
                        })
                        .setNegativeButton(t("ተው", "Cancel"), null).show();
                return true;
            });
            boxes.add(cb);
            col.addView(cb);
        }
        col.addView(tv(t("(ለማስወገድ ተጭነው ይያዙ)", "(Press and hold a feed to remove it)"), 11, p.muted, false));
        CheckBox near = new CheckBox(this);
        near.setText(t("በአካባቢው ስሆን ብቻ አሳይ", "Only show while I'm in the area"));
        near.setChecked(Feeds.nearbyOnly(this));
        col.addView(near);

        LinearLayout btns = new LinearLayout(this);
        btns.addView(smallButton(t("አሁን አድስ", "Refresh now"), v -> {
            Toast.makeText(this, t("በማውረድ ላይ…", "Downloading…"), Toast.LENGTH_SHORT).show();
            refreshFeeds(true);
        }));
        btns.addView(smallButton(t("+ ሊንክ ጨምር", "+ Add a calendar link"), v -> {
            if (dlg[0] != null) dlg[0].dismiss();
            addFeed();
        }));
        col.addView(btns);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        dlg[0] = new AlertDialog.Builder(this)
                .setTitle(t("በአካባቢዬ ያሉ ዝግጅቶች", "Events around me"))
                .setView(sv)
                .setPositiveButton(t("አስቀምጥ", "Save"), (d, w) -> {
                    List<Feeds.Feed> l = Feeds.list(this);
                    for (int i = 0; i < l.size() && i < boxes.size(); i++) l.get(i).enabled = boxes.get(i).isChecked();
                    Feeds.save(this, l);
                    Feeds.setNearbyOnly(this, near.isChecked());
                    if (near.isChecked() && !Feeds.locationPermitted(this))
                        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
                    refreshFeeds(false);
                    render();
                })
                .setNeutralButton(t("አጥፋ", "Turn off"), (d, w) -> { Feeds.setOn(this, false); render(); })
                .setNegativeButton(t("ተው", "Cancel"), null)
                .show();
    }

    private void addFeed() {
        LinearLayout col = column();
        col.setPadding(dp(20), dp(12), dp(20), dp(4));
        EditText name = new EditText(this);
        name.setHint(t("ስም (ለምሳሌ፦ Alliance Ethio-Française)", "Name (e.g. Alliance Ethio-Française)"));
        col.addView(name);
        EditText url = new EditText(this);
        url.setHint(t("የቀን መቁጠሪያ ሊንክ (.ics ወይም webcal://)", "Calendar link (.ics or webcal://)"));
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        col.addView(url);
        col.addView(tv(t("አካባቢው አሁን ያሉበት ቦታ ይሆናል።", "Its area is set to where you are now."), 12, p.muted, false));
        new AlertDialog.Builder(this)
                .setTitle(t("የዝግጅቶች ቀን መቁጠሪያ ጨምር", "Add an events calendar"))
                .setView(col)
                .setPositiveButton(t("ጨምር", "Add"), (d, w) -> {
                    String u = url.getText().toString().trim();
                    if (!u.startsWith("http") && !u.startsWith("webcal")) {
                        Toast.makeText(this, t("ትክክለኛ ሊንክ ያስገቡ", "Enter a valid link"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Feeds.add(this, name.getText().toString().trim(), u);
                    refreshFeeds(true);
                    render();
                })
                .setNegativeButton(t("ተው", "Cancel"), null)
                .show();
    }

    /** Offer to show Google Calendar events, or to allow access if it was turned on but not allowed. */
    private View gcalHint() {
        if (GCal.on(this)) return null;
        boolean wanted = GCal.wanted(this);
        if (!wanted && getSharedPreferences("settings", MODE_PRIVATE).getBoolean("gcalHintDone", false)) return null;
        LinearLayout c = card();
        c.addView(tv(wanted ? t("የቀን መቁጠሪያ ፈቃድ ያስፈልጋል", "Calendar access is needed")
                : t("የGoogle ቀን መቁጠሪያ ክስተቶችዎን እዚህ ይዩ?", "Show your Google Calendar events here?"), 15, p.text, true));
        c.addView(tv(t("ቀን ክስተቶቹን ያነባል ብቻ፤ ምንም አይቀይርም።", "ቀን only reads them; it never changes your calendar."), 13, p.muted, false));
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        if (!wanted) btns.addView(smallButton(t("አሁን አይደለም", "Not now"), v -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("gcalHintDone", true).apply();
            render();
        }));
        btns.addView(smallButton(t("አብራ", "Turn on"), v -> turnOnGCal()));
        c.addView(btns);
        return c;
    }

    /** Tick the calendars to show; e.g. turn off a holiday calendar that repeats ቀን's own holidays. */
    private void chooseCalendars() {
        List<GCal.Cal> cals = GCal.calendars(this);
        if (cals.isEmpty()) {
            Toast.makeText(this, t("ምንም ቀን መቁጠሪያ አልተገኘም", "No calendars found"), Toast.LENGTH_SHORT).show();
            return;
        }
        Set<Long> hide = GCal.hidden(this);
        CharSequence[] names = new CharSequence[cals.size()];
        boolean[] on = new boolean[cals.size()];
        for (int i = 0; i < cals.size(); i++) {
            GCal.Cal k = cals.get(i);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            dot(sb, k.color);
            sb.append(" ").append(k.name);
            if (!k.account.isEmpty() && !k.account.equals(k.name)) {
                int st = sb.length();
                sb.append("\n   ").append(k.account);
                sb.setSpan(new ForegroundColorSpan(p.muted), st, sb.length(), 0);
            }
            names[i] = sb;
            on[i] = !hide.contains(k.id);
        }
        new AlertDialog.Builder(this)
                .setTitle(t("የሚታዩ ቀን መቁጠሪያዎች", "Calendars to show"))
                .setMultiChoiceItems(names, on, (d, i, checked) -> on[i] = checked)
                .setPositiveButton(t("አስቀምጥ", "Save"), (d, w) -> {
                    Set<Long> h = new HashSet<>();
                    for (int i = 0; i < cals.size(); i++) if (!on[i]) h.add(cals.get(i).id);
                    GCal.setHidden(this, h);
                    render();
                })
                .setNegativeButton(t("ተው", "Cancel"), null)
                .show();
    }

    private void turnOnGCal() {
        GCal.setWanted(this, true);
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("gcalHintDone", true).apply();
        if (GCal.permitted(this)) {
            invalidateOptionsMenu();
            render();
            return;
        }
        if (!getSharedPreferences("settings", MODE_PRIVATE).getBoolean("askedCal", false)
                || shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("askedCal", true).apply();
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CAL);
        } else {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    private View legend() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(8), 0, dp(4));
        l.addView(legendItem(p.red, true, t("በዓል (ዕረፍት)", "Holiday")));
        l.addView(legendItem(p.fastBg, false, t("ጾም", "Fasting day")));
        l.addView(legendItem(p.accent, false, t("ማስታወሻ", "Reminder")));
        return l;
    }

    private View legendItem(int color, boolean outline, String text) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(8), 0, dp(8), 0);
        View sw = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(3));
        if (outline) g.setStroke(dp(1), color); else g.setColor(color);
        sw.setBackground(g);
        l.addView(sw, new LinearLayout.LayoutParams(dp(12), dp(12)));
        TextView t = tv(" " + text, 12, p.muted, false);
        l.addView(t);
        return l;
    }

    /** Everything about one day. */
    private void showDay(LocalDate g) {
        EthDate e = EthDate.of(g);
        LinearLayout col = column();
        col.setPadding(dp(22), dp(16), dp(22), dp(4));
        col.addView(tv(EthDate.dayName(g) + "፣ " + e.format(true), 18, p.text, true));
        col.addView(tv(e.format(false) + "  ·  " + e.formatEn(), 13, p.muted, false));
        col.addView(tv(Ui.gregorian(g), 15, p.text, false));
        col.addView(tv(Ui.relative(this, g), 13, p.primary, true));

        List<Holidays.Event> evs = Holidays.on(g);
        String[] fast = Holidays.fast(g);
        if (!evs.isEmpty() || fast != null) col.addView(spacer(10));
        for (Holidays.Event h : evs) {
            TextView name = tv("■ " + name(h), 15, Ui.kindColor(p, h.kind), true);
            col.addView(name);
            col.addView(tv("   " + Ui.kindName(this, h.kind) + (h.approx ? t("፤ ጨረቃ ሲታይ ሊቀየር ይችላል", "; may move a day with the moon sighting") : ""), 12, p.muted, false));
        }
        if (fast != null) col.addView(tv("◆ " + t(fast[0], fast[1]), 14, 0xFF8A63C9, false));

        Map<LocalDate, List<GCal.Ev>> gday = GCal.between(this, g, g);
        List<GCal.Ev> gl = gday.get(g);
        if (gl != null) {
            col.addView(spacer(10));
            for (GCal.Ev ge : gl) col.addView(gcalRow(ge, GCal.when(this, ge) + (ge.calendar.isEmpty() ? "" : " · " + ge.calendar)));
        }

        List<Ics.Event> ll = Feeds.between(this, g, g).get(g);
        if (ll != null) {
            col.addView(spacer(10));
            for (Ics.Event le : ll) col.addView(localRow(le, le.when(this) + " · " + le.feed));
        }

        List<Reminder> here = new ArrayList<>();
        for (Reminder r : Alarms.load(this)) if (!r.occurrences(g, g).isEmpty()) here.add(r);
        if (!here.isEmpty()) col.addView(spacer(10));
        AlertDialog[] dlg = new AlertDialog[1];
        for (Reminder r : here) {
            TextView rt = tv("⏰ " + label(r) + "  " + Ui.time(r.hour, r.minute), 14, p.accent, false);
            rt.setPadding(0, dp(4), 0, dp(4));
            rt.setOnClickListener(v -> { if (dlg[0] != null) dlg[0].dismiss(); editReminder(r, null); });
            col.addView(rt);
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setView(sv)
                .setPositiveButton(t("ማስታወሻ ጨምር", "Add reminder"), (d, w) -> editReminder(null, e))
                .setNegativeButton(t("ዝጋ", "Close"), null);
        if (GCal.on(this)) b.setNeutralButton("Google", (d, w) -> {
            try { startActivity(GCal.openDay(g)); } catch (Exception ignored) {}
        });
        dlg[0] = b.show();
    }

    // ---------------------------------------------------------------- converter

    private View renderConvert() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = column();
        col.setPadding(dp(12), dp(8), dp(12), dp(16));
        sv.addView(col);

        // Ethiopian → Gregorian
        col.addView(sectionTitle(t("ከኢትዮጵያ ወደ ፈረንጅ", "Ethiopian → Gregorian")));
        LinearLayout c1 = card();
        LinearLayout pick1 = new LinearLayout(this);
        NumberPicker eDay = picker(1, EthDate.daysInMonth(convE.year, convE.month), convE.day, true);
        NumberPicker eMonth = picker(1, 13, convE.month, true);
        eMonth.setDisplayedValues(EthDate.MONTHS_AM);
        NumberPicker eYear = picker(MIN_YEAR, MAX_YEAR, convE.year, false);
        pick1.addView(eDay, new LinearLayout.LayoutParams(0, -2, 1));
        pick1.addView(eMonth, new LinearLayout.LayoutParams(0, -2, 2));
        pick1.addView(eYear, new LinearLayout.LayoutParams(0, -2, 1));
        c1.addView(pick1);
        TextView r1 = tv("", 18, p.text, true);
        TextView r1b = tv("", 13, p.muted, false);
        c1.addView(r1);
        c1.addView(r1b);
        Runnable upd1 = () -> {
            int max = EthDate.daysInMonth(eYear.getValue(), eMonth.getValue());
            eDay.setMaxValue(max);
            convE = new EthDate(eYear.getValue(), eMonth.getValue(), eDay.getValue());
            LocalDate g = convE.toGregorian();
            r1.setText(Ui.gregorian(g));
            r1b.setText(EthDate.dayName(g) + " · " + Ui.relative(this, g) + holidayNote(g));
        };
        NumberPicker.OnValueChangeListener l1 = (pk, o, n) -> upd1.run();
        eDay.setOnValueChangedListener(l1);
        eMonth.setOnValueChangedListener(l1);
        eYear.setOnValueChangedListener(l1);
        upd1.run();
        c1.addView(smallButton(t("በወሩ ላይ አሳይ", "Show in calendar"), v -> openMonth(convE.year, convE.month)));
        col.addView(c1);

        // Gregorian → Ethiopian
        col.addView(sectionTitle(t("ከፈረንጅ ወደ ኢትዮጵያ", "Gregorian → Ethiopian")));
        LinearLayout c2 = card();
        LinearLayout pick2 = new LinearLayout(this);
        NumberPicker gDay = picker(1, convG.lengthOfMonth(), convG.getDayOfMonth(), true);
        NumberPicker gMonth = picker(1, 12, convG.getMonthValue(), true);
        String[] gm = new String[12];
        for (int i = 0; i < 12; i++) gm[i] = Month.of(i + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        gMonth.setDisplayedValues(gm);
        NumberPicker gYear = picker(MIN_YEAR + 8, MAX_YEAR + 8, convG.getYear(), false);
        pick2.addView(gDay, new LinearLayout.LayoutParams(0, -2, 1));
        pick2.addView(gMonth, new LinearLayout.LayoutParams(0, -2, 2));
        pick2.addView(gYear, new LinearLayout.LayoutParams(0, -2, 1));
        c2.addView(pick2);
        TextView r2 = tv("", 18, p.text, true);
        TextView r2b = tv("", 15, p.text, false);
        TextView r2c = tv("", 13, p.muted, false);
        c2.addView(r2);
        c2.addView(r2b);
        c2.addView(r2c);
        Runnable upd2 = () -> {
            gDay.setMaxValue(YearMonth.of(gYear.getValue(), gMonth.getValue()).lengthOfMonth());
            convG = LocalDate.of(gYear.getValue(), gMonth.getValue(), gDay.getValue());
            EthDate e = EthDate.of(convG);
            r2.setText(EthDate.dayName(convG) + "፣ " + e.format(false));
            r2b.setText(e.format(true));
            r2c.setText(e.formatEn() + " · " + Ui.relative(this, convG) + holidayNote(convG));
        };
        NumberPicker.OnValueChangeListener l2 = (pk, o, n) -> upd2.run();
        gDay.setOnValueChangedListener(l2);
        gMonth.setOnValueChangedListener(l2);
        gYear.setOnValueChangedListener(l2);
        upd2.run();
        c2.addView(smallButton(t("በወሩ ላይ አሳይ", "Show in calendar"), v -> {
            EthDate e = EthDate.of(convG);
            openMonth(e.year, e.month);
        }));
        col.addView(c2);
        return sv;
    }

    private String holidayNote(LocalDate g) {
        StringBuilder sb = new StringBuilder();
        for (Holidays.Event h : Holidays.on(g)) sb.append("\n■ ").append(name(h));
        String[] f = Holidays.fast(g);
        if (f != null) sb.append("\n◆ ").append(t(f[0], f[1]));
        return sb.toString();
    }

    private void openMonth(int y, int m) {
        viewYear = y;
        viewMonth = m;
        tab = TAB_MONTH;
        render();
    }

    // ---------------------------------------------------------------- holidays

    private View renderHolidays() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = column();
        col.setPadding(dp(12), dp(8), dp(12), dp(16));
        sv.addView(col);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(arrow("‹", v -> { holYear--; render(); }));
        LinearLayout titles = column();
        titles.setGravity(Gravity.CENTER);
        TextView title = tv(t("በዓላትና አጽዋማት ", "Holidays and fasts ") + Ui.num(this, holYear), 20, p.text, true);
        title.setGravity(Gravity.CENTER);
        TextView sub = tv((holYear + 7) + "/" + String.valueOf(holYear + 8).substring(2), 13, p.muted, false);
        sub.setGravity(Gravity.CENTER);
        titles.addView(title);
        titles.addView(sub);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(arrow("›", v -> { holYear++; render(); }));
        col.addView(head);

        LinearLayout bh = card();
        bh.addView(tv(t("ባሕረ ሐሳብ " + Ui.num(this, holYear), "Bahire Hasab " + holYear), 16, p.primary, true));
        bh.addView(tv(t("የዘንድሮ ተንቀሳቃሽ በዓላትና አጽዋማት እንዴት እንደተሰሉ ይመልከቱ ›",
                "See how this year's movable feasts and fasts are reckoned ›"), 13, p.muted, false));
        bh.setOnClickListener(v -> showBahireHasab(holYear));
        col.addView(bh);

        List<Holidays.Event> all = Holidays.forYear(holYear);
        LocalDate today = LocalDate.now();
        if (holYear == EthDate.today().year) {
            for (Holidays.Event h : all) {
                if (h.kind == Holidays.PUBLIC && !h.date.isBefore(today)) {
                    LinearLayout nx = card();
                    nx.addView(tv(t("ቀጣዩ የዕረፍት በዓል", "Next public holiday"), 12, p.muted, false));
                    nx.addView(tv(name(h), 18, p.red, true));
                    nx.addView(tv(dayLabel(h.date) + " · " + Ui.relative(this, h.date), 13, p.text, false));
                    col.addView(nx);
                    break;
                }
            }
        }

        int month = 0;
        LinearLayout card = null;
        for (Holidays.Event h : all) {
            int m = EthDate.of(h.date).month;
            if (m != month || card == null) {
                month = m;
                col.addView(sectionTitle(EthDate.MONTHS_AM[m - 1] + (Ui.amharic(this) ? "" : " (" + EthDate.MONTHS_EN[m - 1] + ")")));
                card = card();
                col.addView(card);
            }
            card.addView(eventRow(h, true));
        }

        TextView note = tv(t("~ የሙስሊም በዓላት በጨረቃ መታየት ይወሰናሉ፤ በአንድ ቀን ሊቀየሩ ይችላሉ። ተንቀሳቃሽ በዓላት በባሕረ ሐሳብ ተሰልተዋል።",
                "~ Muslim holidays depend on the moon sighting and can move by a day. Movable feasts are computed with the Bahire Hasab."),
                12, p.muted, false);
        note.setPadding(dp(4), dp(12), dp(4), 0);
        col.addView(note);
        return sv;
    }

    /** The Bahire Hasab worked out step by step for one year. */
    private void showBahireHasab(int y) {
        BahireHasab b = BahireHasab.of(y);
        boolean am = Ui.amharic(this);
        String[] days = am ? EthDate.DAYS_AM : new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        LinearLayout col = column();
        col.setPadding(dp(20), dp(14), dp(20), dp(8));
        col.addView(tv(t("ባሕረ ሐሳብ ዘ" + Ui.num(this, y) + " ዓ.ም.", "Bahire Hasab for " + y + " E.C."), 20, p.text, true));
        col.addView(tv(t("ባሕረ ሐሳብ ተንቀሳቃሽ በዓላትንና አጽዋማትን የሚያሰላ የቤተ ክርስቲያን አቆጣጠር ነው።",
                "The Church's reckoning that fixes each year's movable feasts and fasts."), 13, p.muted, false));

        String ev = am ? BahireHasab.EVANGELISTS_AM[b.evangelist] : BahireHasab.EVANGELISTS_EN[b.evangelist];
        String metqeDate = EthDate.MONTHS_AM[b.metqeMonth - 1] + " " + Ui.num(this, b.metqeDay);
        String ninDate = EthDate.MONTHS_AM[b.ninevehMonth - 1] + " " + Ui.num(this, b.ninevehDay);

        bhStep(col, "1", t("ዓመተ ዓለም", "Year of the world (Amete Alem)"),
                y + " + 5500 = " + b.ameteAlem);
        bhStep(col, "2", t("ወንጌላዊ", "Evangelist"),
                b.ameteAlem + " ÷ 4 → " + t("ቀሪ ", "remainder ") + b.evangelist + " → " + ev
                        + (b.evangelist == 3 ? t(" (ጳጉሜን ፮ ቀን)", " (Pagume has 6 days)") : ""));
        bhStep(col, "3", t("ጥንተ ቀመር (መስከረም ፩)", "New Year's weekday (Tinte Qemer)"),
                "(" + b.ameteAlem + " + " + b.rabeet + ") ÷ 7 → " + t("ቀሪ ", "remainder ") + b.tinteQemer + " → " + days[b.tinteQemer]
                        + t("\n(" + b.rabeet + " = ዓመተ ዓለም ÷ ፬፤ ፩ ሰኞ ነው)", "\n(" + b.rabeet + " = Amete Alem ÷ 4; 0 is Monday)"));
        bhStep(col, "4", t("ወንበር", "Wenber"),
                "(" + b.ameteAlem + " − 1) ÷ 19 → " + t("ቀሪ ", "remainder ") + b.wenber);
        bhStep(col, "5", t("አበቅቴ", "Abeqte"),
                "(" + b.wenber + " × 11) ÷ 30 → " + t("ቀሪ ", "remainder ") + b.abeqte);
        bhStep(col, "6", t("መጥቅዕ", "Metqe"),
                "(" + b.wenber + " × 19) ÷ 30 → " + t("ቀሪ ", "remainder ") + b.metqe
                        + t("\n(አበቅቴ + መጥቅዕ = ፴)", "\n(Abeqte + Metqe = 30)"));
        bhStep(col, "7", t("በዓለ መጥቅዕ", "Day of Metqe"),
                metqeDate + " · " + days[b.metqeWeekday]
                        + t("\n(መጥቅዕ ከ፲፬ ቢበልጥ በመስከረም፣ ቢያንስ በጥቅምት)", "\n(Metqe over 14: in Meskerem; under: in Tikimt)"));
        bhStep(col, "8", t("መባጃ ሐመር", "Mebaja Hamer"),
                b.metqeDay + " + " + b.tewsak + " " + t("(የ" + days[b.metqeWeekday] + " ተውሳክ)", "(Tewsak of " + days[b.metqeWeekday] + ")") + " = " + b.mebajaHamer
                        + t("\nተውሳክ፦ ቅዳሜ ፰፣ እሑድ ፯፣ ሰኞ ፮፣ ማክሰኞ ፭፣ ረቡዕ ፬፣ ሐሙስ ፫፣ ዓርብ ፪",
                        "\nTewsak: Sat 8, Sun 7, Mon 6, Tue 5, Wed 4, Thu 3, Fri 2"));
        bhStep(col, "9", t("ጾመ ነነዌ", "Fast of Nineveh"),
                ninDate + " · " + EthDate.dayName(b.nineveh()) + " · " + Ui.gregorianShort(b.nineveh())
                        + t("\n(በዓለ መጥቅዕ በመስከረም ከሆነ በጥር፣ በጥቅምት ከሆነ በየካቲት" + (b.mebajaHamer > 30 ? "፤ ከ፴ ስላለፈ ፴ ተቀንሶ ወደሚቀጥለው ወር" : "") + ")",
                        "\n(Day of Metqe in Meskerem → Nineveh in Tir; in Tikimt → Yekatit" + (b.mebajaHamer > 30 ? "; over 30, so 30 is taken off and it moves a month" : "") + ")"));

        col.addView(sectionTitle(t("ከነነዌ ተቆጥረው", "Counted from Nineveh")));
        for (int i = 0; i < BahireHasab.OFFSETS.length; i++) {
            LocalDate g = b.feast(i);
            EthDate e = EthDate.of(g);
            String name = am ? BahireHasab.FEASTS_AM[i] : BahireHasab.FEASTS_EN[i];
            String sub = (i == 0 ? "" : "+" + BahireHasab.OFFSETS[i] + " · ")
                    + EthDate.dayName(g) + "፣ " + e.monthAm() + " " + Ui.num(this, e.day) + " · " + Ui.gregorianShort(g);
            View row = listRow(i == 4 || i == 5 ? p.red : (i == 0 || i == 1 || i >= 9 ? 0xFF8A63C9 : p.feast), name, sub);
            row.setOnClickListener(v -> showDay(g));
            col.addView(row);
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        new AlertDialog.Builder(this)
                .setView(sv)
                .setNeutralButton("‹ " + Ui.num(this, y - 1), (d, w) -> showBahireHasab(y - 1))
                .setNegativeButton(t("ዝጋ", "Close"), null)
                .setPositiveButton(Ui.num(this, y + 1) + " ›", (d, w) -> showBahireHasab(y + 1))
                .show();
    }

    private void bhStep(LinearLayout col, String n, String title, String body) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(10), 0, 0);
        TextView num = tv(n, 14, p.onPrimary, true);
        num.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(p.primary);
        num.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(26), dp(26));
        lp.setMargins(0, dp(2), dp(12), 0);
        row.addView(num, lp);
        LinearLayout texts = column();
        texts.addView(tv(title, 15, p.text, true));
        texts.addView(tv(body, 14, p.text, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(row);
    }

    private View eventRow(Holidays.Event h, boolean withRelative) {
        String sub = dayLabel(h.date) + (withRelative ? " · " + Ui.relative(this, h.date) : "");
        if (!Ui.amharic(this)) sub = h.am + " · " + sub;
        View row = listRow(Ui.kindColor(p, h.kind), name(h) + (h.approx ? " ~" : ""), sub);
        row.setOnClickListener(v -> showDay(h.date));
        return row;
    }

    // ---------------------------------------------------------------- reminders

    private View renderReminders() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = column();
        col.setPadding(dp(12), dp(10), dp(12), dp(16));
        sv.addView(col);

        Button add = new Button(this);
        add.setText(t("+ ማስታወሻ ጨምር", "+ Add reminder"));
        add.setAllCaps(false);
        add.setOnClickListener(v -> editReminder(null, EthDate.today()));
        col.addView(add);

        if (!Alarms.allowed(this)) {
            LinearLayout w = card();
            w.addView(tv(t("ማሳወቂያዎች ጠፍተዋል፤ ማስታወሻዎች አይደርሱዎትም።", "Notifications are off, so reminders won't show."), 14, p.red, true));
            w.addView(smallButton(t("አብራ", "Turn on"), v -> askNotifications(true)));
            col.addView(w);
        } else if (!Alarms.canExact(this)) {
            LinearLayout w = card();
            w.addView(tv(t("ስልኩ ትክክለኛ ሰዓት አይፈቅድም፤ ማስታወሻዎች ጥቂት ደቂቃ ሊዘገዩ ይችላሉ።",
                    "The phone doesn't allow exact alarms, so reminders may come a few minutes late."), 13, p.muted, false));
            col.addView(w);
        }

        List<Reminder> list = Alarms.sorted(this);
        if (list.isEmpty()) {
            TextView hint = tv(t("በኢትዮጵያ ቀን የሚመጡ ማስታወሻዎች፦ ልደት በየዓመቱ (ለምሳሌ ጥቅምት ፲፪)፣ ወርኃዊ ዝክር በየወሩ (ለምሳሌ ፲፪ ሚካኤል)፣ ወይም አንድ ጊዜ።",
                    "Reminders on Ethiopian dates: a birthday every year, a monthly commemoration (for example the 12th, Michael), or a one-off date."),
                    14, p.muted, false);
            hint.setPadding(dp(6), dp(16), dp(6), 0);
            col.addView(hint);
            return sv;
        }

        LinearLayout card = card();
        LocalDate today = LocalDate.now();
        for (Reminder r : list) {
            LocalDate nx = r.next(today);
            String sub = rule(r) + "\n" + (nx == null ? t("አልፏል", "Passed")
                    : t("ቀጣይ፦ ", "Next: ") + dayLabel(nx) + " · " + Ui.relative(this, nx))
                    + "\n" + Ui.time(r.hour, r.minute) + (r.dayBefore ? t(" · ከአንድ ቀን በፊትም", " · and the day before") : "");
            View row = listRow(nx == null ? p.muted : p.accent, label(r), sub);
            row.setOnClickListener(v -> editReminder(r, null));
            card.addView(row);
        }
        col.addView(card);
        return sv;
    }

    private String label(Reminder r) {
        return r.title.isEmpty() ? t("ማስታወሻ", "Reminder") : r.title;
    }

    private String rule(Reminder r) {
        switch (r.repeat) {
            case Reminder.MONTHLY:
                return t("በየወሩ " + Ui.num(this, r.day) + " ቀን", "Every month on day " + r.day);
            case Reminder.YEARLY:
                return t("በየዓመቱ " + EthDate.MONTHS_AM[r.month - 1] + " " + Ui.num(this, r.day),
                        "Every year on " + EthDate.MONTHS_EN[r.month - 1] + " " + r.day);
            default:
                return t("አንድ ጊዜ", "Once");
        }
    }

    /** Add (r == null, starting on date) or edit a reminder. */
    private void editReminder(Reminder existing, EthDate date) {
        final boolean isNew = existing == null || existing.id == 0; // id 0: pre-filled, not saved yet
        final Reminder r = new Reminder();
        if (existing != null) {
            r.id = existing.id;
            r.title = existing.title;
            r.note = existing.note;
            r.year = existing.year;
            r.month = existing.month;
            r.day = existing.day;
            r.repeat = existing.repeat;
            r.hour = existing.hour;
            r.minute = existing.minute;
            r.dayBefore = existing.dayBefore;
        } else {
            EthDate d = date != null ? date : EthDate.today();
            r.year = d.year;
            r.month = d.month;
            r.day = d.day;
        }

        LinearLayout col = column();
        col.setPadding(dp(20), dp(12), dp(20), dp(4));

        EditText title = new EditText(this);
        title.setHint(t("ርዕስ (ለምሳሌ፦ የእናቴ ልደት)", "Title (e.g. Mum's birthday)"));
        title.setText(r.title);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        col.addView(title);

        col.addView(tv(t("ቀን (በኢትዮጵያ አቆጣጠር)", "Date (Ethiopian calendar)"), 13, p.muted, false));
        LinearLayout pick = new LinearLayout(this);
        NumberPicker dDay = picker(1, EthDate.daysInMonth(r.year, r.month), r.day, true);
        NumberPicker dMonth = picker(1, 13, r.month, true);
        dMonth.setDisplayedValues(EthDate.MONTHS_AM);
        NumberPicker dYear = picker(MIN_YEAR, MAX_YEAR, r.year, false);
        pick.addView(dDay, new LinearLayout.LayoutParams(0, -2, 1));
        pick.addView(dMonth, new LinearLayout.LayoutParams(0, -2, 2));
        pick.addView(dYear, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(pick);
        TextView greg = tv("", 13, p.primary, false);
        col.addView(greg);

        RadioGroup rg = new RadioGroup(this);
        String[] reps = {t("አንድ ጊዜ", "Once"), t("በየወሩ (በዚህ ቀን)", "Every month (this day)"), t("በየዓመቱ", "Every year")};
        for (int i = 0; i < reps.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(100 + i);
            rb.setText(reps[i]);
            rg.addView(rb);
        }
        rg.check(100 + r.repeat);
        col.addView(rg);

        Runnable upd = () -> {
            dDay.setMaxValue(EthDate.daysInMonth(dYear.getValue(), dMonth.getValue()));
            LocalDate g = EthDate.toGregorian(dYear.getValue(), dMonth.getValue(), dDay.getValue());
            greg.setText("= " + Ui.gregorian(g));
        };
        NumberPicker.OnValueChangeListener l = (pk, o, n) -> upd.run();
        dDay.setOnValueChangedListener(l);
        dMonth.setOnValueChangedListener(l);
        dYear.setOnValueChangedListener(l);
        upd.run();

        Button time = new Button(this);
        time.setAllCaps(false);
        time.setText("⏰ " + Ui.time(r.hour, r.minute));
        time.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            r.hour = h;
            r.minute = m;
            time.setText("⏰ " + Ui.time(h, m));
        }, r.hour, r.minute, true).show());
        col.addView(time);

        CheckBox before = new CheckBox(this);
        before.setText(t("ከአንድ ቀን በፊትም አስታውሰኝ", "Also remind me the day before"));
        before.setChecked(r.dayBefore);
        col.addView(before);

        EditText note = new EditText(this);
        note.setHint(t("ማብራሪያ (አማራጭ)", "Note (optional)"));
        note.setText(r.note);
        col.addView(note);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(isNew ? t("አዲስ ማስታወሻ", "New reminder") : t("ማስታወሻ አስተካክል", "Edit reminder"))
                .setView(sv)
                .setPositiveButton(t("አስቀምጥ", "Save"), (d, w) -> {
                    r.title = title.getText().toString().trim();
                    r.note = note.getText().toString().trim();
                    r.year = dYear.getValue();
                    r.month = dMonth.getValue();
                    r.day = dDay.getValue();
                    r.repeat = rg.getCheckedRadioButtonId() - 100;
                    if (r.repeat < 0 || r.repeat > 2) r.repeat = Reminder.ONCE;
                    r.dayBefore = before.isChecked();
                    Alarms.put(this, r);
                    askNotifications(false);
                    render();
                })
                .setNegativeButton(t("ተው", "Cancel"), null);
        if (!isNew) {
            b.setNeutralButton(t("ሰርዝ", "Delete"), (d, w) -> new AlertDialog.Builder(this)
                    .setMessage(t("«" + label(existing) + "» ይሰረዝ?", "Delete \"" + label(existing) + "\"?"))
                    .setPositiveButton(t("ሰርዝ", "Delete"), (d2, w2) -> { Alarms.delete(this, existing.id); render(); })
                    .setNegativeButton(t("ተው", "Cancel"), null)
                    .show());
        }
        b.show();
    }

    private void askNotifications(boolean openSettingsIfNeeded) {
        if (Alarms.allowed(this)) return;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && (!openSettingsIfNeeded || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                    || !getSharedPreferences("settings", MODE_PRIVATE).getBoolean("askedNotify", false))) {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
            return;
        }
        if (openSettingsIfNeeded) {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            try {
                startActivity(i);
            } catch (Exception ex) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_NOTIFY) { render(); Today.refresh(this); invalidateOptionsMenu(); }
        if (code == REQ_LOC) render();
        if (code == REQ_CAL) {
            if (!GCal.permitted(this)) {
                GCal.setWanted(this, false);
                Toast.makeText(this, t("የቀን መቁጠሪያ ፈቃድ አልተሰጠም። በስልኩ መቼት ውስጥ መፍቀድ ይቻላል።",
                        "Calendar access wasn't allowed. You can allow it in the phone's app settings."), Toast.LENGTH_LONG).show();
            }
            invalidateOptionsMenu();
            render();
        }
    }

    // ---------------------------------------------------------------- small helpers

    private String t(String am, String en) {
        return Ui.t(this, am, en);
    }

    private String name(Holidays.Event h) {
        return Ui.amharic(this) ? h.am : h.en;
    }

    /** "ሐሙስ፣ ጥር 11, 2019 · 19 Jan 2027" */
    private String dayLabel(LocalDate d) {
        EthDate e = EthDate.of(d);
        String eth = EthDate.MONTHS_AM[e.month - 1] + " " + Ui.num(this, e.day);
        return EthDate.dayName(d) + "፣ " + eth + " · " + Ui.gregorianShort(d);
    }

    private String gMonth(LocalDate d) {
        return d.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + d.getYear();
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private View spacer(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    private TextView sectionTitle(String s) {
        TextView t = tv(s, 14, p.muted, true);
        t.setPadding(dp(6), dp(16), dp(6), dp(6));
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = column();
        GradientDrawable g = new GradientDrawable();
        g.setColor(p.card);
        g.setCornerRadius(dp(14));
        g.setStroke(dp(1), p.line);
        c.setBackground(g);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, 0);
        c.setLayoutParams(lp);
        return c;
    }

    private View listRow(int barColor, String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(8), 0, dp(8));
        View bar = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(barColor);
        g.setCornerRadius(dp(2));
        bar.setBackground(g);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(4), -1);
        blp.setMargins(0, 0, dp(12), 0);
        row.addView(bar, blp);
        LinearLayout texts = column();
        texts.addView(tv(title, 15, p.text, true));
        texts.addView(tv(sub, 13, p.muted, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private TextView arrow(String s, View.OnClickListener l) {
        TextView a = tv(s, 30, p.primary, false);
        a.setGravity(Gravity.CENTER);
        a.setPadding(dp(14), 0, dp(14), dp(4));
        a.setOnClickListener(l);
        return a;
    }

    private Button smallButton(String s, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(p.primary);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.END;
        b.setLayoutParams(lp);
        return b;
    }

    private NumberPicker picker(int min, int max, int value, boolean wrap) {
        NumberPicker n = new NumberPicker(this);
        n.setMinValue(min);
        n.setMaxValue(max);
        n.setValue(Math.max(min, Math.min(max, value)));
        n.setWrapSelectorWheel(wrap);
        n.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        return n;
    }

    /**
     * Android 15+ draws apps edge to edge: keep the bottom tabs above the gesture/navigation bar,
     * with the tab colour running underneath it, and keep the bar's icons readable in dark mode.
     */
    private void fitSystemBars(LinearLayout root) {
        if (Build.VERSION.SDK_INT < 35) return;
        boolean night = Ui.night(this);
        android.view.WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) wic.setSystemBarsAppearance(
                night ? 0 : android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, 0, bars.right, 0);
            nav.setPadding(0, 0, 0, bars.bottom);
            ViewGroup.LayoutParams lp = nav.getLayoutParams();
            lp.height = dp(60) + bars.bottom;
            nav.setLayoutParams(lp);
            return insets;
        });
        root.requestApplyInsets();
    }
}
