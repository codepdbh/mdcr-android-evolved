package com.mdcr.androidevolved;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Reports to GitHub, after the NFSU2 port: the new-issue page opens with the device and the error lines
 * already written, and every error line of the session is left on the clipboard to paste. Nothing is sent by
 * itself; a report has this app's log, the phone and the launcher's options, never game files or saves.
 */
final class Diagnostics {
    static final String ISSUES = "https://github.com/codepdbh/mdcr-android-evolved/issues/new";
    /** GitHub refuses the link past roughly 8 KB once encoded, and an issue past 65536 characters. */
    private static final int URL_BUDGET = 7300, PASTE_LIMIT = 58000;
    private static final Pattern CRASH = Pattern.compile("\\[CRASH\\]|\\[FATAL\\]");
    private static final Pattern ERROR = Pattern.compile("\\[(CRASH|FATAL|ICALL|UNIMPL|hitch)\\]|error|fail|cannot|can't|not found|missing"
            + "|refused|invalid|incomplete|lost|abort|assert|watchdog|unsupported|no disc|out of memory|exception|fatal signal|not decodable", Pattern.CASE_INSENSITIVE);
    // The boot's tables, the same on every phone.
    private static final Pattern BOOT = Pattern.compile("^\\s+\\[ ?\\d+\\] |^\\s+(XBE|Kernel|Stack|TLS|TIB|Contiguous|NV2A|AC97|MCPX|Flash|Loaded)\\b");

    private Diagnostics() {}

    /** How the game's process ended, when the player has not been asked about it yet, or null. */
    static String unreportedCrash(Context c) {
        if (Build.VERSION.SDK_INT < 30) return null;
        SharedPreferences prefs = GameOptions.prefs(c);
        long seen = prefs.getLong("crash_seen", 0);
        try {
            for (ApplicationExitInfo e : ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(c.getPackageName(), 0, 8)) {
                if (e.getTimestamp() <= seen || !e.getProcessName().endsWith(":game")) continue;
                String what = reason(e.getReason());
                if (what != null) return what + (e.getDescription() == null ? "" : " (" + e.getDescription() + ")");
            }
        } catch (RuntimeException ignored) { }
        return null;
    }
    private static String reason(int r) {
        return r == ApplicationExitInfo.REASON_CRASH || r == ApplicationExitInfo.REASON_CRASH_NATIVE ? "El juego se cerró inesperadamente"
                : r == ApplicationExitInfo.REASON_ANR ? "El juego dejó de responder"
                : r == ApplicationExitInfo.REASON_LOW_MEMORY ? "Android cerró el juego por falta de memoria" : null;
    }
    static void acknowledge(Context c) { GameOptions.prefs(c).edit().putLong("crash_seen", System.currentTimeMillis()).commit(); }

    private static String summary(Context c) {
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mem);
        String version = "?"; try { version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        StringBuilder s = new StringBuilder("MDCR Android Evolved " + version + " · " + (android.os.Process.is64Bit() ? "64 bits" : "32 bits")
                + "\nTeléfono: " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nSoC: " + (Build.VERSION.SDK_INT >= 31 ? Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : Build.HARDWARE)
                + "\nGPU: " + GpuProfile.of(c).describe() + "\nRAM: " + (mem.totalMem >> 20) + " MB"
                + "\nJuego: " + (GameFiles.ready(c) ? "instalado, edición " + GameFiles.edition(c) : "sin instalar") + "\nOpciones:");
        for (GameOptions.Option o : GameOptions.ALL) s.append(' ').append(o.key).append('=').append(GameOptions.get(c, o.key));
        for (GameOptions.Option o : GameOptions.CONTROLS) s.append(' ').append(o.key).append('=').append(GameOptions.get(c, o.key));
        return s.append('\n').toString();
    }

