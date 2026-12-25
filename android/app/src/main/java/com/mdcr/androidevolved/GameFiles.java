package com.mdcr.androidevolved;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Where the unpacked game lives and how it gets there from the folder the player picks. */
final class GameFiles {
    static final class Doc { final Uri uri; final String id, name; final boolean dir; final long size;
        Doc(Uri u, String i, String n, boolean d, long s) { uri = u; id = i; name = n; dir = d; size = s; } }
    static File root(Context c) { File f = c.getExternalFilesDir(null); return f != null ? f : c.getFilesDir(); }
    static File game(Context c) { return new File(root(c), "game"); }
    private static File stamp(Context c) { return new File(game(c), ".ready"); }
    /** Unpacked once, completely: the stamp is written last. */
    static boolean ready(Context c) { return stamp(c).isFile() && new File(game(c), "default.xbe").isFile(); }

    private static List<Doc> children(ContentResolver r, Uri tree, String id) {
        List<Doc> out = new ArrayList<>();
        String[] cols = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE};
        try (Cursor q = r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), cols, null, null, null)) {
            while (q != null && q.moveToNext()) out.add(new Doc(DocumentsContract.buildDocumentUriUsingTree(tree, q.getString(0)),
                    q.getString(0), q.isNull(1) ? "" : q.getString(1), Document.MIME_TYPE_DIR.equals(q.getString(2)), q.isNull(3) ? 0 : q.getLong(3)));
        }
        return out;
    }

    /** Installs from the picked folder: a disc image, or an already unpacked disc; up to three folders deep. */
    static String install(Context c, Uri tree, Disc.Progress progress) throws IOException {
        ContentResolver r = c.getContentResolver(); String rejected = null;
        List<String> level = new ArrayList<>(); level.add(DocumentsContract.getTreeDocumentId(tree));
        for (int depth = 0; depth < 4 && !level.isEmpty(); depth++) {
            List<String> next = new ArrayList<>();
            for (String dir : level) {
                List<Doc> kids = children(r, tree, dir);
                for (Doc d : kids) if (!d.dir && d.name.equalsIgnoreCase("default.xbe")) {
                    String edition; try (InputStream in = r.openInputStream(d.uri)) { edition = Disc.edition(all(in)); }
                    if (edition == null) { rejected = "Hay un default.xbe, pero no es el de Midnight Club 3 DUB Edition Remix (Europa o USA)."; continue; }
                    copyTree(c, r, tree, dir, progress); return finish(c, edition);
                }
                kids.sort(Comparator.comparing(d -> d.name));
                for (Doc d : kids) {
                    String n = d.name.toLowerCase(Locale.ROOT);
                    if (d.dir || !(n.endsWith(".iso") || n.endsWith(".xiso") || n.endsWith(".img"))) continue;
                    try (ParcelFileDescriptor fd = r.openFileDescriptor(d.uri, "r"); FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
                        Disc disc; String edition;
                        try { disc = new Disc(in.getChannel()); edition = disc.edition(); }
                        catch (IOException e) { rejected = d.name + ": " + e.getMessage(); continue; }
                        if (edition == null) { rejected = d.name + ": es un disco de Xbox, pero no Midnight Club 3 DUB Edition Remix (Europa o USA)."; continue; }
                        space(c, disc.total()); disc.extract(game(c), progress); return finish(c, edition);
                    }
                }
                for (Doc d : kids) if (d.dir) next.add(d.id);
            }
            level = next;
        }
        throw new IOException(rejected != null ? rejected : "No hay ninguna ISO del juego en esa carpeta.");
    }
    private static void space(Context c, long need) throws IOException {
        File g = game(c); if (!g.isDirectory() && !g.mkdirs()) throw new IOException("No se pudo crear " + g);
        long have = size(g), free = g.getUsableSpace();
        if (free + have < need + (200L << 20))
            throw new IOException(String.format(Locale.ROOT, "Falta espacio: el juego ocupa %.1f GB y quedan %.1f GB libres.", need / 1e9, free / 1e9));
    }
    private static long size(File f) { if (f.isFile()) return f.length(); long n = 0; File[] k = f.listFiles(); if (k != null) for (File x : k) n += size(x); return n; }
    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(6 << 20); byte[] b = new byte[1 << 16]; int n;
        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > (32 << 20)) break; } return o.toByteArray();
    }
    private static void list(ContentResolver r, Uri tree, String id, String prefix, Map<String, Doc> out) {
        for (Doc d : children(r, tree, id)) {
            if (d.name.isEmpty() || d.name.contains("/") || d.name.equals("..")) continue;
            if (d.dir) list(r, tree, d.id, prefix + d.name + "/", out); else if (Disc.needed(prefix + d.name)) out.put(prefix + d.name, d);
        }
    }
    private static void copyTree(Context c, ContentResolver r, Uri tree, String dir, Disc.Progress progress) throws IOException {
        Map<String, Doc> all = new TreeMap<>(); list(r, tree, dir, "", all);
        long total = 0, done = 0; for (Doc d : all.values()) total += d.size;
        space(c, total); byte[] b = new byte[1 << 20];
        for (Map.Entry<String, Doc> e : all.entrySet()) {
            File to = new File(game(c), e.getKey()), part = new File(game(c), e.getKey() + ".part"); Doc d = e.getValue();
            if (to.isFile() && to.length() == d.size) { done += d.size; continue; }
            to.getParentFile().mkdirs();
            try (InputStream in = r.openInputStream(d.uri); OutputStream o = new FileOutputStream(part)) {
                int n; while ((n = in.read(b)) > 0) { o.write(b, 0, n); done += n; progress.at(done, total, e.getKey()); }
            }
            if (!part.renameTo(to)) throw new IOException("No se pudo guardar " + to);
        }
    }
    private static String finish(Context c, String edition) throws IOException {
        Files.write(stamp(c).toPath(), edition.getBytes("UTF-8")); return edition;
    }
    static String edition(Context c) { try { return new String(Files.readAllBytes(stamp(c).toPath()), "UTF-8").trim(); } catch (IOException e) { return ""; } }
}
