import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.LocalDate;
import java.util.Base64;

/**
 * HYF institutional signing tool (SEC-02 / PKG-01 / LIC-02). Runs offline on an authorised administrative PC.
 * Requires JDK 11+ (single-file launch):
 *
 *   java tools/HyfSigner.java genkey  <outDir>
 *   java tools/HyfSigner.java license <private.pk8.b64> <installationId> <entitlements csv> <validFrom> <validUntil> <serial> <out.hyflicense>
 *   java tools/HyfSigner.java answer  <private.pk8.b64> <packageId> <expertName> <answerTextFile> <out.hyfanswer>
 *   java tools/HyfSigner.java sign    <private.pk8.b64> <type> <payload.json> <out>
 *   java tools/HyfSigner.java open    <enc_private.pk8.b64> <in.hyfquery> <out.json>
 *   java tools/HyfSigner.java pack    <private.pk8.b64> <type> <payload.json> <filesDir> <out>      (embeds every file under filesDir)
 *   java tools/HyfSigner.java voucher <private.pk8.b64> <installationId> <amount> <serial> <out.hyfvoucher>
 *   java tools/HyfSigner.java update  <private.pk8.b64> <packageId> <app.apk> <versionCode> <versionName> <notes> <out.hyfupdate>
 *   java tools/HyfSigner.java keys    <private.pk8.b64> <packageId> <out.hyfkeys> [--add new_public.b64]... [--revoke-key kid]...
 *                                     [--revoke-license serial]... [--revoke-package id]... [--revoke-voucher serial]... [--reason text]
 *   java tools/HyfSigner.java kid     <public.b64>                         (prints the 16-hex key id)
 *   java tools/HyfSigner.java verify  <public.b64> <signed file>           (checks a package before distribution)
 *
 * Any signing command accepts "--kid <public.b64>" to name the signing key in the envelope (needed after key rotation:
 * the app then checks that exact key). Embedded files are verified by SHA-256 on import; keep a package under 60 MB of files.
 * Package types: knowledge, forecast, catalog, notice, book, map, ai, update, keys, license, answer, voucher.
 *
 * Entitlements: forecast, question, registration, request. Dates are ISO yyyy-MM-dd.
 * The matching public key (public.b64) must be copied to app/src/main/res/raw/institution_pub.txt.
 */
public class HyfSigner {
    static String kidOf = null;