    private static List<String> read(File f) {
        List<String> out = new ArrayList<>();
        if (!f.isFile()) return out;
        try (RandomAccessFile in = new RandomAccessFile(f, "r")) {
            // A long session: its beginning (the GPU, the settings) and its end.
            long n = in.length(); int part = 512 * 1024;
            byte[] head = new byte[(int) Math.min(n, part)]; in.readFully(head);
            Collections.addAll(out, new String(head, StandardCharsets.UTF_8).split("\n"));
            if (n > part) {
                long from = Math.max(part, n - part); byte[] tail = new byte[(int) (n - from)]; in.seek(from); in.readFully(tail);
                Collections.addAll(out, new String(tail, StandardCharsets.UTF_8).split("\n"));
            }
        } catch (IOException e) { out.add("(no se pudo leer " + f.getName() + ": " + e.getMessage() + ")"); }
        return out;
    }
    /** Android's own lines about this app: Java exceptions and native crashes. An app reads only its own. */
    private static List<String> logcat() {
        List<String> out = new ArrayList<>(); Process p = null;
        try {
            p = new ProcessBuilder("logcat", "-d", "-b", "main,crash", "-v", "time", "-t", "4000", "AndroidRuntime:E", "DEBUG:F", "libc:F", "MDCR:W", "SDL:E", "*:S").redirectErrorStream(true).start();
            Process running = p;
            Thread limit = new Thread(() -> { try { if (!running.waitFor(5, TimeUnit.SECONDS)) running.destroyForcibly(); } catch (InterruptedException e) { running.destroyForcibly(); } });
            limit.setDaemon(true); limit.start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = in.readLine()) != null && out.size() < 600;) if (!l.startsWith("-----")) out.add(l);
            }
        } catch (IOException ignored) { } finally { if (p != null) p.destroy(); }
        return out;
    }
    private static List<String> exits(Context c) {
        List<String> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 30) try {
            for (ApplicationExitInfo e : ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(c.getPackageName(), 0, 6))
                if (e.getProcessName().endsWith(":game")) out.add("cierre " + new java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date(e.getTimestamp()))
                        + " motivo=" + e.getReason() + " estado=" + e.getStatus() + " " + e.getDescription());
        } catch (RuntimeException ignored) { }
        return out;
    }
    /** Short enough to share a link with others, and without what is the same in every line. */
    private static String compact(String l) {
        l = l.replaceAll("/data/app/\\S*/", "").replaceAll("/storage/emulated/0/Android/data/com\\.mdcr\\.androidevolved/files", "<files>").replaceAll(" ?\\(BuildId: [0-9a-f]+\\)", "").replaceAll("\\s+$", "");
        return l.length() > 400 ? l.substring(0, 400) + "…" : l;
    }
    /** Lines that differ only in their numbers become one, with how often it came. */
    private static List<String> distinct(List<String> lines) {
        LinkedHashMap<String, int[]> count = new LinkedHashMap<>(); Map<String, String> last = new HashMap<>();
        for (String l : lines) {
            String key = l.replaceAll("\\b(0x)?[0-9A-Fa-f]*[0-9][0-9A-Fa-f]*\\b", "#");
            count.computeIfAbsent(key, k -> new int[1])[0]++; last.put(key, l);
        }
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, int[]> e : count.entrySet()) out.add(last.get(e.getKey()) + (e.getValue()[0] > 1 ? "  (x" + e.getValue()[0] + ")" : ""));
        return out;
    }

    /** One session: what went wrong, everything from the crash on, and its last lines. */
    private static final class Session {
        final List<String> errors = new ArrayList<>(), crash = new ArrayList<>(), rest = new ArrayList<>();
        Session(List<String> lines) {
            List<String> found = new ArrayList<>(), other = new ArrayList<>(); boolean down = false;
            for (String l : lines) {
                if (l.trim().isEmpty()) continue;
                down |= CRASH.matcher(l).find();
                if (down) { if (crash.size() < 200) crash.add(compact(l)); }
                else if (BOOT.matcher(l).find()) continue;
                else if (ERROR.matcher(l).find()) found.add(compact(l));
                else other.add(compact(l));
            }
            errors.addAll(distinct(found)); rest.addAll(distinct(other));
        }
    }

    static final class Issue {
        final Uri uri; final String full;
        Issue(Uri uri, String full) { this.uri = uri; this.full = full; }
    }
    private static String encode(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }
    private static <T> List<T> last(List<T> l, int n) { return l.size() <= n ? l : l.subList(l.size() - n, l.size()); }
    private static <T> List<T> first(List<T> l, int n) { return l.size() <= n ? l : l.subList(0, n); }

    /** what: how the game ended or what failed, null when the player reports something else. Off the main thread. */
    static Issue issue(Context c, String what) {
        File dir = GameFiles.root(c);
        Session now = new Session(read(new File(dir, "mcdub3remix_log.txt"))), before = new Session(read(new File(dir, "mcdub3remix_log_prev.txt")));
        boolean older = now.crash.isEmpty() && !before.crash.isEmpty();      // opened again after a crash: the crash is what matters
        Session s = older ? before : now;
        List<String> android = new ArrayList<>(exits(c)); for (String l : logcat()) android.add(compact(l));
        String title = "[Android] " + Build.MODEL + ": " + (what == null ? "" : what.replaceAll(" \\(.*", ""));
        String head = "### Qué pasó\n" + (what == null ? "" : what + "\n") + "\n\n### Qué estabas haciendo\n\n\n### Teléfono\n" + summary(c);
        int crash = Math.min(s.crash.size(), 60), errors = Math.min(s.errors.size(), 60), rest = Math.min(s.rest.size(), 25), sys = Math.min(android.size(), 20);
        String link;
        for (;;) {
            StringBuilder b = new StringBuilder(head).append("\n### Líneas de error").append(older ? " (sesión anterior, la que falló)" : "").append("\n```\n");
            for (String l : first(s.crash, crash)) b.append(l).append('\n');
            for (String l : last(s.errors, errors)) b.append(l).append('\n');
            if (s.crash.isEmpty() && s.errors.isEmpty()) b.append("(ninguna)\n");
            if (sys > 0 && !android.isEmpty()) { b.append("--- Android ---\n"); for (String l : first(android, sys)) b.append(l).append('\n'); }
            if (rest > 0) { b.append("--- últimas líneas ---\n"); for (String l : last(s.rest, rest)) b.append(l).append('\n'); }
            link = ISSUES + "?title=" + encode(title) + "&body=" + encode(b.append("```\n").toString());
            if (link.length() <= URL_BUDGET) break;
            if (rest > 0) rest = Math.max(0, rest - 3); else if (sys > 3) sys--; else if (errors > 5) errors--; else if (crash > 3) crash--;
            else if (errors > 0) errors--; else if (sys > 0) sys--; else if (crash > 0) crash--; else break;
        }
        StringBuilder full = new StringBuilder("<details><summary>Registro completo</summary>\n\n```\n");
        for (String l : s.crash) full.append(l).append('\n');
        full.append("--- errores ---\n"); for (String l : s.errors) full.append(l).append('\n');
        full.append("--- Android ---\n"); for (String l : android) full.append(l).append('\n');
        full.append("--- resto ---\n");
        int room = PASTE_LIMIT - full.length(), n = 0; for (int i = s.rest.size() - 1; i >= 0 && (room -= s.rest.get(i).length() + 1) > 0; i--) n++;
        for (String l : last(s.rest, n)) full.append(l).append('\n');
        if (full.length() > PASTE_LIMIT) full.setLength(PASTE_LIMIT);
        return new Issue(Uri.parse(link), full.append("\n```\n</details>\n").toString());
    }
}
