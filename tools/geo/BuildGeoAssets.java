import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/**
 * Builds the app's offline place data (app/src/main/assets/geo/) from free sources:
 *   - GeoNames cities1000.txt + admin1CodesASCII.txt (https://www.geonames.org, CC BY 4.0)
 *   - Natural Earth 10m admin 0 countries and admin 1 states/provinces, with lakes (https://www.naturalearthdata.com, public domain)
 *
 * Run with JDK 21:  java tools/geo/BuildGeoAssets.java <GeoNames folder> <Natural Earth 10m folder> app/src/main/assets/geo
 *
 * cities.tsv: name, ascii name ("" = same), country, admin1 code, lat*100, lon*100, population/1000, other names ("|").
 * admin1.tsv: "CC.code" and its name.
 * world.bin:  big-endian; "WMAP", version 2, countries: ISO-2 code, map colour, label point, label zoom, low and high detail rings.
 * states.bin: big-endian; "SMAP", version 1, states/provinces: ISO-2 code, name, region, label point, label zoom, box, rings.
 * Rings: point count, first point (lon*100, lat*100 shorts), then steps of two bytes (or -128 and two shorts).
 */
public class BuildGeoAssets {
    static final Set<String> SKIP = Set.of("PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH");

    public static void main(String[] a) throws Exception {
        Path geo = Path.of(a[0]), ne = Path.of(a[1]), out = Path.of(a[2]);
        Files.createDirectories(out);
        Set<String> admins = cities(geo.resolve("cities1000.txt"), out.resolve("cities.tsv"));
        admin1(geo.resolve("admin1CodesASCII.txt"), out.resolve("admin1.tsv"), admins);
        world(find(ne, "ne_10m_admin_0_countries_lakes.shp"), find(ne, "ne_10m_admin_0_countries_lakes.dbf"), out.resolve("world.bin"));
        states(find(ne, "ne_10m_admin_1_states_provinces_lakes.shp"), find(ne, "ne_10m_admin_1_states_provinces_lakes.dbf"), out.resolve("states.bin"));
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

    /** One polygon record of a shapefile: its rings (lon, lat in degrees). */
    record Shape(List<double[]> xs, List<double[]> ys) {}

    /** Every record of a polygon shapefile, in the same order as its .dbf rows (null for non-polygons). */
    static List<Shape> polygons(Path shp) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(shp));
        List<Shape> out = new ArrayList<>();
        int pos = 100;
        while (pos < b.limit()) {
            b.order(ByteOrder.BIG_ENDIAN);
            int contentLen = b.getInt(pos + 4) * 2;
            int c = pos + 8;
            b.order(ByteOrder.LITTLE_ENDIAN);
            int type = b.getInt(c);
            pos = c + contentLen;
            if (type != 5) { out.add(null); continue; }
            int numParts = b.getInt(c + 36), numPoints = b.getInt(c + 40);
            int[] parts = new int[numParts + 1];
            for (int i = 0; i < numParts; i++) parts[i] = b.getInt(c + 44 + 4 * i);
            parts[numParts] = numPoints;
            int ptBase = c + 44 + 4 * numParts;
            List<double[]> xs = new ArrayList<>(), ys = new ArrayList<>();
            for (int pi = 0; pi < numParts; pi++) {
                int s = parts[pi], e = parts[pi + 1];
                double[] x = new double[e - s], y = new double[e - s];
                for (int k = s; k < e; k++) {
                    x[k - s] = b.getDouble(ptBase + 16 * k);
                    y[k - s] = b.getDouble(ptBase + 16 * k + 8);
                }
                xs.add(x); ys.add(y);
            }
            out.add(new Shape(xs, ys));
        }
        return out;
    }

    static int points = 0, kept = 0;

    /**
     * Writes rings simplified to [tol] degrees, in hundredths of a degree: point count (int), the first point
     * (two shorts), then each next point as a step of two bytes, or -128 and two shorts when the step is big.
     * Rings smaller than [minSize] degrees are left out (tiny islands at low detail).
     */
    static void writeRings(DataOutputStream o, Shape s, double tol, double minSize) throws IOException {
        List<short[]> rings = new ArrayList<>();
        for (int ri = 0; ri < s.xs().size(); ri++) {
            double[] xs = s.xs().get(ri), ys = s.ys().get(ri);
            if (xs.length < 4) continue;
            double minX = 999, maxX = -999, minY = 999, maxY = -999;
            for (int k = 0; k < xs.length; k++) { minX = Math.min(minX, xs[k]); maxX = Math.max(maxX, xs[k]); minY = Math.min(minY, ys[k]); maxY = Math.max(maxY, ys[k]); }
            if (Math.max(maxX - minX, maxY - minY) < minSize) continue;
            points += xs.length;
            boolean[] keep = simplify(xs, ys, tol);
            List<Short> r = new ArrayList<>();
            short lx = Short.MIN_VALUE, ly = Short.MIN_VALUE;
            for (int k = 0; k < xs.length; k++) {
                if (!keep[k]) continue;
                short x = (short) Math.round(xs[k] * 100), y = (short) Math.round(Math.max(-85, Math.min(85, ys[k])) * 100);
                if (x == lx && y == ly) continue;
                r.add(x); r.add(y); lx = x; ly = y;
            }
            if (r.size() < 8) continue;
            short[] arr = new short[r.size()];
            for (int k = 0; k < arr.length; k++) arr[k] = r.get(k);
            rings.add(arr);
            kept += arr.length / 2;
        }
        o.writeShort(rings.size());
        for (short[] r : rings) {
            o.writeInt(r.length / 2);
            o.writeShort(r[0]); o.writeShort(r[1]);
            for (int k = 2; k < r.length; k += 2) {
                int dx = r[k] - r[k - 2], dy = r[k + 1] - r[k - 1];
                if (dx >= -127 && dx <= 127 && dy >= -127 && dy <= 127) { o.writeByte(dx); o.writeByte(dy); }
                else { o.writeByte(-128); o.writeShort(r[k]); o.writeShort(r[k + 1]); }
            }
        }
    }

    static String cc(Map<String, String> row, String... fields) {
        for (String f : fields) { String v = row.getOrDefault(f, ""); if (v.length() == 2 && !v.startsWith("-")) return v.toUpperCase(Locale.ROOT); }
        return "--";
    }

    static double num(Map<String, String> row, String f, double def) {
        try { return Double.parseDouble(row.getOrDefault(f, "").trim()); } catch (Exception e) { return def; }
    }

    /**
     * world.bin, version 2: per country its code, map colour (1-7, so neighbours differ), label point,
     * the zoom its name appears at, and its outline twice: low detail (whole world) and high detail (zoomed in).
     */
    static void world(Path shp, Path dbfPath, Path out) throws IOException {
        List<Map<String, String>> rows = dbf(dbfPath);
        List<Shape> shapes = polygons(shp);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(body);
        int countries = 0;
        points = 0; kept = 0;
        for (int i = 0; i < shapes.size(); i++) {
            Shape s = shapes.get(i);
            Map<String, String> row = rows.get(i);
            if (s == null) continue;
            String cc = cc(row, "ISO_A2_EH", "ISO_A2", "WB_A2");
            if (cc.equals("AQ")) continue;
            o.writeByte(cc.charAt(0)); o.writeByte(cc.charAt(1));
            o.writeByte((int) num(row, "MAPCOLOR7", 1));
            o.writeShort((int) Math.round(num(row, "LABEL_X", 0) * 100));
            o.writeShort((int) Math.round(num(row, "LABEL_Y", 0) * 100));
            o.writeByte((int) Math.round(num(row, "MIN_LABEL", 5) * 10));
            writeRings(o, s, 0.06, 0.25);
            writeRings(o, s, 0.008, 0.02);
            countries++;
        }
        try (DataOutputStream f = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
            f.writeBytes("WMAP");
            f.writeShort(2);
            f.writeShort(countries);
            f.write(body.toByteArray());
        }
        System.out.println("world: " + countries + " countries, points " + points + " -> " + kept + ", " + Files.size(out) / 1024 + " KB");
    }

    /** Countries whose first level is provinces grouped in regions: the map names the regions. */
    static final Set<String> REGION_COUNTRIES = Set.of("IT", "FR", "ES");

    /**
     * states.bin: the states, regions and provinces of every country (Natural Earth admin 1): code, name,
     * region (for the countries above), label point, the zoom its name appears at, box, outline.
     */
    static void states(Path shp, Path dbfPath, Path out) throws IOException {
        List<Map<String, String>> rows = dbf(dbfPath);
        List<Shape> shapes = polygons(shp);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(body);
        int n = 0;
        points = 0; kept = 0;
        for (int i = 0; i < shapes.size(); i++) {
            Shape s = shapes.get(i);
            Map<String, String> row = rows.get(i);
            if (s == null) continue;
            String cc = cc(row, "iso_a2");
            if (cc.equals("AQ")) continue;
            String name = row.getOrDefault("name", "").trim();
            if (name.isEmpty()) name = row.getOrDefault("name_en", "").trim();
            String region = REGION_COUNTRIES.contains(cc) ? row.getOrDefault("region", "").trim() : "";
            double minX = 999, maxX = -999, minY = 999, maxY = -999;
            for (int r = 0; r < s.xs().size(); r++) for (int k = 0; k < s.xs().get(r).length; k++) {
                minX = Math.min(minX, s.xs().get(r)[k]); maxX = Math.max(maxX, s.xs().get(r)[k]);
                minY = Math.min(minY, s.ys().get(r)[k]); maxY = Math.max(maxY, s.ys().get(r)[k]);
            }
            o.writeByte(cc.charAt(0)); o.writeByte(cc.charAt(1));
            o.writeUTF(name);
            o.writeUTF(region);
            o.writeShort((int) Math.round(num(row, "longitude", (minX + maxX) / 2) * 100));
            o.writeShort((int) Math.round(num(row, "latitude", (minY + maxY) / 2) * 100));
            o.writeByte((int) Math.round(num(row, "min_label", 6) * 10));
            o.writeShort((int) Math.floor(minX * 100)); o.writeShort((int) Math.floor(Math.max(-85, minY) * 100));
            o.writeShort((int) Math.ceil(maxX * 100)); o.writeShort((int) Math.ceil(Math.min(85, maxY) * 100));
            writeRings(o, s, 0.012, 0.03);
            n++;
        }
        try (DataOutputStream f = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
            f.writeBytes("SMAP");
            f.writeShort(1);
            f.writeShort(n);
            f.write(body.toByteArray());
        }
        System.out.println("states: " + n + ", points " + points + " -> " + kept + ", " + Files.size(out) / 1024 + " KB");
    }

    /** Douglas–Peucker without recursion (rings can have 100,000 points): which points to keep. */
    static boolean[] simplify(double[] x, double[] y, double tol) {
        int n = x.length;
        boolean[] keep = new boolean[n];
        keep[0] = true; keep[n - 1] = true;
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{0, n - 1});
        while (!stack.isEmpty()) {
            int[] se = stack.pop();
            int s = se[0], e = se[1];
            if (e <= s + 1) continue;
            double dx = x[e] - x[s], dy = y[e] - y[s], len = Math.hypot(dx, dy);
            int best = -1; double far = 0;
            for (int i = s + 1; i < e; i++) {
                double d = len == 0 ? Math.hypot(x[i] - x[s], y[i] - y[s]) : Math.abs(dy * x[i] - dx * y[i] + x[e] * y[s] - y[e] * x[s]) / len;
                if (d > far) { far = d; best = i; }
            }
            if (far > tol) {
                keep[best] = true;
                stack.push(new int[]{s, best});
                stack.push(new int[]{best, e});
            }
        }
        return keep;
    }

    static Path find(Path dir, String name) throws IOException {
        try (var s = Files.walk(dir)) {
            return s.filter(p -> p.getFileName().toString().equals(name)).findFirst()
                .orElseThrow(() -> new FileNotFoundException(name + " not found under " + dir));
        }
    }
}
