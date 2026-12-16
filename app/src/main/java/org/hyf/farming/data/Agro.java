package org.hyf.farming.data;

import org.hyf.farming.core.Dates;

import java.util.List;
import java.util.Locale;

/**
 * Local estimation models (FOR-02). Calendar-based crop stages and rule-based pest risk from sensor data.
 * Each result carries a model version, input completeness and uncertainty so it is never shown as a measurement.
 */
public final class Agro {
    private Agro() {}

    public static final String STAGE_MODEL = "HYF-Stage 0.1 (calendar, days after planting)";
    public static final String RISK_MODEL = "HYF-PestRisk 0.1 (weather rules)";

    public static final class Stages {
        public final String[] names;
        public final int[] startDap;
        public final int total;

        Stages(String[] names, int[] startDap, int total) {
            this.names = names;
            this.startDap = startDap;
            this.total = total;
        }

        public int index(long dap) {
            int idx = 0;
            for (int i = 0; i < startDap.length; i++) if (dap >= startDap[i]) idx = i;
            return idx;
        }
    }

    public static Stages stages(String crop) {
        switch (crop == null ? "" : crop.toLowerCase(Locale.US)) {
            case "rice":
                return new Stages(new String[]{"Planting", "Tillering", "Panicle", "Heading", "Maturity"}, new int[]{0, 15, 45, 75, 105}, 132);
            case "maize":
                return new Stages(new String[]{"Emergence", "Vegetative", "Tasseling", "Silking", "Maturity"}, new int[]{0, 10, 58, 65, 100}, 120);
            case "soybean":
                return new Stages(new String[]{"Emergence", "Vegetative", "Flowering", "Pod fill", "Maturity"}, new int[]{0, 10, 40, 65, 95}, 110);
            case "wheat":
                return new Stages(new String[]{"Emergence", "Tillering", "Jointing", "Heading", "Maturity"}, new int[]{0, 20, 50, 80, 110}, 130);
            default:
                return new Stages(new String[]{"Establish", "Growth", "Harvest"}, new int[]{0, 15, 65}, 75);
        }
    }

    // ------------------------------------------------------------------ irrigation need (FOR-02)

    public static final String IRRIGATION_MODEL = "HYF-Irrigation 0.1 (FAO-56 Hargreaves ET0 × Kc water balance)";

    public static final class Irrigation {
        public double et0, kc, etc7, rain7, etc3, rain3, need3mm, soilMoisture = Double.NaN;
        public int tempDays, rainDays;
        public boolean latitudeAssumed, flooded, soilData;
        public double completeness, uncertaintyPct;
        public String stage, advice, level;
    }

    /** FAO-56 single crop coefficients (initial, mid-season, late) by crop. */
    private static double[] kcTable(String crop) {
        switch (crop == null ? "" : crop.toLowerCase(Locale.US)) {
            case "rice": return new double[]{1.05, 1.20, 0.90};
            case "maize": return new double[]{0.30, 1.20, 0.60};
            case "soybean": return new double[]{0.40, 1.15, 0.50};
            case "wheat": return new double[]{0.30, 1.15, 0.40};
            case "vegetable": case "vegetables": case "tomato": return new double[]{0.60, 1.10, 0.85};
            case "fallow": return new double[]{0, 0, 0};
            default: return new double[]{0.50, 1.05, 0.80};
        }
    }

    /** Extraterrestrial radiation Ra in mm/day equivalent (FAO-56 eq. 21 ÷ 2.45 MJ/kg). */
    static double ra(double latDeg, int doy) {
        double phi = Math.toRadians(latDeg);
        double dr = 1 + 0.033 * Math.cos(2 * Math.PI * doy / 365);
        double delta = 0.409 * Math.sin(2 * Math.PI * doy / 365 - 1.39);
        double ws = Math.acos(Math.max(-1, Math.min(1, -Math.tan(phi) * Math.tan(delta))));
        double raMj = 24 * 60 / Math.PI * 0.0820 * dr * (ws * Math.sin(phi) * Math.sin(delta) + Math.cos(phi) * Math.cos(delta) * Math.sin(ws));
        return Math.max(0, raMj / 2.45);
    }

