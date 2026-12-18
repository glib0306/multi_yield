package org.hyf.farming.screens;

import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.DonutView;
import org.hyf.farming.ui.widget.FieldMapView;
import org.hyf.farming.ui.widget.LineChartView;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * HW-01 / HW-02: sensor nodes, connection status, history charts, local threshold alerts and calibration records.
 * Readings arrive live over Bluetooth SPP / USB-OTG serial ({@link org.hyf.farming.core.SerialLink}) or by CSV import
 * from logger SD cards (Data Import); no cloud service is involved.
 */
public class SensorsActivity extends BaseActivity {
    private String sensor = "S-01";

    @Override protected String screenTitle() { return "Farm Sensor Network"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_irrigation; }
    @Override protected String screenSubtitle() { return "Field monitoring with local IoT sensor data"; }
    @Override protected String screenIcon() { return "📡"; }
    @Override protected String[] tabs() { return new String[]{"📍 Sensor Map", "📋 Sensor List", "📈 Data Monitor", "🔔 Alerts & Rules"}; }

    public static boolean online(Row s) {
        try {
            LocalDateTime t = LocalDateTime.parse(s.s("last_seen"), Dates.TS);
            return Duration.between(t, LocalDateTime.now()).toMinutes() <= 120;
        } catch (Exception e) {
            return false;
        }
    }

    public static String ago(Row s) {
        try {
            long m = Duration.between(LocalDateTime.parse(s.s("last_seen"), Dates.TS), LocalDateTime.now()).toMinutes();
            return m < 60 ? m + " min ago" : m < 2880 ? (m / 60) + " h ago" : (m / 1440) + " days ago";
        } catch (Exception e) {
            return "never";
        }
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        List<Row> sensors = db.rows("SELECT * FROM sensors ORDER BY id");
        int on = 0;
        for (Row s : sensors) if (online(s)) on++;
        double expected = sensors.size() * 24 * 7.0;
        double got = db.num("SELECT COUNT(*) FROM readings WHERE ts>=?", Dates.plusDays(-7));
        List<View> st = list();
        st.add(Ui.stat(this, "📡", String.valueOf(sensors.size()), "Sensors", Ui.pal.primary));
        st.add(Ui.stat(this, "✅", String.valueOf(on), "Online (< 2 h)", Ui.pal.primary));
        st.add(Ui.stat(this, "⚠️", String.valueOf(sensors.size() - on), "Offline", Ui.RED));
        st.add(Ui.stat(this, "📶", Ui.fmt(Math.min(100, 100 * got / Math.max(1, expected))) + "%", "Data coverage (7 d)", Ui.BLUE));
        c.addView(Ui.grid(this, st, Ui.cols(this, 4, 2)));
        switch (tab) {
            case 1: list(c, sensors); break;
            case 2: monitor(c); break;
            case 3: alerts(c, sensors); break;
            default: map(c, sensors);
        }
    }

    private void map(LinearLayout c, List<Row> sensors) {
        LinearLayout card = Ui.section(c, "🗺️", "Sensor Map", null, null);
        FieldMapView map = new FieldMapView(this, 300);
        for (Row f : db.rows("SELECT * FROM fields")) map.addShape(new FieldMapView.Shape(f.s("id"), f.s("id"), null,
                FieldMapView.parse(f.s("polygon")), GisMapActivity.cropColor(f.s("crop"))));
        for (Row s : sensors) {
            Row r = Agro.latest(db, s.s("id"));
            String lbl = s.s("id") + (r == null ? "" : " " + Ui.fmt(r.d("temperature")) + "°C " + Ui.fmt(r.d("humidity")) + "%");
            map.addPin(new FieldMapView.Pin(lbl, (float) s.d("x"), (float) s.d("y"), online(s) ? 0xFF34A853 : Ui.RED));
        }
        card.addView(map);
        card.addView(Ui.muted(this, "Pins show the latest stored reading. Red pins have not reported for over 2 hours."));

        Row r = Agro.latest(db, sensor);
        if (r != null) {
            LinearLayout rt = Ui.section(c, "📊", "Latest data (" + sensor + ") · " + r.s("ts"), null, null);
            rt.addView(Ui.kv(this, "🌡️ Temperature", Ui.fmt(r.d("temperature")) + " °C"));
            rt.addView(Ui.kv(this, "💧 Humidity", Ui.fmt(r.d("humidity")) + " %RH"));
            rt.addView(Ui.kv(this, "🪴 Soil Moisture", Ui.fmt(r.d("soil_moisture")) + " %"));
            rt.addView(Ui.kv(this, "🧪 Soil pH", Ui.fmt(r.d("ph"))));
            rt.addView(Ui.kv(this, "⚡ Soil EC", Ui.fmt2(r.d("ec")) + " mS/cm"));
            rt.addView(Ui.kv(this, "☀️ Light Intensity", String.format(Locale.US, "%,.0f lux", r.d("light"))));
            rt.addView(Ui.kv(this, "☁️ CO₂", Ui.fmt(r.d("co2")) + " ppm"));
        }
        LinearLayout hw = Ui.section(c, "🔌", "Connecting devices", null, null);
        hw.addView(Ui.body(this, "Supported now: Arduino / ESP32 loggers that write CSV to an SD card or USB storage. "
                + "Import the file in Data Import (type: Sensor readings).\nColumns: sensor_id, ts (yyyy-MM-dd HH:mm), temperature, humidity, soil_moisture, ph, ec, light, co2, wind."));
        liveLink(c);
    }

