import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/**
 * Builds the app's offline place data (app/src/main/assets/geo/) from free sources:
 *   - GeoNames cities1000.txt + admin1CodesASCII.txt (https://www.geonames.org, CC BY 4.0)
 *   - Natural Earth ne_50m_admin_0_countries shapefile (https://www.naturalearthdata.com, public domain)
 *
 * Run with JDK 21:  java tools/geo/BuildGeoAssets.java <GeoNames folder> <Natural Earth folder> app/src/main/assets/geo
 *
 * cities.tsv: name, ascii name ("" = same), country, admin1 code, lat*100, lon*100, population/1000, other names ("|").
 * admin1.tsv: "CC.code" and its name.
 * world.bin:  big-endian; "WMAP", version 1, countries: ISO-2 code, rings of (lon*100, lat*100) shorts.
 */
public class BuildGeoAssets {
    static final Set<String> SKIP = Set.of("PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH");

    public static void main(String[] a) throws Exception {
        Path geo = Path.of(a[0]), ne = Path.of(a[1]), out = Path.of(a[2]);
        Files.createDirectories(out);
        Set<String> admins = cities(geo.resolve("cities1000.txt"), out.resolve("cities.tsv"));
        admin1(geo.resolve("admin1CodesASCII.txt"), out.resolve("admin1.tsv"), admins);
        world(ne.resolve("ne_50m_admin_0_countries.shp"), ne.resolve("ne_50m_admin_0_countries.dbf"), out.resolve("world.bin"));
    }