    public static Irrigation irrigation(Db db, Row field, String sensorId, double latitude, boolean latAssumed) {
        Irrigation r = new Irrigation();
        String crop = field.s("crop");
        r.latitudeAssumed = latAssumed;
        r.flooded = "rice".equalsIgnoreCase(crop);
        double[] kc = kcTable(crop);
        Stages st = stages(crop);
        long dap = field.s("planting_date").isEmpty() ? -1 : Dates.daysSince(field.s("planting_date"));
        if (dap < 0) {
            r.kc = 0;
            r.stage = "not planted";
        } else {
            double f = (double) dap / Math.max(1, st.total);
            r.kc = f < 0.15 ? kc[0] : f < 0.35 ? kc[0] + (kc[1] - kc[0]) * (f - 0.15) / 0.20 : f < 0.75 ? kc[1] : f <= 1.0 ? kc[1] + (kc[2] - kc[1]) * (f - 0.75) / 0.25 : 0;
            r.stage = st.names[st.index(dap)];
        }
        List<Row> days = db.rows("SELECT substr(ts,1,10) day, MAX(temperature) tmax, MIN(temperature) tmin, AVG(temperature) tmean,"
                + " SUM(COALESCE(rain,0)) rain, COUNT(rain) nrain FROM readings WHERE sensor_id=? AND ts>=? AND temperature IS NOT NULL GROUP BY day ORDER BY day",
                sensorId, Dates.plusDays(-7));
        double etSum = 0;
        for (Row d : days) {
            if (d.d("tmax") - d.d("tmin") < 0.5) continue;
            int doy = Dates.parse(d.s("day")).getDayOfYear();
            double et0 = 0.0023 * (d.d("tmean") + 17.8) * Math.sqrt(d.d("tmax") - d.d("tmin")) * ra(latitude, doy);
            etSum += et0;
            r.tempDays++;
            if (d.i("nrain") > 0) {
                r.rain7 += d.d("rain");
                r.rainDays++;
            }
        }
        r.et0 = r.tempDays == 0 ? 4.0 : etSum / r.tempDays; // 4 mm/day is a typical warm-season fallback
        r.etc7 = r.et0 * r.kc * 7;
        // next three days: projected crop use minus effective imported forecast rain (80 %)
        r.etc3 = r.et0 * r.kc * 3;
        for (Row f : db.rows("SELECT rain FROM forecasts WHERE day>=? ORDER BY day LIMIT 3", Dates.today())) r.rain3 += f.d("rain");
        double eff3 = 0.8 * r.rain3;
        Row last = db.row("SELECT soil_moisture FROM readings WHERE sensor_id=? AND soil_moisture IS NOT NULL ORDER BY ts DESC LIMIT 1", sensorId);
        if (last != null) {
            r.soilMoisture = last.d("soil_moisture");
            r.soilData = true;
        }
        r.need3mm = Math.max(0, r.etc3 - eff3);
        // soil moisture correction: wet soil covers the deficit, dry soil adds a refill amount
        if (r.soilData) {
            double target = r.flooded ? 80 : 30, dry = r.flooded ? 60 : 20;
            if (r.soilMoisture >= target) r.need3mm = Math.max(0, r.need3mm - 10);
            else if (r.soilMoisture < dry) r.need3mm += r.flooded ? 25 : 15;
        }
        r.completeness = (Math.min(7, r.tempDays) / 7.0) * 0.5 + (r.soilData ? 0.25 : 0) + (r.rainDays > 0 || r.rain3 > 0 ? 0.15 : 0) + (latAssumed ? 0 : 0.10);
        r.uncertaintyPct = 25 + (1 - r.completeness) * 40;
        if (r.kc == 0) {
            r.level = "None";
            r.advice = "No crop water use estimated (" + r.stage + ").";
        } else if (r.need3mm < 5) {
            r.level = "Low";
            r.advice = r.flooded ? "Keep the current water level; rain and soil water cover crop use for the next 3 days."
                    : "No irrigation needed in the next 3 days; re-check after the next readings.";
        } else if (r.need3mm < 20) {
            r.level = "Moderate";
            r.advice = r.flooded ? "Top up the paddy by about " + Math.round(r.need3mm) + " mm over the next 3 days (keep 3–5 cm standing water)."
                    : "Apply about " + Math.round(r.need3mm) + " mm in the next 3 days, preferably early morning.";
        } else {
            r.level = "High";
            r.advice = r.flooded ? "Irrigate soon: about " + Math.round(r.need3mm) + " mm is needed in 3 days to keep the field flooded."
                    : "Irrigate soon: about " + Math.round(r.need3mm) + " mm is needed in 3 days. Check soil moisture first.";
        }
        return r;
    }