    // ------------------------------------------------------------------ HW-01 live serial link

    private org.hyf.farming.core.SerialLink link;
    private android.widget.TextView linkStatus, linkValues, linkCounts;
    private android.content.BroadcastReceiver usbReceiver;

    private void liveLink(LinearLayout c) {
        if (link == null) link = new org.hyf.farming.core.SerialLink(this, db);
        LinearLayout card = Ui.section(c, "🔗", "Live sensor link (Bluetooth / USB)", null, null);
        linkStatus = Ui.text(this, link.connected() ? "Connected · " + link.name() : "Not connected", 14, link.connected() ? Ui.pal.primaryDark : Ui.pal.muted, true);
        card.addView(linkStatus);
        linkValues = Ui.text(this, "", 20, Ui.pal.primaryDark, true);
        card.addView(linkValues);
        linkCounts = Ui.muted(this, link.connected() ? link.counts() : "");
        card.addView(linkCounts);
        linkValues.setVisibility(View.GONE); // shown when the first line arrives
        if (!link.connected()) linkCounts.setVisibility(View.GONE);
        EditText defId = Ui.input(this, "Sensor ID if the node does not send one", sensor);
        card.addView(defId);
        card.addView(Ui.buttonRow(this,
                Ui.button(this, "🔵 Bluetooth", Ui.pal.primary, v -> pickBluetooth(defId.getText().toString().trim())),
                Ui.button(this, "🖇️ USB-OTG", Ui.pal.primary, v -> pickUsb(defId.getText().toString().trim())),
                Ui.outline(this, "Stop", v -> link.close())));
        card.addView(Ui.muted(this, "The node sends one text line per reading, e.g. ID=S-01,T=24.5,H=61,SM=32,PH=6.4,EC=1.2,L=18000,CO2=420,RAIN=0,WIND=2.1. "
                + "Bluetooth: pair the node in Android settings first (Serial Port Profile, e.g. HC-05/HC-06 or ESP32 BluetoothSerial). "
                + "USB: CDC-ACM devices (Arduino Uno/Leonardo/Micro, ESP32-S2/S3 native USB, Raspberry Pi Pico); CH340 and CP210x adapters are not supported. "
                + "Values are checked for plausibility and stored at most once a minute per sensor."));
        link.setListener(new org.hyf.farming.core.SerialLink.Listener() {
            @Override public void onStatus(String status, boolean connected) {
                if (linkStatus == null) return;
                linkStatus.setText(status);
                linkStatus.setTextColor(connected ? Ui.pal.primaryDark : Ui.pal.muted);
            }

            @Override public void onLine(String line, java.util.Map<String, Double> v, String id, boolean stored) {
                if (linkValues == null) return;
                linkCounts.setVisibility(View.VISIBLE);
                if (v.isEmpty()) {
                    linkCounts.setText(link.counts() + "\nUnreadable line: " + line);
                    return;
                }
                StringBuilder sb = new StringBuilder(id == null || id.isEmpty() ? "?" : id).append("  ");
                if (v.containsKey("temperature")) sb.append("🌡️ ").append(Ui.fmt(v.get("temperature"))).append("°C  ");
                if (v.containsKey("humidity")) sb.append("💧 ").append(Ui.fmt(v.get("humidity"))).append("%  ");
                if (v.containsKey("soil_moisture")) sb.append("🪴 ").append(Ui.fmt(v.get("soil_moisture"))).append("%  ");
                if (v.containsKey("ph")) sb.append("pH ").append(Ui.fmt(v.get("ph"))).append("  ");
                if (v.containsKey("ec")) sb.append("EC ").append(Ui.fmt2(v.get("ec"))).append("  ");
                if (v.containsKey("light")) sb.append("☀️ ").append(String.format(Locale.US, "%,.0f", v.get("light"))).append(" lux  ");
                if (v.containsKey("rain")) sb.append("🌧️ ").append(Ui.fmt(v.get("rain"))).append(" mm  ");
                if (v.containsKey("wind")) sb.append("💨 ").append(Ui.fmt(v.get("wind"))).append(" m/s");
                linkValues.setText(sb.toString().trim());
                linkValues.setVisibility(View.VISIBLE);
                linkCounts.setText(link.counts() + (stored ? " · just stored" : ""));
            }
        });
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void pickBluetooth(String defaultId) {
        if (!validId(defaultId)) return;
        if (!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH)) {
            Ui.info(this, "Bluetooth", "This device has no Bluetooth.");
            return;
        }
        List<android.bluetooth.BluetoothDevice> devs;
        try {
            devs = org.hyf.farming.core.SerialLink.paired();
        } catch (SecurityException e) {
            Ui.info(this, "Bluetooth", "Bluetooth permission was refused. Allow it in Android settings → Apps → High-Yield Farming.");
            return;
        }
        if (devs == null) {
            Ui.info(this, "Bluetooth", "Bluetooth is off. Switch it on, pair the sensor node in Android settings, then try again.");
            return;
        }
        if (devs.isEmpty()) {
            Ui.info(this, "Bluetooth", "No paired devices. Pair the sensor node in Android settings (PIN often 1234 or 0000), then try again.");
            return;
        }
        String[] names = new String[devs.size()];
        for (int i = 0; i < names.length; i++) names[i] = org.hyf.farming.core.SerialLink.label(devs.get(i));
        Ui.dialog(this, "🔵 Paired devices").setItems(names, (d, w) -> link.connectBluetooth(devs.get(w), defaultId))
                .setNegativeButton("Cancel", null).show();
    }

