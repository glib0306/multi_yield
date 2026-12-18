package org.hyf.farming.core;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;

import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * HW-01: direct serial link to a field sensor node over Bluetooth Classic (SPP / RFCOMM) or USB-OTG (CDC-ACM).
 * <p>
 * The node sends one text line per reading, for example
 * {@code ID=S-01,T=24.5,H=61,SM=32,PH=6.4,EC=1.2,L=18000,CO2=420,RAIN=0,WIND=2.1}.
 * Keys are case-insensitive and may be separated by commas, semicolons or spaces. Readings are shown live and
 * stored at most once a minute per sensor (the latest values of that minute), so a node that sends every second
 * does not flood the database. No network connection is used.
 */
public final class SerialLink {
    public static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    public static final String USB_PERMISSION = "org.hyf.farming.USB_PERMISSION";
    private static final long STORE_EVERY_MS = 60_000;

    public interface Listener {
        void onStatus(String status, boolean connected);
        void onLine(String line, Map<String, Double> values, String sensorId, boolean stored);
    }

    /** Links that are open, so a database replacement can stop them first (see {@link #closeAll()}). */
    private static final java.util.Set<SerialLink> OPEN = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Listener listener;
    private volatile boolean running;
    /** Incremented on every connect and close; a reader thread only acts while its own generation is current. */
    private volatile int generation;
    private Thread thread;
    private volatile BluetoothSocket btSocket;
    private UsbDeviceConnection usbConn;
    private UsbInterface usbIface;
    private String linkName = "";
    private final Map<String, Long> lastStored = new LinkedHashMap<>();
    private int lines, stored, rejected;

    public SerialLink(Context c, Db db) {
        this.app = c.getApplicationContext();
    }

    /** Stops every open link, e.g. before the database file is replaced by a restore or rollback. */
    public static void closeAll() {
        java.util.List<SerialLink> links;
        synchronized (OPEN) {
            links = new java.util.ArrayList<>(OPEN);
        }
        for (SerialLink l : links) l.close();
    }

    public void setListener(Listener l) { listener = l; }

    public boolean connected() { return running; }

    public String name() { return linkName; }

    public String counts() {
        return String.format(Locale.US, "%d lines received · %d stored · %d unreadable", lines, stored, rejected);
    }

    // ------------------------------------------------------------------ parsing

    private static final String[][] KEYS = {
            {"temperature", "t", "temp", "temperature"},
            {"humidity", "h", "rh", "hum", "humidity"},
            {"soil_moisture", "sm", "soil", "moisture", "soil_moisture"},
            {"ph", "ph"},
            {"ec", "ec"},
            {"light", "l", "lux", "light"},
            {"co2", "co2"},
            {"rain", "rain", "r", "precip"},
            {"wind", "wind", "w", "ws"},
    };

