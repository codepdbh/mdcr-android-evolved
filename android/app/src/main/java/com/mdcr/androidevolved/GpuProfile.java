package com.mdcr.androidevolved;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.opengl.*;
import android.os.Build;
import java.util.Locale;
import java.util.regex.*;

/** This phone's GPU and the settings "Automático" means on it. */
final class GpuProfile {
    final String renderer, family, scale, fps, quality, textureMb; final int tier;
    private static final String[] TIER = {"básica", "media", "alta", "muy alta"};

    private GpuProfile(String renderer, String family, int tier, long ramMb) {
        this.renderer = renderer; this.family = family; this.tier = tier;
        scale = new String[] {"0.65", "1", "1.5", "2"}[tier];
        fps = tier >= 2 ? "60" : "30";
        quality = tier == 0 ? "low" : tier == 1 ? "medium" : "high";
        textureMb = ramMb < 3000 ? "96" : ramMb < 4500 ? "128" : "256";
    }
    String describe() { return (renderer.isEmpty() ? "GPU desconocida" : renderer) + " · gama " + TIER[tier]; }

    static GpuProfile of(Context c) {
        String r = renderer(c), g = r.toLowerCase(Locale.ROOT), family = "other"; int tier = 1;
        Matcher m;
        if ((m = Pattern.compile("adreno[^0-9]*([0-9]{3})").matcher(g)).find()) {
            int n = Integer.parseInt(m.group(1)); family = "adreno";
            tier = n >= 730 ? 3 : n >= 650 && n < 700 || n >= 710 ? 2 : n >= 618 && n != 619 ? 1 : 0;
        } else if ((m = Pattern.compile("mali-g([0-9]+)(?:[^0-9]*mc([0-9]+))?").matcher(g)).find()) {
            int n = Integer.parseInt(m.group(1)), cores = m.group(2) == null ? 4 : Integer.parseInt(m.group(2)); family = "mali";
            // MC counts matter: a Helio G99's G57 MC2 is far from a Dimensity's G57 MC5
            tier = n >= 710 && cores >= 7 ? 3 : n >= 610 && cores >= 4 || n >= 77 && n < 100 && cores >= 7 ? 2
                 : n == 57 && cores <= 2 || n == 52 || n == 51 || n == 31 ? 0 : 1;
        } else if (g.contains("immortalis")) { family = "mali"; tier = 3; }
        else if (g.contains("xclipse")) { family = "xclipse"; tier = g.contains("530") || g.contains("540") ? 2 : 3; }
        else if (g.contains("powervr") || g.contains("img") || g.contains("bxm") || g.contains("d-series")) {
            family = "powervr"; tier = g.contains("dxt") ? 2 : 0;
        } else if (g.contains("mali") || g.contains("maleoon")) { family = "mali"; tier = g.contains("maleoon") ? 2 : 0; }
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mem);
        long mb = mem.totalMem >> 20;
        if (mb < 3000) tier = 0;
        return new GpuProfile(r, family, tier, mb);
    }

    private static String renderer(Context c) {
        SharedPreferences prefs = GameOptions.prefs(c);
        String key = "gpu_" + Integer.toHexString(Build.FINGERPRINT.hashCode()), name = prefs.getString(key, null);
        if (name != null) return name;
        name = "";
        try {
            EGLDisplay d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); int[] v = new int[2];
            if (!EGL14.eglInitialize(d, v, 0, v, 1)) return name;
            EGLConfig[] cfg = new EGLConfig[1]; int[] n = new int[1];
            EGL14.eglChooseConfig(d, new int[] {EGL14.EGL_RENDERABLE_TYPE, 4, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE}, 0, cfg, 0, 1, n, 0);
            if (n[0] < 1) return name;
            EGLContext x = EGL14.eglCreateContext(d, cfg[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            EGLSurface s = EGL14.eglCreatePbufferSurface(d, cfg[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            if (EGL14.eglMakeCurrent(d, s, s, x)) {
                String r = GLES20.glGetString(GLES20.GL_RENDERER); if (r != null) name = r.trim();
                EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            }
            EGL14.eglDestroySurface(d, s); EGL14.eglDestroyContext(d, x);
        } catch (RuntimeException ignored) { }
        if (!name.isEmpty()) prefs.edit().putString(key, name).apply();
        return name;
    }
}