    private void pickUsb(String defaultId) {
        if (!validId(defaultId)) return;
        if (!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_USB_HOST)) {
            Ui.info(this, "USB-OTG", "This device does not support USB host (OTG) mode.");
            return;
        }
        List<android.hardware.usb.UsbDevice> devs = org.hyf.farming.core.SerialLink.usbDevices(this);
        if (devs.isEmpty()) {
            Ui.info(this, "USB-OTG", "No USB serial (CDC-ACM) device found. Connect the node with an OTG adapter and try again.");
            return;
        }
        String[] names = new String[devs.size()];
        for (int i = 0; i < names.length; i++) names[i] = org.hyf.farming.core.SerialLink.label(devs.get(i));
        String[] bauds = {"9600", "19200", "38400", "57600", "115200"};
        Ui.dialog(this, "🖇️ USB serial device").setItems(names, (d, w) -> {
            android.hardware.usb.UsbDevice dev = devs.get(w);
            Ui.dialog(this, "Baud rate").setItems(bauds, (d2, b) -> usbConnect(dev, Integer.parseInt(bauds[b]), defaultId))
                    .setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    private void usbConnect(android.hardware.usb.UsbDevice dev, int baud, String defaultId) {
        android.hardware.usb.UsbManager m = (android.hardware.usb.UsbManager) getSystemService(USB_SERVICE);
        if (m.hasPermission(dev)) {
            link.connectUsb(dev, baud, defaultId);
            return;
        }
        if (usbReceiver != null) unregisterReceiver(usbReceiver);
        usbReceiver = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context ctx, android.content.Intent i) {
                unregisterReceiver(this);
                usbReceiver = null;
                if (i.getBooleanExtra(android.hardware.usb.UsbManager.EXTRA_PERMISSION_GRANTED, false)) link.connectUsb(dev, baud, defaultId);
                else Ui.toast(SensorsActivity.this, "USB permission refused.");
            }
        };
        registerReceiver(usbReceiver, new android.content.IntentFilter(org.hyf.farming.core.SerialLink.USB_PERMISSION));
        android.content.Intent pi = new android.content.Intent(org.hyf.farming.core.SerialLink.USB_PERMISSION).setPackage(getPackageName());
        m.requestPermission(dev, android.app.PendingIntent.getBroadcast(this, 0, pi, 0));
    }

