import android.graphics.Bitmap;
import android.graphics.Rect;

import org.hyf.farming.ai.LocalAssistant;
import org.hyf.farming.core.Qr;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;
import org.hyf.farming.measure.ImageMeasure;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Evaluation harness for the thesis. Runs the app's own Agro, ImageMeasure, LocalAssistant and Qr classes (copied
 * unchanged from app/src/main/java) on a desktop JVM. Every line of output is "section<TAB>field<TAB>...".
 */
public class Experiments {
    static PrintStream out;
    static boolean small;
    static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US);

    public static void main(String[] a) throws Exception {
        String dir = a[0];
        out = new PrintStream(new FileOutputStream(dir + "/results.tsv"), true, "UTF-8");
        String only = a.length > 1 ? a[1] : "all";
        if (only.equals("all") || only.equals("retrieval")) retrieval(dir);
        if (only.equals("all") || only.equals("irrigation")) irrigation();
        if (only.equals("all") || only.equals("pest")) pest();
        if (only.equals("all") || only.equals("image")) image();
        if (only.equals("all") || only.equals("qr")) qr(dir);
        if (only.equals("all") || only.startsWith("crypto")) { small = only.equals("crypto-small"); crypto(); }
        out.close();
    }

    static void p(Object... f) {
        StringBuilder sb = new StringBuilder();
        for (Object o : f) sb.append(sb.length() > 0 ? "\t" : "").append(o instanceof Double ? String.format(Locale.US, "%.4f", (Double) o) : o);
        out.println(sb);
        System.out.println(sb);
    }

    // ------------------------------------------------------------------ E1 retrieval assistant
    static void retrieval(String dir) throws Exception {
        Db db = new Db();
        Base64.Decoder dec = Base64.getDecoder();
        String[] cols = {"id", "title", "summary", "body", "tags", "status", "source"};
        for (String line : Files.readAllLines(Paths.get(dir, "articles.tsv"))) {
            String[] f = line.split("\t", -1);
            Row r = new Row();
            for (int i = 0; i < cols.length; i++) r.put(cols[i], new String(dec.decode(f[i]), StandardCharsets.UTF_8));
            db.articles.add(r);
        }
        int n = 0;
        for (String line : Files.readAllLines(Paths.get(dir, "questions.tsv"), StandardCharsets.UTF_8)) {
            if (line.trim().isEmpty()) continue;
            String[] f = line.split("\t");
            int expect = Integer.parseInt(f[0]);
            long t0 = System.nanoTime();
            LocalAssistant.Answer ans = LocalAssistant.answer(db, f[1], null, null);
            double ms = (System.nanoTime() - t0) / 1e6;
            String ids = ans.citationIds();
            String top = ans.sources.isEmpty() ? "-" : ans.sources.get(0).s("id");
            p("retrieval", ++n, expect, ans.confident ? 1 : 0, top, ids.isEmpty() ? "-" : ids, ms, f[1]);
        }
        // follow-up handling (multi-turn): the second question alone is too vague
        LocalAssistant.Answer a1 = LocalAssistant.answer(db, "how do I control it?", null, null);
        LocalAssistant.Answer a2 = LocalAssistant.answer(db, "how do I control it?", "brown planthopper on my rice", null);
        p("followup", "alone", a1.confident ? 1 : 0, a1.citationIds(), "with_previous", a2.confident ? 1 : 0, a2.citationIds());
    }

    // ------------------------------------------------------------------ E2 irrigation model
    static final String[] SCEN = {"hot-dry", "mild", "humid-wet"};

    static Db weather(int scen, int days, double soil, long seed) {
        Db db = new Db();
        Random rnd = new Random(seed);
        double tmean = scen == 0 ? 30 : scen == 1 ? 24 : 26, amp = scen == 0 ? 7 : scen == 1 ? 5 : 3;
        double rhMean = scen == 0 ? 55 : scen == 1 ? 72 : 91, rainDay = scen == 0 ? 0 : scen == 1 ? 1.2 : 8;
        LocalDateTime start = LocalDate.now().minusDays(days).atStartOfDay();
        for (int h = 0; h < days * 24; h++) {
            LocalDateTime ts = start.plusHours(h);
            double phase = Math.sin(2 * Math.PI * (ts.getHour() - 9) / 24.0);
            double t = tmean + amp * phase + rnd.nextGaussian() * 0.6;
            double rh = Math.max(20, Math.min(100, rhMean - 1.6 * amp * phase + rnd.nextGaussian() * 2));
            double rain = ts.getHour() == 15 ? rainDay * (scen == 1 && ts.getDayOfMonth() % 3 != 0 ? 0 : (scen == 1 ? 3 : 1)) : 0;
            db.addReading(ts.format(TS), t, rh, rain, h == days * 24 - 1 ? soil : Double.NaN);
        }
        double[][] fc = {{0, 0, 0}, {0, 3, 0}, {10, 12, 8}};
        for (double r : fc[scen]) db.forecastRain.add(r);
        return db;
    }

    static Row field(String crop, double frac) {
        Row f = new Row();
        f.put("crop", crop);
        int total = Agro.stages(crop).total;
        f.put("planting_date", LocalDate.now().minusDays(Math.round(frac * total)).toString());
        return f;
    }

    static void irrigation() {
        String[] crops = {"Rice", "Maize", "Wheat", "Soybean"};
        double[] soilByScen = {18, 26, 35};
        for (int s = 0; s < 3; s++)
            for (String crop : crops) {
                double soil = crop.equals("Rice") ? new double[]{55, 70, 85}[s] : soilByScen[s];
                Agro.Irrigation r = Agro.irrigation(weather(s, 8, soil, 42 + s), field(crop, 0.5), "S-01", 15, false);
                p("irrigation", SCEN[s], crop, r.stage, r.kc, r.et0, r.etc3, r.rain3, r.soilMoisture, r.need3mm, r.level, r.completeness, r.uncertaintyPct);
            }
        // ET0 over the season stages for maize (Kc curve)
        for (double frac = 0; frac <= 1.0001; frac += 0.05) {
            Agro.Irrigation r = Agro.irrigation(weather(1, 8, 26, 7), field("Maize", frac), "S-01", 15, false);
            p("kccurve", "Maize", frac, r.kc, r.stage);
        }
        // latitude sensitivity: same weather, different latitude
        for (int lat = -45; lat <= 60; lat += 15) {
            Agro.Irrigation r = Agro.irrigation(weather(1, 8, 26, 7), field("Maize", 0.5), "S-01", lat, false);
            p("latitude", lat, r.et0);
        }
        // data completeness: fewer days, no soil sensor, latitude assumed
        int[] dayCounts = {7, 5, 3, 1, 0};
        for (int d : dayCounts)
            for (int soil = 0; soil < 2; soil++) {
                Db db = d == 0 ? new Db() : weather(1, d, soil == 1 ? 26 : Double.NaN, 9);
                if (d == 0) for (double rr : new double[]{0, 3, 0}) db.forecastRain.add(rr);
                Agro.Irrigation r = Agro.irrigation(db, field("Maize", 0.5), "S-01", 15, soil == 0);
                p("completeness", d, soil, soil == 0 ? 1 : 0, r.tempDays, r.completeness, r.uncertaintyPct, r.et0);
            }
        // daily mean definition: hourly mean (app) versus FAO-56 (Tmax+Tmin)/2
        for (int s = 0; s < 3; s++) {
            Db db = weather(s, 8, 25, 42 + s);
            Agro.Irrigation app = Agro.irrigation(db, field("Maize", 0.5), "S-01", 15, false);
            // recompute with midrange mean using the same daily extremes
            List<Row> days = db.rows("SELECT ... MAX(temperature) ... GROUP BY day", "S-01", LocalDate.now().minusDays(7).toString());
            double sum = 0; int n = 0;
            for (Row d : days) {
                if (d.d("tmax") - d.d("tmin") < 0.5) continue;
                int doy = LocalDate.parse(d.s("day")).getDayOfYear();
                double mid = (d.d("tmax") + d.d("tmin")) / 2;
                sum += 0.0023 * (mid + 17.8) * Math.sqrt(d.d("tmax") - d.d("tmin")) * raCopy(15, doy);
                n++;
            }
            p("tmeandef", SCEN[s], app.et0, sum / n);
        }
    }

    /** Same formula as Agro.ra (FAO-56 eq. 21), used only for the Tmean comparison above. */
    static double raCopy(double latDeg, int doy) {
        double phi = Math.toRadians(latDeg);
        double dr = 1 + 0.033 * Math.cos(2 * Math.PI * doy / 365);
        double delta = 0.409 * Math.sin(2 * Math.PI * doy / 365 - 1.39);
        double ws = Math.acos(Math.max(-1, Math.min(1, -Math.tan(phi) * Math.tan(delta))));
        double raMj = 24 * 60 / Math.PI * 0.0820 * dr * (ws * Math.sin(phi) * Math.sin(delta) + Math.cos(phi) * Math.cos(delta) * Math.sin(ws));
        return Math.max(0, raMj / 2.45);
    }

    // ------------------------------------------------------------------ E3 pest risk rules
    static void pest() {
        for (int s = 0; s < 3; s++) {
            Agro.Risk[] rs = Agro.riceRisks(weather(s, 8, 70, 42 + s), "S-01");
            for (Agro.Risk r : rs) p("pest", SCEN[s], r.pest, r.score, r.level);
        }
        // response surface: constant temperature and humidity for 168 hours
        for (int t = 16; t <= 34; t += 2)
            for (int rh = 70; rh <= 100; rh += 5) {
                Db db = new Db();
                LocalDateTime start = LocalDateTime.now().minusHours(168);
                for (int h = 0; h < 168; h++) db.addReading(start.plusHours(h).format(TS), t, rh, 0, Double.NaN);
                Agro.Risk[] rs = Agro.riceRisks(db, "S-01");
                p("pestgrid", t, rh, rs[0].score, rs[1].score, rs[2].score);
            }
    }

    // ------------------------------------------------------------------ E4 image measurement (synthetic ground truth)
    static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    static int rgb(double r, double g, double b) { return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b); }

    /** Leaf canopy over soil. Returns the true leaf fraction; pixels are written to px. */
    static final double[][] LEAF = {{62, 128, 48}, {120, 165, 72}, {34, 78, 30}};
    static boolean hard = false;
    static int[] leafTone; static boolean[] shadow, glare;

    static double canopy(int[] px, int w, int h, int leaves, double light, double noise, int soilType, Random rnd) {
        boolean[] leaf = new boolean[w * h];
        leafTone = new int[w * h]; shadow = new boolean[w * h]; glare = new boolean[w * h];
        for (int k = 0; k < leaves; k++) {
            double cx = rnd.nextDouble() * w, cy = rnd.nextDouble() * h, ax = 15 + rnd.nextDouble() * 40, ay = 6 + rnd.nextDouble() * 15;
            int tone = rnd.nextInt(3); boolean shade = rnd.nextDouble() < 0.25;
            double gx = cx + (rnd.nextDouble() - 0.5) * ax, gy = cy, gr = rnd.nextDouble() < 0.3 ? ay * 0.6 : 0;
            double th = rnd.nextDouble() * Math.PI, c = Math.cos(th), s = Math.sin(th);
            int x0 = (int) Math.max(0, cx - ax), x1 = (int) Math.min(w - 1, cx + ax), y0 = (int) Math.max(0, cy - ax), y1 = (int) Math.min(h - 1, cy + ax);
            for (int y = y0; y <= y1; y++)
                for (int x = x0; x <= x1; x++) {
                    double dx = x - cx, dy = y - cy, u = dx * c + dy * s, v = -dx * s + dy * c;
                    if (u * u / (ax * ax) + v * v / (ay * ay) <= 1) {
                        int i = y * w + x;
                        leaf[i] = true; leafTone[i] = tone; shadow[i] = shade;
                        glare[i] = gr > 0 && (x - gx) * (x - gx) + (y - gy) * (y - gy) < gr * gr;
                    }
                }
        }
        double[][] soil = {{110, 82, 58}, {128, 124, 118}, {60, 48, 40}}; // brown, grey, dark wet soil
        int n = 0;
        for (int i = 0; i < w * h; i++) {
            double r, g, b;
            if (leaf[i]) {
                n++;
                if (hard) {
                    // varied leaf colour: pale, mid and dark green, some in shadow, some specular glare
                    double[] c = LEAF[leafTone[i]];
                    double sh = shadow[i] ? 0.45 : 1.0;
                    r = c[0] * sh; g = c[1] * sh; b = c[2] * sh;
                    if (glare[i]) { r = 0.4 * r + 0.6 * 235; g = 0.4 * g + 0.6 * 240; b = 0.4 * b + 0.6 * 230; }
                } else { r = 62; g = 128; b = 48; }
            } else { r = soil[soilType][0]; g = soil[soilType][1]; b = soil[soilType][2]; }
            double tex = rnd.nextGaussian() * noise;
            px[i] = rgb(r * light + tex, g * light + tex, b * light + tex);
        }
        return (double) n / (w * h);
    }

    /** Whole-frame leaf with known chlorotic (yellow) and necrotic (brown) patch fractions. */
    static double[] leafSymptoms(int[] px, int w, int h, double yellowFrac, double brownFrac, double light, Random rnd) {
        int[] cls = new int[w * h];
        int target = (int) (yellowFrac * w * h), targetB = (int) (brownFrac * w * h);
        int y = 0, b = 0;
        while (y < target || b < targetB) {
            boolean doY = y < target && (b >= targetB || rnd.nextBoolean());
            int cx = rnd.nextInt(w), cy = rnd.nextInt(h), rad = 4 + rnd.nextInt(10);
            for (int yy = Math.max(0, cy - rad); yy < Math.min(h, cy + rad); yy++)
                for (int xx = Math.max(0, cx - rad); xx < Math.min(w, cx + rad); xx++) {
                    if ((xx - cx) * (xx - cx) + (yy - cy) * (yy - cy) > rad * rad) continue;
                    int i = yy * w + xx;
                    if (cls[i] != 0) continue;
                    if (doY && y < target) { cls[i] = 1; y++; } else if (!doY && b < targetB) { cls[i] = 2; b++; }
                }
        }
        for (int i = 0; i < w * h; i++) {
            double[] c = cls[i] == 0 ? new double[]{62, 128, 48} : cls[i] == 1 ? new double[]{196, 182, 60} : new double[]{120, 74, 36};
            double tex = rnd.nextGaussian() * 6;
            px[i] = rgb(c[0] * light + tex, c[1] * light + tex, c[2] * light + tex);
        }
        return new double[]{100.0 * y / (w * h), 100.0 * b / (w * h)};
    }

    /** Light grains on a dark tray. Overlap allowed, as in a real heap. */
    static void grainsImage(int[] px, int w, int h, int n, double scale, Random rnd) {
        Arrays.fill(px, rgb(38, 38, 44));
        for (int k = 0; k < n; k++) {
            double cx = 10 * scale + rnd.nextDouble() * (w - 20 * scale), cy = 10 * scale + rnd.nextDouble() * (h - 20 * scale);
            double ax = (6 + rnd.nextDouble() * 1.5) * scale, ay = (3.5 + rnd.nextDouble()) * scale, th = rnd.nextDouble() * Math.PI;
            double c = Math.cos(th), s = Math.sin(th);
            for (int y = (int) (cy - ax); y <= cy + ax; y++)
                for (int x = (int) (cx - ax); x <= cx + ax; x++) {
                    if (x < 0 || y < 0 || x >= w || y >= h) continue;
                    double dx = x - cx, dy = y - cy, u = dx * c + dy * s, v = -dx * s + dy * c;
                    if (u * u / (ax * ax) + v * v / (ay * ay) <= 1) px[y * w + x] = rgb(214 + rnd.nextGaussian() * 8, 192 + rnd.nextGaussian() * 8, 140);
                }
        }
        for (int i = 0; i < w * h; i++) {
            int c = px[i];
            double t = rnd.nextGaussian() * 5;
            px[i] = rgb(((c >> 16) & 255) + t, ((c >> 8) & 255) + t, (c & 255) + t);
        }
    }

    static void image() {
        int w = 500, h = 500;
        int[] px = new int[w * h];
        // E4a canopy cover across lighting, noise and soil colour
        String[] soils = {"brown", "grey", "dark-wet"};
        double[] lights = {0.6, 0.8, 1.0, 1.2};
        int[] leafCounts = {20, 60, 120, 220};
        for (int variant = 0; variant < 2; variant++)
        for (int soil = 0; soil < 3; soil++)
            for (double light : lights)
                for (int lc : leafCounts)
                    for (int rep = 0; rep < 3; rep++) {
                        hard = variant == 1;
                        Random rnd = new Random(1000 * soil + 100 * lc + rep + (long) (light * 10));
                        double truth = canopy(px, w, h, lc, light, 8, soil, rnd);
                        ImageMeasure.ColorResult r = ImageMeasure.colors(new Bitmap(w, h, px), new Rect(0, 0, w, h));
                        double area = ImageMeasure.leafAreaCm2(r, new Rect(0, 0, w, h), 50);
                        p("cover", hard ? "hard" : "uniform", soils[soil], light, lc, rep, 100 * truth, r.coverPct, area, 100 * truth / 100 * 2500, r.greenness, r.exg, r.vari, r.dgci);
                    }
        // E4b chlorosis and necrosis shares on a leaf-only selection
        double[][] mixes = {{0, 0}, {0.05, 0}, {0.10, 0.05}, {0.20, 0.05}, {0.30, 0.10}, {0, 0.15}, {0.40, 0.20}};
        for (double[] m : mixes)
            for (double light : lights) {
                Random rnd = new Random((long) (m[0] * 1000 + m[1] * 100 + light * 10));
                double[] t = leafSymptoms(px, w, h, m[0], m[1], light, rnd);
                ImageMeasure.ColorResult r = ImageMeasure.colors(new Bitmap(w, h, px), new Rect(0, 0, w, h));
                p("symptom", light, t[0], r.chlorosisPct, t[1], r.lesionPct);
            }
        // E4c grain counting
        int[] counts = {25, 50, 100, 150, 200, 300};
        double[] scales = {1.0, 2.5};
        for (double scale : scales) {
            int gw = (int) (400 * scale), gh = (int) (400 * scale);
            int[] g = new int[gw * gh];
            for (int n : counts)
                for (int rep = 0; rep < 5; rep++) {
                    Random rnd = new Random(n * 31L + rep + (long) (scale * 7));
                    grainsImage(g, gw, gh, n, scale, rnd);
                    long t0 = System.nanoTime();
                    ImageMeasure.GrainResult r = ImageMeasure.grains(new Bitmap(gw, gh, g), new Rect(0, 0, gw, gh));
                    double ms = (System.nanoTime() - t0) / 1e6;
                    p("grains", scale, gw, n, rep, r.blobs, r.estimate, r.medianSize, r.threshold, ms);
                }
        }
        // E4d runtime of colour analysis on camera-sized images
        int[][] sizes = {{640, 480}, {1600, 1200}, {4000, 3000}};
        for (int[] s : sizes) {
            int[] big = new int[s[0] * s[1]];
            canopy(big, s[0], s[1], 300, 1, 8, 0, new Random(5));
            Bitmap bmp = new Bitmap(s[0], s[1], big);
            ImageMeasure.colors(bmp, new Rect(0, 0, s[0], s[1]));
            long t0 = System.nanoTime();
            for (int i = 0; i < 5; i++) ImageMeasure.colors(bmp, new Rect(0, 0, s[0], s[1]));
            p("imgtime", s[0] + "x" + s[1], (System.nanoTime() - t0) / 5e6);
        }
    }

    // ------------------------------------------------------------------ E5 QR code
    static void qr(String dir) throws Exception {
        // capacity: largest byte payload per version for L and M, found by search
        for (int ecl = 0; ecl <= 1; ecl++)
            for (int v : new int[]{1, 5, 10, 15, 20, 25, 30, 35, 40}) {
                int lo = 1, hi = 3000, best = 0;
                while (lo <= hi) {
                    int mid = (lo + hi) / 2;
                    char[] c = new char[mid];
                    Arrays.fill(c, 'A');
                    int size;
                    try { size = Qr.encode(new String(c), ecl).length; } catch (Exception e) { size = 999; }
                    if ((size - 17) / 4 <= v) { best = mid; lo = mid + 1; } else hi = mid - 1;
                }
                p("qrcap", ecl == 0 ? "L" : "M", v, best);
            }
        // encode and decode time by payload length
        Random rnd = new Random(3);
        for (int len : new int[]{100, 400, 800, 1200, 1600, 2000, 2300}) {
            StringBuilder sb = new StringBuilder();
            String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/={}\":,";
            for (int i = 0; i < len; i++) sb.append(alphabet.charAt(rnd.nextInt(alphabet.length())));
            String text = sb.toString();
            boolean[][] g = null;
            for (int i = 0; i < 3; i++) g = Qr.encode(text, Qr.L);
            long t0 = System.nanoTime();
            for (int i = 0; i < 10; i++) g = Qr.encode(text, Qr.L);
            double enc = (System.nanoTime() - t0) / 1e7;
            int n = g.length, scale = 4, quiet = 4, side = (n + 2 * quiet) * scale;
            int[] px = new int[side * side];
            Arrays.fill(px, 0xFFFFFFFF);
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if (g[y][x])
                for (int dy = 0; dy < scale; dy++) for (int dx = 0; dx < scale; dx++) px[((y + quiet) * scale + dy) * side + (x + quiet) * scale + dx] = 0xFF000000;
            String back = null;
            for (int i = 0; i < 3; i++) back = Qr.decodePixels(px, side, side);
            t0 = System.nanoTime();
            for (int i = 0; i < 10; i++) back = Qr.decodePixels(px, side, side);
            double decMs = (System.nanoTime() - t0) / 1e7;
            // robustness: flip k random modules in the data area and see whether RS correction recovers it
            int maxOk = 0;
            for (int k = 0; k <= 200; k += 5) {
                boolean ok = true;
                for (int trial = 0; trial < 3 && ok; trial++) {
                    boolean[][] h = new boolean[n][];
                    for (int y = 0; y < n; y++) h[y] = g[y].clone();
                    Random rr = new Random(k * 100 + trial);
                    for (int f = 0; f < k; f++) { int x = 9 + rr.nextInt(n - 17), y = 9 + rr.nextInt(n - 17); h[y][x] = !h[y][x]; }
                    try { ok = text.equals(Qr.decode(h)); } catch (Exception e) { ok = false; }
                }
                if (ok) maxOk = k; else break;
            }
            p("qrtime", len, (n - 17) / 4, n, enc, decMs, back != null && back.equals(text) ? 1 : 0, maxOk);
            int rejected = 0, wrong = 0, correct = 0;
            for (int trial = 0; trial < 400; trial++) {
                boolean[][] h = new boolean[n][];
                for (int y = 0; y < n; y++) h[y] = g[y].clone();
                Random rr = new Random(trial * 7919L + len);
                int k = 1 + rr.nextInt(20);
                for (int f = 0; f < k; f++) { int x = 9 + rr.nextInt(n - 17), y = 9 + rr.nextInt(n - 17); h[y][x] = !h[y][x]; }
                try { String got = Qr.decode(h); if (got.equals(text)) correct++; else wrong++; } catch (Exception e) { rejected++; }
            }
            p("qrcorrupt", len, rejected, wrong, correct);
        }
    }

    // ------------------------------------------------------------------ E6 cryptography (same primitives and parameters as the app)
    static void crypto() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        byte[] msg = new byte[700];
        new Random(1).nextBytes(msg);
        Signature s = Signature.getInstance("SHA256withECDSA");
        byte[] sig = null;
        for (int i = 0; i < 50; i++) { s.initSign(kp.getPrivate()); s.update(msg); sig = s.sign(); }
        long t0 = System.nanoTime();
        for (int i = 0; i < 200; i++) { s.initSign(kp.getPrivate()); s.update(msg); sig = s.sign(); }
        p("crypto", "ECDSA P-256 sign (700 B)", (System.nanoTime() - t0) / 200e6);
        boolean ok = false;
        for (int i = 0; i < 50; i++) { s.initVerify(kp.getPublic()); s.update(msg); ok = s.verify(sig); }
        t0 = System.nanoTime();
        for (int i = 0; i < 200; i++) { s.initVerify(kp.getPublic()); s.update(msg); ok = s.verify(sig); }
        p("crypto", "ECDSA P-256 verify (700 B)", (System.nanoTime() - t0) / 200e6, ok);
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] salt = new byte[16];
        f.generateSecret(new PBEKeySpec("correct horse".toCharArray(), salt, 60000, 256));
        t0 = System.nanoTime();
        for (int i = 0; i < 5; i++) f.generateSecret(new PBEKeySpec("correct horse".toCharArray(), salt, 60000, 256));
        p("crypto", "PBKDF2-HMAC-SHA256, 60 000 iterations", (System.nanoTime() - t0) / 5e6);
        byte[] key = new byte[32], iv = new byte[12];
        for (int mb : small ? new int[]{1, 16} : new int[]{1, 16, 64}) {
            byte[] data = new byte[mb << 20];
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.doFinal(data);
            t0 = System.nanoTime();
            iv[0]++;
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.doFinal(data);
            double ms = (System.nanoTime() - t0) / 1e6;
            p("crypto", "AES-256-GCM encrypt " + mb + " MiB", ms, mb / (ms / 1000));
        }
        // ECIES seal as in Crypto.seal: ephemeral ECDH, SHA-256 KDF, AES-GCM over 4 KiB
        KeyPair inst = kpg.generateKeyPair();
        byte[] plain = new byte[4096];
        for (int i = 0; i < 20; i++) seal(kpg, inst.getPublic(), plain);
        t0 = System.nanoTime();
        for (int i = 0; i < 100; i++) seal(kpg, inst.getPublic(), plain);
        p("crypto", "ECIES seal (P-256 ECDH + AES-GCM, 4 KiB)", (System.nanoTime() - t0) / 100e6);
        byte[] big = new byte[1 << 20];
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.digest(big);
        t0 = System.nanoTime();
        for (int i = 0; i < 20; i++) md.digest(big);
        double ms = (System.nanoTime() - t0) / 20e6;
        p("crypto", "SHA-256 of 1 MiB (file check)", ms, 1 / (ms / 1000));
    }

    static byte[] seal(KeyPairGenerator kpg, PublicKey inst, byte[] plain) throws Exception {
        KeyPair eph = kpg.generateKeyPair();
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(eph.getPrivate());
        ka.doPhase(inst, true);
        byte[] key = MessageDigest.getInstance("SHA-256").digest(ka.generateSecret());
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        ci.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return ci.doFinal(plain);
    }
}