    static String norm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    static boolean latinName(String s) {
        if (s.length() < 3 || s.length() > 30 || s.contains("http")) return false;
        boolean lower = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLowerCase(c)) lower = true;
            if (Character.isDigit(c)) return false;
            if (Character.isLetter(c) && Character.UnicodeScript.of(c) != Character.UnicodeScript.LATIN) return false;
        }
        return lower;
    }

    static Set<String> cities(Path in, Path out) throws IOException {
        Set<String> admins = new HashSet<>();
        int n = 0, alts = 0;
        try (BufferedReader r = Files.newBufferedReader(in, StandardCharsets.UTF_8);
             BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] f = line.split("\t", -1);
                if (f.length < 15 || SKIP.contains(f[7])) continue;
                String name = f[1].trim(), ascii = f[2].trim(), cc = f[8].trim(), adm = f[10].trim();
                if (name.isEmpty() || cc.isEmpty()) continue;
                long pop = f[14].isEmpty() ? 0 : Long.parseLong(f[14]);
                int lat = (int) Math.round(Double.parseDouble(f[4]) * 100), lon = (int) Math.round(Double.parseDouble(f[5]) * 100);
                StringBuilder other = new StringBuilder();
                if (pop >= 100_000 && !f[3].isEmpty()) {
                    Set<String> seen = new HashSet<>(List.of(norm(name), norm(ascii)));
                    for (String alt : f[3].split(",")) {
                        alt = alt.trim();
                        if (!latinName(alt) || !seen.add(norm(alt))) continue;
                        if (other.length() > 0) other.append('|');
                        other.append(alt);
                        alts++;
                    }
                }
                w.write(name + "\t" + (ascii.equals(name) ? "" : ascii) + "\t" + cc + "\t" + adm + "\t" + lat + "\t" + lon + "\t" + (pop / 1000) + "\t" + other + "\n");
                admins.add(cc + "." + adm);
                n++;
            }
        }
        System.out.println("cities: " + n + " (other names: " + alts + "), " + Files.size(out) / 1024 + " KB");
        return admins;
    }

    static void admin1(Path in, Path out, Set<String> used) throws IOException {
        int n = 0;
        try (BufferedReader r = Files.newBufferedReader(in, StandardCharsets.UTF_8);
             BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] f = line.split("\t", -1);
                if (f.length < 2 || !used.contains(f[0])) continue;
                w.write(f[0] + "\t" + f[1] + "\n");
                n++;
            }
        }
        System.out.println("admin1: " + n + ", " + Files.size(out) / 1024 + " KB");
    }

    // ------------------------------------------------------------------ world map

    record Field(String name, int offset, int length) {}

    static List<Map<String, String>> dbf(Path p) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(p)).order(ByteOrder.LITTLE_ENDIAN);
        int count = b.getInt(4), headerLen = b.getShort(8) & 0xffff, recLen = b.getShort(10) & 0xffff;
        List<Field> fields = new ArrayList<>();
        int off = 1;
        for (int pos = 32; b.get(pos) != 0x0D; pos += 32) {
            byte[] nb = new byte[11];
            b.get(pos, nb);
            String name = new String(nb, StandardCharsets.ISO_8859_1).replace("\0", "").trim();
            int len = b.get(pos + 16) & 0xff;
            fields.add(new Field(name, off, len));
            off += len;
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int start = headerLen + i * recLen;
            Map<String, String> row = new HashMap<>();
            for (Field f : fields) {
                byte[] v = new byte[f.length];
                b.get(start + f.offset, v);
                row.put(f.name, new String(v, StandardCharsets.UTF_8).trim());
            }
            rows.add(row);
        }
        return rows;
    }

    static void world(Path shp, Path dbfPath, Path out) throws IOException {
        List<Map<String, String>> rows = dbf(dbfPath);
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(shp));
        int pos = 100, rec = 0, points = 0, kept = 0;
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(body);
        int countries = 0;
        while (pos < b.limit()) {
            b.order(ByteOrder.BIG_ENDIAN);
            int contentLen = b.getInt(pos + 4) * 2;
            int c = pos + 8;
            b.order(ByteOrder.LITTLE_ENDIAN);
            int type = b.getInt(c);
            Map<String, String> row = rows.get(rec++);
            pos = c + contentLen;
            if (type != 5) continue;
            String cc = row.getOrDefault("ISO_A2_EH", "-99");
            if (cc.length() != 2) cc = row.getOrDefault("ISO_A2", "-99");
            if (cc.length() != 2) cc = "--";
            if (cc.equals("AQ")) continue;
            int numParts = b.getInt(c + 36), numPoints = b.getInt(c + 40);
            int[] parts = new int[numParts + 1];
            for (int i = 0; i < numParts; i++) parts[i] = b.getInt(c + 44 + 4 * i);
            parts[numParts] = numPoints;
            int ptBase = c + 44 + 4 * numParts;
            List<short[]> rings = new ArrayList<>();
            for (int pi = 0; pi < numParts; pi++) {
                int s = parts[pi], e = parts[pi + 1];
                double[] xs = new double[e - s], ys = new double[e - s];
                for (int k = s; k < e; k++) {
                    xs[k - s] = b.getDouble(ptBase + 16 * k);
                    ys[k - s] = b.getDouble(ptBase + 16 * k + 8);
                }
                points += xs.length;
                boolean[] keep = new boolean[xs.length];
                keep[0] = true; keep[xs.length - 1] = true;
                simplify(xs, ys, 0, xs.length - 1, 0.03, keep);
                List<Short> r = new ArrayList<>();
                short lx = Short.MIN_VALUE, ly = Short.MIN_VALUE;
                for (int k = 0; k < xs.length; k++) {
                    if (!keep[k]) continue;
                    short x = (short) Math.round(xs[k] * 100), y = (short) Math.round(ys[k] * 100);
                    if (x == lx && y == ly) continue;
                    r.add(x); r.add(y); lx = x; ly = y;
                }
                if (r.size() < 8) continue;
                short[] arr = new short[r.size()];
                for (int k = 0; k < arr.length; k++) arr[k] = r.get(k);
                rings.add(arr);
                kept += arr.length / 2;
            }
            if (rings.isEmpty()) continue;
            o.writeByte(cc.charAt(0)); o.writeByte(cc.charAt(1));
            o.writeShort(rings.size());
            for (short[] r : rings) {
                o.writeShort(r.length / 2);
                for (short v : r) o.writeShort(v);
            }
            countries++;
        }
        try (DataOutputStream f = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
            f.writeBytes("WMAP");
            f.writeShort(1);
            f.writeShort(countries);
            f.write(body.toByteArray());
        }
        System.out.println("world: " + countries + " countries, points " + points + " -> " + kept + ", " + Files.size(out) / 1024 + " KB");
    }

    /** Douglas–Peucker: marks the points to keep between s and e (tolerance in degrees). */
    static void simplify(double[] x, double[] y, int s, int e, double tol, boolean[] keep) {
        if (e <= s + 1) return;
        double dx = x[e] - x[s], dy = y[e] - y[s], len = Math.hypot(dx, dy);
        int best = -1; double far = 0;
        for (int i = s + 1; i < e; i++) {
            double d = len == 0 ? Math.hypot(x[i] - x[s], y[i] - y[s]) : Math.abs(dy * x[i] - dx * y[i] + x[e] * y[s] - y[e] * x[s]) / len;
            if (d > far) { far = d; best = i; }
        }
        if (far > tol) {
            keep[best] = true;
            simplify(x, y, s, best, tol, keep);
            simplify(x, y, best, e, tol, keep);
        }
    }
}