    public static void main(String[] args) throws Exception {
        java.util.List<String> rest = new java.util.ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--kid") && i + 1 < args.length) kidOf = kid(readB64(args[++i]));
            else rest.add(args[i]);
        }
        String[] a = rest.toArray(new String[0]);
        if (a.length == 0) {
            usage();
            return;
        }
        switch (a[0]) {
            case "genkey": {
                Path dir = Paths.get(a[1]);
                Files.createDirectories(dir);
                KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
                g.initialize(new ECGenParameterSpec("secp256r1"));
                KeyPair kp = g.generateKeyPair();
                Files.write(dir.resolve("private.pk8.b64"), b64(kp.getPrivate().getEncoded()).getBytes(StandardCharsets.US_ASCII));
                Files.write(dir.resolve("public.b64"), b64(kp.getPublic().getEncoded()).getBytes(StandardCharsets.US_ASCII));
                KeyPair enc = g.generateKeyPair();
                Files.write(dir.resolve("enc_private.pk8.b64"), b64(enc.getPrivate().getEncoded()).getBytes(StandardCharsets.US_ASCII));
                Files.write(dir.resolve("enc_public.b64"), b64(enc.getPublic().getEncoded()).getBytes(StandardCharsets.US_ASCII));
                System.out.println("Wrote signing pair private.pk8.b64 (KEEP SECRET) / public.b64 and encryption pair "
                        + "enc_private.pk8.b64 (KEEP SECRET) / enc_public.b64 in " + dir);
                break;
            }
            case "open": {
                String env = new String(Files.readAllBytes(Paths.get(a[2])), StandardCharsets.UTF_8);
                byte[] plain = open(key(a[1]), env);
                Files.write(Paths.get(a[3]), plain);
                System.out.println("Decrypted and verified " + a[2] + " -> " + a[3]);
                break;
            }
            case "license": {
                String[] ents = a[3].split(",");
                StringBuilder arr = new StringBuilder("[");
                for (int i = 0; i < ents.length; i++) arr.append(i > 0 ? "," : "").append(q(ents[i].trim()));
                arr.append("]");
                String payload = "{\"serial\":" + q(a[6]) + ",\"installation\":" + q(a[2]) + ",\"entitlements\":" + arr
                        + ",\"valid_from\":" + q(a[4]) + ",\"valid_until\":" + q(a[5]) + ",\"issued\":" + q(LocalDate.now().toString()) + "}";
                write(a[7], envelope(key(a[1]), "license", payload));
                break;
            }
            case "answer": {
                String text = new String(Files.readAllBytes(Paths.get(a[4])), StandardCharsets.UTF_8).trim();
                String payload = "{\"package_id\":" + q(a[2]) + ",\"expert\":" + q(a[3]) + ",\"answer\":" + q(text)
                        + ",\"answered\":" + q(LocalDate.now().toString()) + "}";
                write(a[5], envelope(key(a[1]), "answer", payload));
                break;
            }
            case "sign": {
                String payload = new String(Files.readAllBytes(Paths.get(a[3])), StandardCharsets.UTF_8).trim();
                write(a[4], envelope(key(a[1]), a[2], payload));
                break;
            }
            case "pack": {
                String payload = new String(Files.readAllBytes(Paths.get(a[3])), StandardCharsets.UTF_8).trim();
                if (!payload.endsWith("}")) throw new IllegalArgumentException("payload must be a JSON object");
                if (payload.contains("\"files\"")) throw new IllegalArgumentException("payload already has a \"files\" member");
                Path root = Paths.get(a[4]);
                StringBuilder files = new StringBuilder("[");
                long total = 0;
                java.util.List<Path> list = new java.util.ArrayList<>();
                try (java.util.stream.Stream<Path> st = Files.walk(root)) {
                    st.filter(Files::isRegularFile).sorted().forEach(list::add);
                }
                for (Path f : list) {
                    String name = root.relativize(f).toString().replace('\\', '/');
                    if (!name.matches("[A-Za-z0-9_./-]{1,200}") || name.contains(".."))
                        throw new IllegalArgumentException("unsupported file name (use letters, digits, _ . / -): " + name);
                    byte[] b = Files.readAllBytes(f);
                    total += b.length;
                    files.append(files.length() > 1 ? "," : "").append("{\"name\":").append(q(name)).append(",\"sha256\":")
                            .append(q(hex(MessageDigest.getInstance("SHA-256").digest(b)))).append(",\"data\":").append(q(b64(b))).append('}');
                    System.out.println("  + " + name + " (" + b.length + " bytes)");
                }
                if (total > 60L << 20) throw new IllegalArgumentException("files total " + (total >> 20) + " MB; the app accepts at most 60 MB");
                files.append(']');
                String body = payload.substring(0, payload.length() - 1).trim();
                payload = body + (body.endsWith("{") ? "" : ",") + "\"files\":" + files + "}";
                write(a[5], envelope(key(a[1]), a[2], payload));
                break;
            }
            case "voucher": {
                double amount = Double.parseDouble(a[3]);
                if (!(amount > 0)) throw new IllegalArgumentException("amount must be positive");
                String payload = "{\"serial\":" + q(a[4]) + ",\"installation\":" + q(a[2]) + ",\"amount\":" + amount
                        + ",\"issued\":" + q(LocalDate.now().toString()) + "}";
                write(a[5], envelope(key(a[1]), "voucher", payload));
                break;
            }
            case "update": {
                byte[] apk = Files.readAllBytes(Paths.get(a[3]));
                String payload = "{\"package_id\":" + q(a[2]) + ",\"schema_version\":2,\"version_code\":" + Integer.parseInt(a[4])
                        + ",\"version_name\":" + q(a[5]) + ",\"notes\":" + q(a[6]) + ",\"size\":" + apk.length
                        + ",\"apk_sha256\":" + q(hex(MessageDigest.getInstance("SHA-256").digest(apk))) + "}";
                write(a[7], envelope(key(a[1]), "update", payload));
                System.out.println("Distribute the APK file itself next to this manifest; the app checks it against the SHA-256.");
                break;
            }
            case "keys": {
                StringBuilder add = new StringBuilder("[");
                java.util.Map<String, StringBuilder> rev = new java.util.LinkedHashMap<>();
                String reason = "";
                for (int i = 4; i < a.length; i++) {
                    String opt = a[i], val = i + 1 < a.length ? a[++i] : null;
                    if (val == null) throw new IllegalArgumentException("missing value for " + opt);
                    switch (opt) {
                        case "--add": {
                            byte[] spki = readB64(val);
                            KeyFactory.getInstance("EC").generatePublic(new java.security.spec.X509EncodedKeySpec(spki));
                            add.append(add.length() > 1 ? "," : "").append("{\"pub\":").append(q(b64(spki))).append(",\"purpose\":\"signing\"}");
                            System.out.println("  + key " + kid(spki));
                            break;
                        }
                        case "--revoke-key": case "--revoke-license": case "--revoke-package": case "--revoke-voucher": {
                            String k = "revoke_" + opt.substring(9) + "s";
                            StringBuilder sb = rev.computeIfAbsent(k, x -> new StringBuilder());
                            sb.append(sb.length() > 0 ? "," : "").append(q(val));
                            break;
                        }
                        case "--reason": reason = val; break;
                        default: throw new IllegalArgumentException("unknown option " + opt);
                    }
                }
                StringBuilder payload = new StringBuilder("{\"package_id\":" + q(a[2]) + ",\"reason\":" + q(reason) + ",\"add\":" + add + "]");
                for (java.util.Map.Entry<String, StringBuilder> e : rev.entrySet())
                    payload.append(",").append(q(e.getKey())).append(":[").append(e.getValue()).append("]");
                payload.append(",\"issued\":").append(q(LocalDate.now().toString())).append("}");
                write(a[3], envelope(key(a[1]), "keys", payload.toString()));
                System.out.println("Sign key updates with a key the devices already trust. The app refuses an update that would leave no trusted key.");
                break;
            }
            case "kid":
                System.out.println(kid(readB64(a[1])));
                break;
            case "verify": {
                String env = new String(Files.readAllBytes(Paths.get(a[2])), StandardCharsets.UTF_8);
                String payload = unq(env, "payload");
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                if (!hex(MessageDigest.getInstance("SHA-256").digest(bytes)).equalsIgnoreCase(field(env, "sha256")))
                    throw new IllegalStateException("SHA-256 mismatch");
                Signature s = Signature.getInstance("SHA256withECDSA");
                s.initVerify(KeyFactory.getInstance("EC").generatePublic(new java.security.spec.X509EncodedKeySpec(readB64(a[1]))));
                s.update(bytes);
                if (!s.verify(Base64.getMimeDecoder().decode(field(env, "sig")))) throw new IllegalStateException("BAD SIGNATURE");
                System.out.println("OK: type " + field(env, "type") + ", " + bytes.length + " payload bytes, signed by " + kid(readB64(a[1])));
                break;
            }
            default:
                usage();
        }
    }

    static byte[] readB64(String file) throws Exception {
        return Base64.getMimeDecoder().decode(new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.US_ASCII).trim());
    }

    /** Key id as the app computes it: first 16 hex digits of SHA-256(SubjectPublicKeyInfo). */
    static String kid(byte[] spki) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(spki)).substring(0, 16);
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    /** Reads a JSON string member written by {@link #q}, undoing its escapes. */
    static String unq(String json, String name) {
        String k = "\"" + name + "\":\"";
        int i = json.indexOf(k);
        if (i < 0) throw new IllegalArgumentException("Missing field " + name);
        StringBuilder sb = new StringBuilder();
        for (int j = i + k.length(); j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '"') return sb.toString();
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            char e = json.charAt(++j);
            switch (e) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u': sb.append((char) Integer.parseInt(json.substring(j + 1, j + 5), 16)); j += 4; break;
                default: sb.append(e);
            }
        }
        throw new IllegalArgumentException("Unterminated field " + name);
    }

    static void usage() {
        System.out.println("usage: genkey <dir> | license <key> <installationId> <ents> <from> <until> <serial> <out> | "
                + "answer <key> <packageId> <expert> <answer.txt> <out> | sign <key> <type> <payload.json> <out> | "
                + "pack <key> <type> <payload.json> <filesDir> <out> | voucher <key> <installationId> <amount> <serial> <out> | "
                + "update <key> <packageId> <apk> <versionCode> <versionName> <notes> <out> | "
                + "keys <key> <packageId> <out> [--add pub.b64] [--revoke-key kid] [--revoke-license s] [--revoke-package id] [--revoke-voucher s] [--reason t] | "
                + "kid <public.b64> | verify <public.b64> <file>   (signing commands accept --kid <public.b64>)");
    }

    static PrivateKey key(String file) throws Exception {
        byte[] der = Base64.getMimeDecoder().decode(new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.US_ASCII).trim());
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    static String envelope(PrivateKey k, String type, String payload) throws Exception {
        payload = withSignedType(type, payload);
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(k);
        s.update(bytes);
        StringBuilder hex = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format("%02x", x & 0xff));
        return "{\"format\":\"hyf-signed-1\",\"type\":" + q(type) + (kidOf == null ? "" : ",\"kid\":" + q(kidOf)) + ",\"payload\":" + q(payload)
                + ",\"sha256\":" + q(hex.toString()) + ",\"sig\":" + q(b64(s.sign())) + "}";
    }

    /**
     * Packages (payloads with a top-level "package_id") must carry their type inside the signed payload, because the
     * envelope's "type" is not signed. Adds it when missing; rejects a payload whose own type disagrees.
     */
    static String withSignedType(String type, String payload) {
        String t = payload.trim();
        if (!t.startsWith("{") || topLevelValue(t, "package_id") == null) return payload;
        String own = topLevelValue(t, "type");
        if (own != null) {
            if (!own.equals(q(type))) throw new IllegalArgumentException("payload \"type\" " + own + " does not match " + q(type));
            return payload;
        }
        String rest = t.substring(1).trim();
        return "{\"type\":" + q(type) + (rest.startsWith("}") ? "" : ",") + rest;
    }

    /** Raw JSON text of a top-level member's value (strings keep their quotes), or null. Depth- and string-aware. */
    static String topLevelValue(String json, String key) {
        int depth = 0;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') {
                int end = i + 1;
                while (end < json.length() && json.charAt(end) != '"') end += json.charAt(end) == '\\' ? 2 : 1;
                String name = json.substring(i + 1, Math.min(end, json.length()));
                int j = end + 1;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                if (depth == 1 && j < json.length() && json.charAt(j) == ':' && name.equals(key)) {
                    int v = j + 1;
                    while (v < json.length() && Character.isWhitespace(json.charAt(v))) v++;
                    int ve = v;
                    if (ve < json.length() && json.charAt(ve) == '"') {
                        ve++;
                        while (ve < json.length() && json.charAt(ve) != '"') ve += json.charAt(ve) == '\\' ? 2 : 1;
                        ve++;
                    } else while (ve < json.length() && ",}".indexOf(json.charAt(ve)) < 0) ve++;
                    return json.substring(v, Math.min(ve, json.length())).trim();
                }
                i = end;
            } else if (c == '{' || c == '[') depth++;
            else if (c == '}' || c == ']') depth--;
        }
        return null;
    }

    /** Opens a hyf-sealed-1 envelope (ECIES P-256 / SHA-256 / AES-256-GCM) produced by the mobile app. */
    static byte[] open(PrivateKey k, String env) throws Exception {
        String epk = field(env, "epk"), iv = field(env, "iv"), ct = field(env, "ct"), sha = field(env, "sha256");
        java.security.PublicKey eph = KeyFactory.getInstance("EC").generatePublic(
                new java.security.spec.X509EncodedKeySpec(Base64.getMimeDecoder().decode(epk)));
        javax.crypto.KeyAgreement ka = javax.crypto.KeyAgreement.getInstance("ECDH");
        ka.init(k);
        ka.doPhase(eph, true);
        byte[] key = MessageDigest.getInstance("SHA-256").digest(ka.generateSecret());
        javax.crypto.Cipher ci = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(javax.crypto.Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, Base64.getMimeDecoder().decode(iv)));
        byte[] plain = ci.doFinal(Base64.getMimeDecoder().decode(ct));
        StringBuilder hex = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(plain)) hex.append(String.format("%02x", x & 0xff));
        if (!hex.toString().equalsIgnoreCase(sha)) throw new IllegalStateException("SHA-256 mismatch");
        return plain;
    }

    /** Minimal extraction of a top-level string field from the flat envelope JSON written by the app. */
    static String field(String json, String name) {
        String k = "\"" + name + "\":\"";
        int i = json.indexOf(k);
        if (i < 0) throw new IllegalArgumentException("Missing field " + name);
        int j = json.indexOf('"', i + k.length());
        return json.substring(i + k.length(), j).replace("\\/", "/");
    }

    static void write(String out, String s) throws Exception {
        Files.write(Paths.get(out), s.getBytes(StandardCharsets.UTF_8));
        System.out.println("Wrote " + out);
    }

    static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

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
