package et.bell.qen;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Public event calendars (iCal / .ics links) shown on the Ethiopian calendar,
 * only while the phone is near the area each one covers.
 */
public final class Feeds {
    private static final String PREFS = "settings";
    private static final long STALE_MS = 6 * 3600_000L;
    public static final double ADDIS_LAT = 9.0108, ADDIS_LON = 38.7613;

    public static final class Feed {
        public long id;
        public String name = "", url = "";
        public double lat = ADDIS_LAT, lon = ADDIS_LON, radiusKm = 60;
        public int color = 0xFFE0782B;
        public boolean enabled = true;
        public long fetchedMs;
        public String error = "";
    }

    private Feeds() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- Settings ----

    /** The user turned local events on. */
    public static boolean on(Context c) { return sp(c).getBoolean("feeds", false); }
    public static void setOn(Context c, boolean v) { sp(c).edit().putBoolean("feeds", v).apply(); }

    /** Only show a feed while the phone is in its area. */
    public static boolean nearbyOnly(Context c) { return sp(c).getBoolean("feedsNearby", true); }
    public static void setNearbyOnly(Context c, boolean v) { sp(c).edit().putBoolean("feedsNearby", v).apply(); }

    public static synchronized List<Feed> list(Context c) {
        String s = sp(c).getString("feedList", null);
        List<Feed> out = new ArrayList<>();
        if (s == null) {
            Feed f = new Feed();
            f.id = 1;
            f.name = "Culture Club Addis";
            f.url = "https://cultureclubaddis.com/events/list/?ical=1";
            out.add(f);
            save(c, out);
            return out;
        }
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Feed f = new Feed();
                f.id = o.optLong("id");
                f.name = o.optString("name");
                f.url = o.optString("url");
                f.lat = o.optDouble("lat", ADDIS_LAT);
                f.lon = o.optDouble("lon", ADDIS_LON);
                f.radiusKm = o.optDouble("r", 60);
                f.color = o.optInt("color", 0xFFE0782B);
                f.enabled = o.optBoolean("on", true);
                f.fetchedMs = o.optLong("fetched");
                f.error = o.optString("error");
                out.add(f);
            }
        } catch (JSONException ignored) {}
        return out;
    }

    public static synchronized void save(Context c, List<Feed> feeds) {
        JSONArray a = new JSONArray();
        for (Feed f : feeds) {
            try {
                a.put(new JSONObject().put("id", f.id).put("name", f.name).put("url", f.url)
                        .put("lat", f.lat).put("lon", f.lon).put("r", f.radiusKm).put("color", f.color)
                        .put("on", f.enabled).put("fetched", f.fetchedMs).put("error", f.error));
            } catch (JSONException ignored) {}
        }
        sp(c).edit().putString("feedList", a.toString()).apply();
        synchronized (PARSED) { PARSED.clear(); }
    }

    private static final int[] COLORS = {0xFFE0782B, 0xFF1C8A6E, 0xFFB0459B, 0xFF7A6A12, 0xFF2D7FB8};

    public static void add(Context c, String name, String url) {
        List<Feed> l = list(c);
        Feed f = new Feed();
        f.id = System.currentTimeMillis();
        f.name = name.isEmpty() ? url : name;
        f.url = url.trim().replaceFirst("^webcal://", "https://");
        Location here = location(c);
        if (here != null) { f.lat = here.getLatitude(); f.lon = here.getLongitude(); }
        f.color = COLORS[l.size() % COLORS.length];
        l.add(f);
        save(c, l);
    }

    public static void remove(Context c, long id) {
        List<Feed> l = list(c);
        l.removeIf(f -> f.id == id);
        save(c, l);
        new File(c.getFilesDir(), "feed_" + id + ".ics").delete();
    }

    // ---- Location ----

    public static boolean locationPermitted(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Last position the phone knows (no GPS fix is started). */
    public static Location location(Context c) {
        if (!locationPermitted(c)) return null;
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        for (String p : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER}) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        return best;
    }

    /** Is this feed's area where the phone is? Unknown location counts as yes. */
    public static boolean nearby(Context c, Feed f) {
        if (!nearbyOnly(c)) return true;
        Location l = location(c);
        if (l == null) return true;
        float[] d = new float[1];
        Location.distanceBetween(l.getLatitude(), l.getLongitude(), f.lat, f.lon, d);
        return d[0] / 1000f <= f.radiusKm;
    }

    // ---- Fetching ----

    /** Download feeds not fetched in the last 6 hours (or all if force). Call off the main thread. Returns true if anything changed. */
    public static boolean refresh(Context c, boolean force) {
        if (!on(c)) return false;
        List<Feed> l = list(c);
        boolean changed = false;
        long now = System.currentTimeMillis();
        for (Feed f : l) {
            if (!f.enabled || (!force && now - f.fetchedMs < STALE_MS)) continue;
            try {
                byte[] body = get(f.url);
                String text = new String(body, StandardCharsets.UTF_8).trim();
                // Some calendar plugins send an empty reply when there are no upcoming events.
                if (text.isEmpty()) body = new byte[0];
                else if (!text.contains("BEGIN:VCALENDAR")) {
                    throw new Exception(text.startsWith("<") ? "the link gives a web page, not a calendar" : "not a calendar feed");
                }
                try (FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), "feed_" + f.id + ".ics"))) {
                    out.write(body);
                }
                f.error = "";
            } catch (Exception e) {
                f.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            f.fetchedMs = now;
            changed = true;
        }
        if (changed) save(c, l); // also clears parsed events, so new downloads are read
        return changed;
    }

    private static byte[] get(String url) throws Exception {
        String u = url.replaceFirst("^webcal://", "https://");
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("User-Agent", "Qen-Calendar/1.0 (Android)");
            con.setRequestProperty("Accept", "text/calendar, */*");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new Exception("HTTP " + code);
                u = new URL(new URL(u), loc).toString();
                continue;
            }
            if (code != 200) { con.disconnect(); throw new Exception("HTTP " + code); }
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    total += n;
                    if (total > 5_000_000) throw new Exception("feed too large");
                }
                return bo.toByteArray();
            } finally {
                con.disconnect();
            }
        }
        throw new Exception("too many redirects");
    }

    // ---- Events ----

    private static final Map<Long, List<Ics.Event>> PARSED = new HashMap<>();

    private static List<Ics.Event> events(Context c, Feed f) {
        synchronized (PARSED) {
            List<Ics.Event> l = PARSED.get(f.id);
            if (l != null) return l;
            File file = new File(c.getFilesDir(), "feed_" + f.id + ".ics");
            l = new ArrayList<>();
            if (file.exists()) {
                try {
                    l = Ics.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
                } catch (Exception ignored) {}
            }
            PARSED.put(f.id, l);
            return l;
        }
    }

    /** Events from today on, in this feed's last download. */
    public static int upcoming(Context c, Feed f) {
        LocalDate today = LocalDate.now();
        int n = 0;
        for (Ics.Event e : events(c, f)) if (!e.lastDate().isBefore(today)) n++;
        return n;
    }

    public static void clearCache() {
        synchronized (PARSED) { PARSED.clear(); }
    }

    /** Feed events by day between a and b, from feeds that are on and nearby. */
    public static Map<LocalDate, List<Ics.Event>> between(Context c, LocalDate a, LocalDate b) {
        Map<LocalDate, List<Ics.Event>> out = new HashMap<>();
        if (!on(c)) return out;
        for (Feed f : list(c)) {
            if (!f.enabled || !nearby(c, f)) continue;
            for (Ics.Event e : events(c, f)) {
                e.feed = f.name;
                e.color = f.color;
                LocalDate first = e.startDate(), last = e.lastDate();
                if (last.isBefore(a) || first.isAfter(b)) continue;
                for (LocalDate d = first.isBefore(a) ? a : first; !d.isAfter(last) && !d.isAfter(b); d = d.plusDays(1)) {
                    List<Ics.Event> l = out.get(d);
                    if (l == null) out.put(d, l = new ArrayList<>());
                    l.add(e);
                }
            }
        }
        return out;
    }
}
