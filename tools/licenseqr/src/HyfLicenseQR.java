import org.hyf.farming.core.Qr;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * HYF License QR generator (LIC-02). Runs offline on the institute's administrative PC.
 * <p>
 * Signs a license for one installation (same hyf-signed-1 envelope and payload as tools/HyfSigner.java "license")
 * and writes it twice: as a .hyflicense file and as a QR code .bmp image. The farmer imports either file in the
 * app (My Account › License › Import license). Before saving, the tool reads the QR back from the image and checks
 * the signature with the public key, so a faulty image is never handed out.
 */
public class HyfLicenseQR extends JFrame {
    private static final String[] FEATURES = {"forecast", "question", "registration", "request"};
    private static final String[] FEATURE_NAMES = {"Forecast", "Question Service", "Product Registration", "Purchase Request"};
    private static final Color GREEN = new Color(0x1B5E20), LIGHT = new Color(0xF1F8E9);

    private final Preferences prefs = Preferences.userNodeForPackage(HyfLicenseQR.class);
    private final JTextField keyFile = new JTextField(28), pubFile = new JTextField(28), outDir = new JTextField(28);
    private final JTextField installId = new JTextField(20), serial = new JTextField(20);
    private final JTextField from = new JTextField(10), until = new JTextField(10);
    private final JCheckBox[] ents = new JCheckBox[FEATURES.length];
    private final JCheckBox withKid = new JCheckBox("Name the signing key (kid) in the license — needed after a key rotation");
    private final JLabel preview = new JLabel("", SwingConstants.CENTER);
    private final JTextArea log = new JTextArea(7, 40);

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--cli")) {
            System.exit(cli(args));
            return;
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new HyfLicenseQR().setVisible(true));
    }

    HyfLicenseQR() {
        super("HYF License QR Generator");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setIconImage(appIcon());
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));
        setContentPane(root);

        JLabel title = new JLabel("<html><span style='font-size:16pt;color:#1B5E20'><b>High-Yield Farming</b></span>"
                + "<br><span style='color:#555'>Offline license issuing · signed QR code (.bmp) and .hyflicense file</span></html>");
        root.add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;
        row = section(form, g, row, "Keys");
        row = fileRow(form, g, row, "Signing key (private.pk8.b64)", keyFile, false, "key");
        row = fileRow(form, g, row, "Public key for self-check (public.b64)", pubFile, false, "pub");
        g.gridx = 1; g.gridy = row++; g.gridwidth = 2;
        form.add(withKid, g);
        g.gridwidth = 1;

        row = section(form, g, row, "License");
        row = textRow(form, g, row, "Installation ID (from the farmer's app)", installId);
        installId.setToolTipText("My Account › License › Installation ID, e.g. 9618-3892-9666-4060");
        JPanel boxes = new JPanel(new GridLayout(2, 2, 8, 2));
        for (int i = 0; i < FEATURES.length; i++) {
            ents[i] = new JCheckBox(FEATURE_NAMES[i], true);
            boxes.add(ents[i]);
        }
        g.gridx = 0; g.gridy = row;
        form.add(new JLabel("Entitlements"), g);
        g.gridx = 1; g.gridwidth = 2;
        form.add(boxes, g);
        g.gridwidth = 1;
        row++;
        JPanel dates = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        dates.add(from);
        dates.add(new JLabel("to"));
        dates.add(until);
        JButton six = new JButton("6 months"), year = new JButton("1 year");
        six.addActionListener(e -> period(6));
        year.addActionListener(e -> period(12));
        dates.add(six);
        dates.add(year);
        g.gridx = 0; g.gridy = row;
        form.add(new JLabel("Valid (yyyy-MM-dd)"), g);
        g.gridx = 1; g.gridwidth = 2;
        form.add(dates, g);
        g.gridwidth = 1;
        row++;
        JPanel ser = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        ser.add(serial);
        JButton newSerial = new JButton("New");
        newSerial.addActionListener(e -> serial.setText(newSerial()));
        ser.add(newSerial);
        g.gridx = 0; g.gridy = row;
        form.add(new JLabel("Serial number"), g);
        g.gridx = 1; g.gridwidth = 2;
        form.add(ser, g);
        g.gridwidth = 1;
        row++;
        row = section(form, g, row, "Output");
        row = fileRow(form, g, row, "Output folder", outDir, true, "out");

        JButton gen = new JButton("Generate license QR");
        gen.setFont(gen.getFont().deriveFont(Font.BOLD, 14f));
        gen.setForeground(GREEN);
        gen.addActionListener(e -> generate());
        JButton open = new JButton("Open output folder");
        open.addActionListener(e -> {
            try {
                Desktop.getDesktop().open(new File(outDir.getText().trim()));
            } catch (Exception ex) {
                say("Cannot open folder: " + ex.getMessage());
            }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actions.add(gen);
        actions.add(open);
        g.gridx = 1; g.gridy = row++; g.gridwidth = 2;
        form.add(actions, g);
        root.add(form, BorderLayout.CENTER);

        preview.setPreferredSize(new Dimension(340, 340));
        preview.setOpaque(true);
        preview.setBackground(LIGHT);
        preview.setBorder(BorderFactory.createTitledBorder("QR preview"));
        preview.setText("<html><center>The QR code appears here<br>after generating.</center></html>");
        root.add(preview, BorderLayout.EAST);

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        root.add(new JScrollPane(log), BorderLayout.SOUTH);

        keyFile.setText(prefs.get("key", ""));
        pubFile.setText(prefs.get("pub", ""));
        outDir.setText(prefs.get("out", System.getProperty("user.home")));
        withKid.setSelected(prefs.getBoolean("kid", false));
        from.setText(LocalDate.now().toString());
        period(6);
        serial.setText(newSerial());
        say("Fill in the installation ID, check the entitlements and dates, then press Generate.\n"
                + "Keep private.pk8.b64 on this offline PC only. Never send it to anyone.");
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    /** Green rounded square with a white QR-like mark, drawn in code (no image files needed). */
    private static Image appIcon() {
        BufferedImage im = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(GREEN);
        g.fillRoundRect(0, 0, 64, 64, 18, 18);
        g.setColor(Color.WHITE);
        int[][] corners = {{10, 10}, {38, 10}, {10, 38}};
        for (int[] c : corners) {
            g.fillRect(c[0], c[1], 16, 16);
            g.setColor(GREEN);
            g.fillRect(c[0] + 3, c[1] + 3, 10, 10);
            g.setColor(Color.WHITE);
            g.fillRect(c[0] + 5, c[1] + 5, 6, 6);
        }
        g.fillRect(40, 40, 6, 6);
        g.fillRect(48, 48, 6, 6);
        g.fillRect(48, 38, 4, 4);
        g.dispose();
        return im;
    }

    // ------------------------------------------------------------------ layout helpers

    private int section(JPanel p, GridBagConstraints g, int row, String name) {
        JLabel l = new JLabel(name);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 13f));
        l.setForeground(GREEN);
        g.gridx = 0; g.gridy = row; g.gridwidth = 3;
        p.add(l, g);
        g.gridwidth = 1;
        return row + 1;
    }

    private int textRow(JPanel p, GridBagConstraints g, int row, String label, JTextField f) {
        g.gridx = 0; g.gridy = row;
        p.add(new JLabel(label), g);
        g.gridx = 1; g.gridwidth = 2;
        p.add(f, g);
        g.gridwidth = 1;
        return row + 1;
    }

    private int fileRow(JPanel p, GridBagConstraints g, int row, String label, JTextField f, boolean dir, String pref) {
        g.gridx = 0; g.gridy = row;
        p.add(new JLabel(label), g);
        g.gridx = 1;
        p.add(f, g);
        JButton b = new JButton("Browse…");
        b.addActionListener(e -> {
            JFileChooser ch = new JFileChooser(f.getText().isEmpty() ? null : new File(f.getText()));
            ch.setFileSelectionMode(dir ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
            if (ch.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                f.setText(ch.getSelectedFile().getAbsolutePath());
                prefs.put(pref, f.getText());
            }
        });
        g.gridx = 2;
        p.add(b, g);
        return row + 1;
    }

    private void period(int months) {
        try {
            LocalDate f = LocalDate.parse(from.getText().trim());
            until.setText(f.plusMonths(months).minusDays(1).toString());
        } catch (Exception e) {
            say("Enter the start date as yyyy-MM-dd first.");
        }
    }

    private static String newSerial() {
        return "LIC-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + String.format("%04d", new SecureRandom().nextInt(10000));
    }

    private void say(String s) {
        log.append(s + "\n");
        log.setCaretPosition(log.getDocument().getLength());
    }

    // ------------------------------------------------------------------ generate

    private void generate() {
        try {
            String id = installId.getText().trim();
            if (!id.matches("\\d{4}-\\d{4}-\\d{4}-\\d{4}"))
                throw new IllegalArgumentException("Installation ID must look like 1234-5678-9012-3456 (copy it from the farmer's app).");
            List<String> chosen = new ArrayList<>();
            for (int i = 0; i < FEATURES.length; i++) if (ents[i].isSelected()) chosen.add(FEATURES[i]);
            if (chosen.isEmpty()) throw new IllegalArgumentException("Choose at least one entitlement.");
            LocalDate f = LocalDate.parse(from.getText().trim()), u = LocalDate.parse(until.getText().trim());
            if (u.isBefore(f)) throw new IllegalArgumentException("'Valid until' is before 'valid from'.");
            if (u.isAfter(f.plusMonths(13))) throw new IllegalArgumentException("Licenses are issued for six months or one year; the period is longer than 13 months.");
            String ser = serial.getText().trim();
            if (!ser.matches("[A-Za-z0-9_.-]{3,40}")) throw new IllegalArgumentException("Serial: 3-40 letters, digits, - _ .");
            File keyF = new File(keyFile.getText().trim());
            if (!keyF.isFile()) throw new IllegalArgumentException("Choose the signing key file (private.pk8.b64).");
            File out = new File(outDir.getText().trim());
            if (!out.isDirectory()) throw new IllegalArgumentException("Choose an existing output folder.");
            byte[] pubDer = pubFile.getText().trim().isEmpty() ? null : readB64(new File(pubFile.getText().trim()));
            if (withKid.isSelected() && pubDer == null) throw new IllegalArgumentException("Naming the key (kid) needs the matching public key file.");
            prefs.put("key", keyF.getAbsolutePath());
            prefs.put("pub", pubFile.getText().trim());
            prefs.put("out", out.getAbsolutePath());
            prefs.putBoolean("kid", withKid.isSelected());

            if (!confirmOverwrite(out, ser, id)) return;
            Issued res = issue(keyF, pubDer, withKid.isSelected(), id, chosen, f, u, ser, out);
            BufferedImage img = res.image;
            int size = img.getWidth(), n = res.modules;
            String verified = res.verified;
            File bmp = res.bmp, lic = res.lic, logF = res.log;
            int shown = Math.min(320, size);
            preview.setText(null);
            preview.setIcon(new ImageIcon(img.getScaledInstance(shown, shown, Image.SCALE_FAST)));
            say("\n✔ License " + ser + " for " + id + " (" + String.join(", ", chosen) + ", " + f + " → " + u + ")");
            say("  QR: version " + ((n - 17) / 4) + ", " + n + "×" + n + " modules, " + res.bytes + " bytes · read-back OK · signature " + verified);
            say("  Wrote " + bmp.getAbsolutePath());
            say("  Wrote " + lic.getAbsolutePath());
            say("  Logged in " + logF.getName() + ". Copy the .bmp (or .hyflicense) to the farmer's phone; import it in My Account › License.");
            serial.setText(newSerial());
        } catch (Exception ex) {
            say("✖ " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Not generated", JOptionPane.ERROR_MESSAGE);
        }
    }

    private boolean confirmOverwrite(File out, String ser, String id) {
        String base = ser + "_" + id;
        boolean exists = new File(out, base + ".hyflicense").exists() || new File(out, base + ".bmp").exists();
        return !exists || JOptionPane.showConfirmDialog(this, "Files for " + base + " exist. Overwrite?", "Overwrite",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    static final class Issued {
        BufferedImage image;
        int modules, bytes;
        String verified;
        File bmp, lic, log;
    }

    /** Signs the license, renders and self-checks the QR, then writes .bmp, .hyflicense and the CSV log line. */
    static Issued issue(File keyF, byte[] pubDer, boolean withKid, String id, List<String> chosen, LocalDate f, LocalDate u,
                        String ser, File out) throws Exception {
        PublicKey pub = pubDer == null ? null : KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(pubDer));
        if (withKid && pubDer == null) throw new IllegalArgumentException("Naming the key (kid) needs the matching public key file.");
        if (!id.matches("\\d{4}-\\d{4}-\\d{4}-\\d{4}")) throw new IllegalArgumentException("Installation ID must look like 1234-5678-9012-3456.");
        if (!ser.matches("[A-Za-z0-9_.-]{3,40}")) throw new IllegalArgumentException("Serial: 3-40 letters, digits, - _ .");
        if (u.isBefore(f)) throw new IllegalArgumentException("'Valid until' is before 'valid from'.");
        for (String e : chosen)
            if (!java.util.Arrays.asList(FEATURES).contains(e)) throw new IllegalArgumentException("Unknown entitlement " + e);
        StringBuilder arr = new StringBuilder("[");
        for (int i = 0; i < chosen.size(); i++) arr.append(i > 0 ? "," : "").append(q(chosen.get(i)));
        arr.append(']');
        String payload = "{\"serial\":" + q(ser) + ",\"installation\":" + q(id) + ",\"entitlements\":" + arr
                + ",\"valid_from\":" + q(f.toString()) + ",\"valid_until\":" + q(u.toString()) + ",\"issued\":" + q(LocalDate.now().toString()) + "}";
        PrivateKey key = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(readB64(keyF)));
        String env = envelope(key, payload, withKid ? kid(pubDer) : null);

        // QR image: level M, 6 px per module, 4-module quiet zone
        boolean[][] m = Qr.encode(env, Qr.M);
        int scale = 6, border = 4, n = m.length, size = (n + 2 * border) * scale;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                int my = y / scale - border, mx = x / scale - border;
                boolean dark = my >= 0 && my < n && mx >= 0 && mx < n && m[my][mx];
                img.setRGB(x, y, dark ? 0x000000 : 0xFFFFFF);
            }

        // self-check: read the QR back and verify the signature before anything is written
        int[] px = img.getRGB(0, 0, size, size, null, 0, size);
        String back = Qr.decodePixels(px, size, size);
        if (!back.equals(env)) throw new IllegalStateException("Self-check failed: the QR code does not read back correctly.");
        String verified = "not checked (no public key given)";
        if (pub != null) {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(pub);
            s.update(payload.getBytes(StandardCharsets.UTF_8));
            if (!s.verify(Base64.getDecoder().decode(field(env, "sig"))))
                throw new IllegalStateException("Self-check failed: the public key does not match the signing key.");
            verified = "OK (key " + kid(pubDer) + ")";
        }

        String base = ser + "_" + id;
        File lic = new File(out, base + ".hyflicense"), bmp = new File(out, base + ".bmp");
        Files.write(lic.toPath(), env.getBytes(StandardCharsets.UTF_8));
        // 1-bit black/white BMP: small (tens of KB) and lossless
        BufferedImage bw = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_BINARY);
        bw.getGraphics().drawImage(img, 0, 0, null);
        if (!ImageIO.write(bw, "bmp", bmp)) throw new IllegalStateException("No BMP writer available.");
        File logF = new File(out, "issued_licenses.csv");
        boolean head = !logF.exists();
        Files.write(logF.toPath(), ((head ? "issued,serial,installation,entitlements,valid_from,valid_until,kid\n" : "")
                        + LocalDate.now() + "," + ser + "," + id + "," + String.join(" ", chosen) + "," + f + "," + u + ","
                        + (withKid ? kid(pubDer) : "") + "\n").getBytes(StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);

        Issued r = new Issued();
        r.image = img;
        r.modules = n;
        r.bytes = env.length();
        r.verified = verified;
        r.bmp = bmp;
        r.lic = lic;
        r.log = logF;
        return r;
    }

    /** --cli key.pk8.b64 public.b64|- installationId ents(csv) from until serial outDir [--kid] */
    static int cli(String[] a) {
        try {
            if (a.length < 9) {
                System.err.println("usage: --cli <private.pk8.b64> <public.b64|-> <installationId> <ents csv> <from> <until> <serial> <outDir> [--kid]");
                return 2;
            }
            byte[] pub = a[2].equals("-") ? null : readB64(new File(a[2]));
            List<String> ents = new ArrayList<>(java.util.Arrays.asList(a[4].split(",")));
            Issued r = issue(new File(a[1]), pub, a.length > 9 && a[9].equals("--kid"), a[3], ents,
                    LocalDate.parse(a[5]), LocalDate.parse(a[6]), a[7], new File(a[8]));
            System.out.println("OK " + r.bmp + " " + r.lic + " version " + ((r.modules - 17) / 4) + " signature " + r.verified);
            return 0;
        } catch (Exception e) {
            System.err.println("ERROR " + e.getMessage());
            return 1;
        }
    }

    // ------------------------------------------------------------------ crypto (same format as tools/HyfSigner.java)

    static byte[] readB64(File f) throws Exception {
        return Base64.getMimeDecoder().decode(new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim());
    }

    static String kid(byte[] spki) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(spki)).substring(0, 16);
    }

    static String envelope(PrivateKey k, String payload, String kid) throws Exception {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(k);
        s.update(bytes);
        return "{\"format\":\"hyf-signed-1\",\"type\":\"license\"" + (kid == null ? "" : ",\"kid\":" + q(kid)) + ",\"payload\":" + q(payload)
                + ",\"sha256\":" + q(hex(MessageDigest.getInstance("SHA-256").digest(bytes))) + ",\"sig\":" + q(Base64.getEncoder().encodeToString(s.sign())) + "}";
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    static String field(String json, String name) {
        String k = "\"" + name + "\":\"";
        int i = json.indexOf(k);
        return json.substring(i + k.length(), json.indexOf('"', i + k.length()));
    }

    static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