    private boolean validId(String id) {
        if (id.matches("[A-Za-z0-9_.-]{1,32}")) return true;
        Ui.toast(this, "Enter a sensor ID (letters, digits, - _ .).");
        return false;
    }

    @Override
    protected void onDestroy() {
        if (link != null) link.close();
        if (usbReceiver != null) {
            unregisterReceiver(usbReceiver);
            usbReceiver = null;
        }
        super.onDestroy();
    }

    private void list(LinearLayout c, List<Row> sensors) {
        LinearLayout card = Ui.section(c, "📋", "Sensor List", null, null);
        for (Row s : sensors) {
            boolean on = online(s);
            card.addView(Ui.listRow(this, on ? "🟢" : "🔴", s.s("id") + " · " + s.s("location"),
                    s.s("kind") + " · battery " + s.s("battery") + "% · last seen " + ago(s) + "\nCalibration: " + s.s("calibration"),
                    on ? "Online" : "Offline", v -> {
                        sensor = s.s("id");
                        selectTab(2);
                    }));
        }
    }

    private void monitor(LinearLayout c) {
        List<View> chips = list();
        for (Row s : db.rows("SELECT id FROM sensors ORDER BY id"))
            chips.add(Ui.toggle(this, s.s("id"), s.s("id").equals(sensor), v -> { sensor = s.s("id"); refresh(); }));
        c.addView(Ui.strip(this, chips));
        List<Row> h = Agro.lastHours(db, sensor, 24);
        LinearLayout card = Ui.section(c, "📈", "Trend (last 24 stored hours) · " + sensor, null, null);
        String[] x = new String[h.size()];
        double[] t = new double[h.size()], rh = new double[h.size()], sm = new double[h.size()];
        for (int i = 0; i < h.size(); i++) {
            x[i] = h.get(i).s("ts").substring(11);
            t[i] = h.get(i).d("temperature");
            rh[i] = h.get(i).d("humidity");
            sm[i] = h.get(i).d("soil_moisture");
        }
        card.addView(new LineChartView(this, x, 15, 40, 0, 100)
                .add(new LineChartView.Series("Temperature (°C)", t, Ui.RED, false, false))
                .add(new LineChartView.Series("Humidity (%RH)", rh, Ui.BLUE, true, false))
                .add(new LineChartView.Series("Soil moisture (%)", sm, Ui.pal.primary, true, false)));
        if (h.isEmpty()) card.addView(Ui.muted(this, "No readings stored for this sensor."));

        List<Row> sensors = db.rows("SELECT * FROM sensors");
        int on = 0;
        for (Row s : sensors) if (online(s)) on++;
        LinearLayout status = Ui.section(c, "🔋", "Sensor Status", null, null);
        LinearLayout row = Ui.hbox(this);
        row.addView(new DonutView(this, new double[]{on, sensors.size() - on}, new int[]{0xFF34A853, Ui.RED}, String.valueOf(sensors.size()), "Sensors"));
        LinearLayout leg = Ui.vbox(this);
        leg.setPadding(Ui.dp(this, 16), 0, 0, 0);
        leg.addView(Ui.text(this, "● Online  " + on, 15, 0xFF34A853, true));
        leg.addView(Ui.text(this, "● Offline  " + (sensors.size() - on), 15, Ui.RED, true));
        int low = (int) db.num("SELECT COUNT(*) FROM sensors WHERE battery<30");
        leg.addView(Ui.text(this, "● Low battery  " + low, 15, Ui.ORANGE, true));
        row.addView(leg, Ui.weight(1));
        status.addView(row);
    }

    // ------------------------------------------------------------------ alerts