    // ------------------------------------------------------------------ sensors

    public static Row latest(Db db, String sensorId) {
        return db.row("SELECT * FROM readings WHERE sensor_id=? ORDER BY ts DESC LIMIT 1", sensorId);
    }

    /** Daily means for the last n days (oldest first). */
    public static List<Row> daily(Db db, String sensorId, int days) {
        return db.rows("SELECT substr(ts,1,10) day, AVG(temperature) temperature, AVG(humidity) humidity, AVG(soil_moisture) soil_moisture"
                + " FROM readings WHERE sensor_id=? AND ts>=? GROUP BY day ORDER BY day", sensorId, Dates.plusDays(-(days - 1)));
    }

    public static List<Row> lastHours(Db db, String sensorId, int hours) {
        return db.rows("SELECT * FROM (SELECT * FROM readings WHERE sensor_id=? ORDER BY ts DESC LIMIT ?) ORDER BY ts", sensorId, hours);
    }

    // ------------------------------------------------------------------ pest risk

    public static final class Risk {
        public final String pest, level, basis;
        public final double score;

        Risk(String pest, double score, String basis) {
            this.pest = pest;
            this.score = Math.max(0, Math.min(1, score));
            this.level = this.score >= 0.66 ? "High" : this.score >= 0.33 ? "Moderate" : "Low";
            this.basis = basis;
        }
    }

    /** Rule-based risks for rice from the last 7 days of hourly readings of one sensor. */
    public static Risk[] riceRisks(Db db, String sensorId) {
        List<Row> h = lastHours(db, sensorId, 24 * 7);
        int n = h.size(), wet = 0, warmHumid = 0, hot = 0;
        double tSum = 0, rhSum = 0;
        for (Row r : h) {
            double t = r.d("temperature"), rh = r.d("humidity");
            tSum += t;
            rhSum += rh;
            if (rh >= 88 && t >= 18 && t <= 28) wet++;
            if (rh >= 80 && t >= 25 && t <= 32) warmHumid++;
            if (rh >= 85 && t >= 28) hot++;
        }
        double tMean = n == 0 ? 0 : tSum / n, rhMean = n == 0 ? 0 : rhSum / n;
        String inputs = n + " hourly readings from " + sensorId + String.format(Locale.US, " (mean %.1f C, %.0f%% RH)", tMean, rhMean);
        return new Risk[]{
                new Risk("Rice Planthopper", n == 0 ? 0 : 0.15 + 1.2 * warmHumid / (double) n,
                        warmHumid + " warm-humid hours (25-32 C, RH >= 80%). " + inputs),
                new Risk("Rice Blast", n == 0 ? 0 : 0.05 + 2.2 * wet / (double) n,
                        wet + " leaf-wetness proxy hours (RH >= 88%, 18-28 C). " + inputs),
                new Risk("Sheath Blight", n == 0 ? 0 : 0.05 + 2.0 * hot / (double) n,
                        hot + " hot-humid hours (>= 28 C, RH >= 85%). " + inputs),
        };
    }

    public static double completeness(int have, int want) {
        return want == 0 ? 1 : Math.min(1, have / (double) want);
    }
}