    /** Parses one line into column → value. Unknown keys are ignored; returns empty when nothing is readable. */
    public static Map<String, Double> parse(String line, String[] idOut) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (line == null) return out;
        for (String tok : line.trim().split("[,;\\s]+")) {
            int eq = tok.indexOf('=');
            if (eq < 0) eq = tok.indexOf(':');
            if (eq <= 0 || eq == tok.length() - 1) continue;
            String k = tok.substring(0, eq).trim().toLowerCase(Locale.US);
            String v = tok.substring(eq + 1).trim();
            if (k.equals("id") || k.equals("sensor") || k.equals("node")) {
                if (idOut != null && v.matches("[A-Za-z0-9_.-]{1,32}")) idOut[0] = v;
                continue;
            }
            double d;
            try {
                d = Double.parseDouble(v);
            } catch (NumberFormatException e) {
                continue;
            }
            if (Double.isNaN(d) || Double.isInfinite(d)) continue;
            for (String[] col : KEYS)
                for (int i = 1; i < col.length; i++)
                    if (col[i].equals(k)) out.put(col[0], d);
        }
        return out;
    }

    /** Plausibility limits; out-of-range values are dropped rather than stored. */
    private static boolean plausible(String col, double v) {
        switch (col) {
            case "temperature": return v >= -40 && v <= 70;
            case "humidity": case "soil_moisture": return v >= 0 && v <= 100;
            case "ph": return v >= 0 && v <= 14;
            case "ec": return v >= 0 && v <= 50;
            case "light": return v >= 0 && v <= 200_000;
            case "co2": return v >= 0 && v <= 10_000;
            case "rain": return v >= 0 && v <= 500;
            case "wind": return v >= 0 && v <= 80;
            default: return false;
        }
    }

    void handle(String raw, String defaultId) {
        final String line = raw.trim();
        if (line.isEmpty()) return;
        lines++;
        String[] id = {defaultId};
        Map<String, Double> vals = parse(line, id);
        vals.entrySet().removeIf(e -> !plausible(e.getKey(), e.getValue()));
        boolean st = false;
        if (vals.isEmpty()) rejected++;
        else {
            try {
                st = store(id[0], vals);
            } catch (RuntimeException e) { // database closed, replaced or full: keep the link alive, report it
                status("Could not store reading: " + e.getMessage(), running);
            }
        }
        final boolean fst = st;
        Listener l = listener;
        String sid = id[0];
        main.post(() -> { if (l != null) l.onLine(line, vals, sid, fst); });
    }

    private synchronized boolean store(String sensorId, Map<String, Double> v) {
        Db db = Db.get(app); // fresh handle each time: a restore or rollback may have replaced the database
        long now = System.currentTimeMillis();
        Long last = lastStored.get(sensorId);
        if (last != null && now - last < STORE_EVERY_MS) return false;
        lastStored.put(sensorId, now);
        String ts = Dates.now();
        if (db.row("SELECT id FROM sensors WHERE id=?", sensorId) == null)
            db.exec("INSERT INTO sensors(id, name, location, kind, battery, x, y, calibration, last_seen, link) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    sensorId, sensorId, "Unplaced", "Serial node", 100, 0.5, 0.5, "Not recorded", ts, linkName);
        db.exec("INSERT INTO readings(sensor_id, ts, temperature, humidity, soil_moisture, ph, ec, light, co2, wind, rain, source) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                sensorId, ts, v.get("temperature"), v.get("humidity"), v.get("soil_moisture"), v.get("ph"), v.get("ec"),
                v.get("light"), v.get("co2"), v.get("wind"), v.get("rain"), "Serial " + linkName);
        db.exec("UPDATE sensors SET last_seen=?, link=? WHERE id=?", ts, linkName, sensorId);
        stored++;
        return true;
    }

    private void status(String s, boolean on) {
        Listener l = listener;
        main.post(() -> { if (l != null) l.onStatus(s, on); });
    }

    // ------------------------------------------------------------------ Bluetooth SPP

    /** Paired Bluetooth devices, or null when the device has no Bluetooth or it is off. */
    @SuppressLint("MissingPermission")
    public static List<BluetoothDevice> paired() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled()) return null;
        return new ArrayList<>(a.getBondedDevices());
    }

    @SuppressLint("MissingPermission")
    public static String label(BluetoothDevice d) {
        String n = d.getName();
        return (n == null ? "Unnamed" : n) + " (" + d.getAddress() + ")";
    }

    @SuppressLint("MissingPermission")
    public void connectBluetooth(BluetoothDevice dev, String defaultId) {
        close();
        final int gen = ++generation;
        running = true;
        register();
        linkName = "Bluetooth " + label(dev);
        status("Connecting to " + linkName + "…", false);
        thread = new Thread(() -> {
            BluetoothSocket s = null;
            try {
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                if (a != null) a.cancelDiscovery();
                s = dev.createRfcommSocketToServiceRecord(SPP);
                btSocket = s;
                if (gen != generation) return; // closed while creating the socket
                s.connect();
                if (gen != generation) return;
                status("Connected · " + linkName, true);
                readLines(s.getInputStream(), defaultId, gen);
                if (gen == generation) status("Device closed the link.", false);
            } catch (IOException e) {
                if (gen == generation) status("Bluetooth link failed: " + e.getMessage() + ". Is the node switched on and paired, and does it offer the Serial Port Profile?", false);
            } catch (SecurityException e) {
                if (gen == generation) status("Bluetooth permission was refused.", false);
            } finally {
                if (s != null) try {
                    s.close();
                } catch (IOException ignored) {
                }
                if (gen == generation) running = false;
            }
        }, "hyf-bt");
        thread.start();
    }

    private void readLines(InputStream in, String defaultId, int gen) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
        String line;
        while (gen == generation && (line = r.readLine()) != null) {
            if (line.length() > 512) line = line.substring(0, 512);
            handle(line, defaultId);
        }
    }

    // ------------------------------------------------------------------ USB-OTG CDC-ACM

    /** USB devices that expose a CDC data interface with a bulk IN endpoint. */
    public static List<UsbDevice> usbDevices(Context c) {
        List<UsbDevice> out = new ArrayList<>();
        UsbManager m = (UsbManager) c.getSystemService(Context.USB_SERVICE);
        if (m == null) return out;
        for (UsbDevice d : m.getDeviceList().values()) if (dataInterface(d) != null) out.add(d);
        return out;
    }

    public static String label(UsbDevice d) {
        String n = d.getProductName();
        return (n == null ? "USB device" : n) + String.format(Locale.US, " (%04X:%04X)", d.getVendorId(), d.getProductId());
    }

    private static UsbInterface dataInterface(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface f = d.getInterface(i);
            if (f.getInterfaceClass() == UsbConstants.USB_CLASS_CDC_DATA && bulkIn(f) != null) return f;
        }
        return null;
    }

    private static UsbEndpoint bulkIn(UsbInterface f) {
        for (int e = 0; e < f.getEndpointCount(); e++) {
            UsbEndpoint ep = f.getEndpoint(e);
            if (ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.getDirection() == UsbConstants.USB_DIR_IN) return ep;
        }
        return null;
    }

    /** Opens a CDC-ACM device at the given baud rate (8N1). The caller must already hold USB permission. */
    public void connectUsb(UsbDevice dev, int baud, String defaultId) {
        close();
        UsbManager m = (UsbManager) app.getSystemService(Context.USB_SERVICE);
        UsbInterface data = dataInterface(dev);
        if (m == null || data == null) {
            status("Not a CDC-ACM serial device.", false);
            return;
        }
        UsbDeviceConnection conn = m.openDevice(dev);
        if (conn == null) {
            status("USB permission missing or device busy.", false);
            return;
        }
        UsbInterface control = null;
        for (int i = 0; i < dev.getInterfaceCount(); i++)
            if (dev.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_COMM) control = dev.getInterface(i);
        if (!conn.claimInterface(data, true)) {
            conn.close();
            status("Could not claim the USB serial interface.", false);
            return;
        }
        if (control != null) {
            conn.claimInterface(control, true);
            int idx = control.getId();
            byte[] coding = {(byte) baud, (byte) (baud >> 8), (byte) (baud >> 16), (byte) (baud >> 24), 0, 0, 8}; // 1 stop, no parity, 8 bits
            conn.controlTransfer(0x21, 0x20, 0, idx, coding, coding.length, 1000);   // SET_LINE_CODING
            conn.controlTransfer(0x21, 0x22, 0x03, idx, null, 0, 1000);              // SET_CONTROL_LINE_STATE: DTR + RTS
        }
        usbConn = conn;
        usbIface = data;
        UsbEndpoint in = bulkIn(data);
        final int gen = ++generation;
        running = true;
        register();
        linkName = "USB " + label(dev);
        status("Connected · " + linkName + " · " + baud + " baud", true);
        thread = new Thread(() -> {
            byte[] buf = new byte[Math.max(64, in.getMaxPacketSize())];
            StringBuilder sb = new StringBuilder();
            try {
                while (gen == generation) {
                    int n = conn.bulkTransfer(in, buf, buf.length, 500);
                    if (n < 0) continue; // timeout
                    for (int i = 0; i < n; i++) {
                        char ch = (char) (buf[i] & 0x7F);
                        if (ch == '\n' || ch == '\r') {
                            if (sb.length() > 0) handle(sb.toString(), defaultId);
                            sb.setLength(0);
                        } else if (sb.length() < 512) sb.append(ch);
                    }
                }
            } finally {
                if (gen == generation) running = false;
            }
        }, "hyf-usb");
        thread.start();
    }

    // ------------------------------------------------------------------ close

    private void register() {
        synchronized (OPEN) {
            OPEN.add(this);
        }
    }

    public void close() {
        boolean was = running;
        generation++; // the current reader thread stops at its next check
        running = false;
        synchronized (OPEN) {
            OPEN.remove(this);
        }
        try {
            if (btSocket != null) btSocket.close();
        } catch (IOException ignored) {
        }
        btSocket = null;
        if (usbConn != null) {
            try {
                if (usbIface != null) usbConn.releaseInterface(usbIface);
            } catch (RuntimeException ignored) {
            }
            usbConn.close();
        }
        usbConn = null;
        usbIface = null;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(700);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        thread = null;
        if (was) status("Disconnected.", false);
    }

    /** Latest stored reading row for status display (may be null). */
    public Row latest(String sensorId) {
        return Db.get(app).row("SELECT * FROM readings WHERE sensor_id=? ORDER BY ts DESC, id DESC LIMIT 1", sensorId);
    }
}
