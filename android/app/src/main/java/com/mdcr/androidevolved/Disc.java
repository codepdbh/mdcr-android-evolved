package com.mdcr.androidevolved;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** An original Xbox disc image (XDVDFS), read through a file descriptor. */
final class Disc {
    static final class Entry {
        final String path; final long sector, size;
        Entry(String path, long sector, long size) { this.path = path; this.sector = sector; this.size = size; }
    }
    interface Progress { void at(long done, long total, String file) throws IOException; }
    private static final byte[] MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
    // plain XISO, then full dumps (XGD1, XGD2, XGD3)
    private static final long[] BASES = {0, 0x18300000L, 0xFD90000L, 0x2080000L};
    final List<Entry> files = new ArrayList<>();
    private final FileChannel ch; private final long base; private final Set<Long> seen = new HashSet<>();

    Disc(FileChannel ch) throws IOException {
        this.ch = ch; long found = -1;
        for (long b : BASES) if (magicAt(b + 0x10000)) { found = b; break; }
        if (found < 0) throw new IOException(isPs2() ? "Esta ISO es de PlayStation 2. Hace falta la versión de Xbox original."
                : "Este archivo no es una imagen de disco de Xbox original.");
        base = found;
        ByteBuffer d = read(base + 0x10000 + MAGIC.length, 8);
        table(u32(d, 0), u32(d, 4), "");
    }
    private boolean magicAt(long at) throws IOException {
        if (at + MAGIC.length > ch.size()) return false;
        byte[] b = new byte[MAGIC.length]; read(at, b.length).get(b); return Arrays.equals(b, MAGIC);
    }
    private boolean isPs2() throws IOException {
        if (ch.size() < 0x8800) return false;
        byte[] b = new byte[16]; read(0x8000, 16).get(b); return new String(b, StandardCharsets.US_ASCII).contains("PLAYST");
    }
    private static long u32(ByteBuffer b, int at) { return b.getInt(at) & 0xFFFFFFFFL; }
    private ByteBuffer read(long at, int n) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        while (b.hasRemaining()) { int got = ch.read(b, at + b.position()); if (got <= 0) throw new EOFException("La imagen de disco está incompleta."); }
        b.flip(); return b;
    }
    private void table(long sector, long size, String prefix) throws IOException {
        if (size == 0) return;
        if (size > (16 << 20) || !seen.add(sector)) throw new IOException("La imagen de disco está dañada.");
        ByteBuffer t = read(base + sector * 2048, (int) size);
        ArrayDeque<Integer> todo = new ArrayDeque<>(); Set<Integer> done = new HashSet<>(); todo.push(0);
        while (!todo.isEmpty()) {
            int off = todo.pop() * 4;
            if (!done.add(off) || off + 14 > t.limit()) continue;
            int left = t.getShort(off) & 0xFFFF, right = t.getShort(off + 2) & 0xFFFF;
            if (left == 0xFFFF && right == 0xFFFF) continue;
            int len = t.get(off + 13) & 0xFF;
            if (off + 14 + len > t.limit()) throw new IOException("La imagen de disco está dañada.");
            byte[] raw = new byte[len]; for (int i = 0; i < len; i++) raw[i] = t.get(off + 14 + i);
            String name = new String(raw, StandardCharsets.ISO_8859_1);
            if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\"))
                throw new IOException("La imagen de disco tiene un nombre de archivo no válido.");
            if (left != 0) todo.push(left);
            if (right != 0) todo.push(right);
            if ((t.get(off + 12) & 0x10) != 0) table(u32(t, off + 4), u32(t, off + 8), prefix + name + "/");
            else files.add(new Entry(prefix + name, u32(t, off + 4), u32(t, off + 8)));
        }
    }
    Entry find(String name) { for (Entry e : files) if (e.path.equalsIgnoreCase(name)) return e; return null; }

    /** The edition of this disc's default.xbe that the game's code was made from, or null (config/remix/xbe_editions.h). */
    String edition() throws IOException {
        Entry e = find("default.xbe");
        if (e == null || e.size > (32 << 20)) return null;
        return edition(read(base + e.sector * 2048, (int) e.size).array());
    }
    static String edition(byte[] xbe) {
        long h = 0xcbf29ce484222325L;
        for (byte b : xbe) h = (h ^ (b & 0xFF)) * 0x100000001b3L;
        return h == 0x4438fd3ef9473ce0L ? "Europa" : h == 0xb9644e6610d2f14aL ? "USA" : null;
    }
    /** Console system updates on the disc: never used by the game. */
    static boolean needed(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        return !p.equals("dashupdate.xbe") && !p.equals("update.xbe") && !p.equals("downloader.xbe");
    }
    long total() { long n = 0; for (Entry e : files) if (needed(e.path)) n += e.size; return n; }

    /** Every file into out. Files already whole are kept, so an interrupted copy goes on where it stopped. */
    void extract(File out, Progress progress) throws IOException {
        long total = total(), done = 0;
        ByteBuffer b = ByteBuffer.allocateDirect(4 << 20);
        List<Entry> order = new ArrayList<>(files); order.sort(Comparator.comparingLong(e -> e.sector));
        for (Entry e : order) {
            if (!needed(e.path)) continue;
            File to = new File(out, e.path), part = new File(out, e.path + ".part");
            if (to.isFile() && to.length() == e.size) { done += e.size; progress.at(done, total, e.path); continue; }
            File dir = to.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No se pudo crear " + dir);
            try (FileOutputStream s = new FileOutputStream(part)) {
                FileChannel o = s.getChannel(); long at = base + e.sector * 2048, left = e.size;
                while (left > 0) {
                    b.clear(); b.limit((int) Math.min(b.capacity(), left));
                    int got = ch.read(b, at); if (got <= 0) throw new EOFException("La imagen de disco termina dentro de " + e.path);
                    b.flip(); while (b.hasRemaining()) o.write(b);
                    at += got; left -= got; done += got; progress.at(done, total, e.path);
                }
            }
            if (!part.renameTo(to)) throw new IOException("No se pudo guardar " + to);
        }
    }
}
