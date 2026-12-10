import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Tiny one-shot tool: extracts the tar.gz archives named on the command line / in extract.txt into the current directory,
 *  then restores the real server jar. Used once to move ChickenSMP to a new host. */
public class Extract {
    static long total = 0, files = 0, last = 0;
    public static void main(String[] a) throws Exception {
        if (!"UTF-8".equalsIgnoreCase(System.getProperty("sun.jnu.encoding")) && System.getenv("EXTRACT_CHILD") == null) {
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            String jar = Path.of(Extract.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            List<String> cmd = new ArrayList<>(List.of(java, "-cp", jar, "Extract")); cmd.addAll(Arrays.asList(a));
            ProcessBuilder pb = new ProcessBuilder(cmd).inheritIO();
            pb.environment().put("LC_ALL", "C.UTF-8"); pb.environment().put("LANG", "C.UTF-8"); pb.environment().put("EXTRACT_CHILD", "1");
            System.out.println("[extract] restarting with UTF-8 file names");
            System.exit(pb.start().waitFor());
        }
        List<String> archives = new ArrayList<>(Arrays.asList(a));
        if (archives.isEmpty()) archives = Files.readAllLines(Path.of("extract.txt"));
        for (String arc : archives) {
            arc = arc.trim(); if (arc.isEmpty()) continue;
            System.out.println("[extract] " + arc);
            try (InputStream in = new BufferedInputStream(new GZIPInputStream(new BufferedInputStream(new FileInputStream(arc), 1 << 20), 1 << 16), 1 << 20)) {
                untar(in);
            }
            System.out.println("[extract] done " + arc + " files=" + files + " bytes=" + total);
        }
        Path real = Path.of("server.jar.extracted");
        if (Files.exists(real)) { Files.move(real, Path.of("server.jar"), StandardCopyOption.REPLACE_EXISTING); System.out.println("[extract] server.jar restored"); }
        Files.writeString(Path.of("extract.done"), "ok " + files + " files " + total + " bytes\n");
        System.out.println("[extract] ALL DONE");
    }
    static void untar(InputStream in) throws IOException {
        byte[] hdr = new byte[512];
        String longName = null; Map<String,String> pax = null; Map<String,String> gpax = new HashMap<>();
        while (true) {
            if (!readFully(in, hdr)) break;
            boolean zero = true; for (byte b : hdr) if (b != 0) { zero = false; break; }
            if (zero) { continue; }
            String name = str(hdr, 0, 100);
            long size = oct(hdr, 124, 12);
            char type = (char) hdr[156];
            String prefix = str(hdr, 345, 155);
            if (!prefix.isEmpty() && "ustar".equals(str(hdr, 257, 5))) name = prefix + "/" + name;
            if (type == 'L' || type == 'x' || type == 'g') {
                byte[] data = readData(in, size);
                if (type == 'L') longName = new String(data, StandardCharsets.UTF_8).replace("\0", "");
                else { Map<String,String> m = parsePax(data); if (type == 'x') pax = m; else gpax.putAll(m); }
                continue;
            }
            if (pax != null && pax.containsKey("path")) name = pax.get("path");
            if (longName != null) name = longName;
            if (pax != null && pax.containsKey("size")) size = Long.parseLong(pax.get("size"));
            longName = null; pax = null;
            while (name.startsWith("./")) name = name.substring(2);
            while (name.startsWith("/")) name = name.substring(1);
            Path p;
            try { p = Path.of(name).normalize(); }
            catch (InvalidPathException ex) { String safe = name.replaceAll("[^\\x20-\\x7e]", "_"); System.out.println("[extract] renamed " + safe); p = Path.of(safe).normalize(); }
            if (name.isEmpty() || p.startsWith("..")) { skip(in, size); continue; }
            if (name.equals("server.jar")) p = Path.of("server.jar.extracted");
            if (type == '5') { Files.createDirectories(p); continue; }
            if (type == '0' || type == '\0' || type == '7') {
                if (p.getParent() != null) Files.createDirectories(p.getParent());
                Path tmp = p.resolveSibling(p.getFileName() + ".part-extract");
                try (OutputStream o = new BufferedOutputStream(Files.newOutputStream(tmp), 1 << 20)) { copy(in, o, size); }
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
                skip(in, (512 - size % 512) % 512);
                files++; total += size;
                if (total - last > 1_000_000_000L) { last = total; System.out.println("[extract] " + (total / 1_000_000) + " MB, " + files + " files"); }
                continue;
            }
            skip(in, size + (512 - size % 512) % 512); // links etc.
        }
    }
    static Map<String,String> parsePax(byte[] d) {
        Map<String,String> m = new HashMap<>(); String s = new String(d, StandardCharsets.UTF_8); int i = 0;
        while (i < s.length()) { int sp = s.indexOf(' ', i); if (sp < 0) break; int len = Integer.parseInt(s.substring(i, sp));
            String rec = new String(Arrays.copyOfRange(d, byteIndex(s, sp + 1), byteIndex(s, i) + len - 1), StandardCharsets.UTF_8);
            int eq = rec.indexOf('='); if (eq > 0) m.put(rec.substring(0, eq), rec.substring(eq + 1)); i = charIndex(d, byteIndex(s, i) + len); }
        return m;
    }
    static int byteIndex(String s, int ci) { return s.substring(0, ci).getBytes(StandardCharsets.UTF_8).length; }
    static int charIndex(byte[] d, int bi) { return new String(d, 0, Math.min(bi, d.length), StandardCharsets.UTF_8).length(); }
    static byte[] readData(InputStream in, long size) throws IOException { byte[] d = new byte[(int) size]; readFully(in, d); skip(in, (512 - size % 512) % 512); return d; }
    static void copy(InputStream in, OutputStream o, long n) throws IOException { byte[] b = new byte[1 << 16]; while (n > 0) { int r = in.read(b, 0, (int) Math.min(b.length, n)); if (r < 0) throw new EOFException(); o.write(b, 0, r); n -= r; } }
    static void skip(InputStream in, long n) throws IOException { while (n > 0) { long s = in.skip(n); if (s <= 0) { if (in.read() < 0) throw new EOFException(); s = 1; } n -= s; } }
    static boolean readFully(InputStream in, byte[] b) throws IOException { int o = 0; while (o < b.length) { int r = in.read(b, o, b.length - o); if (r < 0) { if (o == 0) return false; throw new EOFException(); } o += r; } return true; }
    static String str(byte[] h, int off, int len) { int e = off; while (e < off + len && h[e] != 0) e++; return new String(h, off, e - off, StandardCharsets.UTF_8); }
    static long oct(byte[] h, int off, int len) {
        if ((h[off] & 0x80) != 0) { long v = 0; for (int i = off + 1; i < off + len; i++) v = (v << 8) | (h[i] & 0xff); return v; }
        String s = str(h, off, len).trim(); return s.isEmpty() ? 0 : Long.parseLong(s, 8); }
}