    private void alerts(LinearLayout c, List<Row> sensors) {
        float tHigh = Prefs.flt(this, "thr_temp_high", 32f), smLow = Prefs.flt(this, "thr_soil_low", 20f), rhHigh = Prefs.flt(this, "thr_rh_high", 95f);
        LinearLayout list = Ui.section(c, "🔔", "Recent Alerts (local rules, last 24 h of stored data)", null, null);
        List<String[]> events = new ArrayList<>();
        for (Row s : sensors) {
            if (!online(s)) events.add(new String[]{"❗", s.s("id") + " offline", "Last seen " + ago(s) + " (" + s.s("last_seen") + ")"});
            if (s.i("battery") < 30) events.add(new String[]{"⚠️", s.s("id") + " battery low", s.s("battery") + "%"});
            Row m = db.row("SELECT MAX(temperature) t, MIN(soil_moisture) sm, MAX(humidity) rh FROM (SELECT * FROM readings WHERE sensor_id=? ORDER BY ts DESC LIMIT 24)", s.s("id"));
            if (m == null) continue;
            if (m.d("t") > tHigh) events.add(new String[]{"🌡️", s.s("id") + " high temperature", Ui.fmt(m.d("t")) + " °C > " + Ui.fmt(tHigh)});
            if (m.get("sm") != null && m.d("sm") < smLow) events.add(new String[]{"🪴", s.s("id") + " soil moisture low", Ui.fmt(m.d("sm")) + "% < " + Ui.fmt(smLow)});
            if (m.d("rh") > rhHigh) events.add(new String[]{"💧", s.s("id") + " humidity very high", Ui.fmt(m.d("rh")) + "% > " + Ui.fmt(rhHigh)});
        }
        if (events.isEmpty()) list.addView(Ui.muted(this, "✅ No alerts."));
        for (String[] e : events) list.addView(Ui.listRow(this, e[0], e[1], e[2], null, null));

        LinearLayout rules = Ui.section(c, "⚙️", "Alert thresholds", null, null);
        EditText a = Ui.number(this, "High temperature (°C)", Ui.fmt(tHigh));
        EditText b = Ui.number(this, "Low soil moisture (%)", Ui.fmt(smLow));
        EditText d = Ui.number(this, "High humidity (%RH)", Ui.fmt(rhHigh));
        rules.addView(Ui.muted(this, "High temperature (°C)"));
        rules.addView(a);
        rules.addView(Ui.muted(this, "Low soil moisture (%)"));
        rules.addView(b);
        rules.addView(Ui.muted(this, "High humidity (%RH)"));
        rules.addView(d);
        rules.addView(Ui.button(this, "Save thresholds", Ui.pal.primary, v -> {
            try {
                Prefs.setFlt(this, "thr_temp_high", Float.parseFloat(a.getText().toString()));
                Prefs.setFlt(this, "thr_soil_low", Float.parseFloat(b.getText().toString()));
                Prefs.setFlt(this, "thr_rh_high", Float.parseFloat(d.getText().toString()));
                Ui.toast(this, "Thresholds saved");
                refresh();
            } catch (NumberFormatException e) {
                Ui.toast(this, "Enter numbers only.");
            }
        }));
    }

    /** HW-02: records a calibration entry for a sensor (offset and note), kept with the sensor. */
    public static void calibrate(BaseActivity a, Db db, String sensorId, Runnable done) {
        LinearLayout f = Ui.form(a);
        f.addView(Ui.muted(a, "Compare the sensor with a reference instrument and record the result. Raw readings are not changed."));
        EditText ref = Ui.input(a, "Reference instrument (e.g. calibrated thermometer)", null);
        EditText off = Ui.input(a, "Observed offset (e.g. temperature +0.3 C)", null);
        f.addView(ref);
        f.addView(off);
        f.setGravity(Gravity.START);
        Ui.dialog(a, "Calibrate " + sensorId).setView(f).setPositiveButton("Save", (d, w) -> {
            String note = ref.getText().toString().trim() + " / " + off.getText().toString().trim() + " (" + Dates.today() + ")";
            db.exec("UPDATE sensors SET calibration=? WHERE id=?", note, sensorId);
            db.audit("sensor.calibrate", sensorId + " " + note);
            if (done != null) done.run();
        }).setNegativeButton("Cancel", null).show();
    }
}
