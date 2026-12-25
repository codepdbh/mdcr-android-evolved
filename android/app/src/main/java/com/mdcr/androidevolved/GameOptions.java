package com.mdcr.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;

/** Launcher options, turned into the runtime's environment when the game process starts. */
final class GameOptions {
    static final class Option {
        final String key, title, defaultValue; final String[] values, labels;
        Option(String key, String title, String defaultValue, String[] values, String[] labels) {
            this.key = key; this.title = title; this.defaultValue = defaultValue; this.values = values; this.labels = labels;
        }
        String label(String value) {
            for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return labels[i];
            return value;
        }
    }
    static final String SCALE = "scale", FPS = "fps", EFFECTS = "effects", LANGUAGE = "language", WIDE = "wide",
            SHOW_FPS = "show_fps", MOVIES = "movies", VOLUME = "volume";
    /** "auto" follows this phone's GPU (GpuProfile). */
    static final Option[] ALL = {
        new Option(SCALE, "Resolución interna", "auto",
            new String[] {"auto", "0.5", "0.65", "0.8", "1", "1.5", "2", "3"},
            new String[] {"Automática", "50% · máximo rendimiento", "65%", "80%", "100% · original de Xbox (480p)", "720p", "960p", "1440p · gama alta"}),
        new Option(FPS, "Fotogramas por segundo", "auto",
            new String[] {"auto", "30", "60", "120"},
            new String[] {"Automático", "30 FPS · como en Xbox", "60 FPS en carrera", "120 FPS en carrera · muy alta"}),
        new Option(EFFECTS, "Calidad de imagen", "auto",
            new String[] {"auto", "low", "medium", "high"},
            new String[] {"Automática", "Baja · más FPS", "Media", "Alta · FXAA, nitidez y filtro 8x"}),
        new Option(LANGUAGE, "Idioma del juego", "es",
            new String[] {"es", "en", "fr", "de", "it"},
            new String[] {"Español", "English", "Français", "Deutsch", "Italiano"}),
        new Option(WIDE, "Formato de pantalla", "1",
            new String[] {"1", "0"}, new String[] {"Panorámico 16:9", "Original 4:3"}),
        new Option(MOVIES, "Vídeos de introducción", "1",
            new String[] {"1", "0"}, new String[] {"Mostrar", "Saltar"}),
        new Option(VOLUME, "Volumen", "100",
            new String[] {"100", "75", "50", "25", "0"}, new String[] {"100%", "75%", "50%", "25%", "Silencio"}),
        new Option(SHOW_FPS, "Contador de FPS", "0",
            new String[] {"0", "1"}, new String[] {"Oculto", "Visible"}),
    };
    private GameOptions() {}
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("mdcr_game", Context.MODE_PRIVATE); }
    static Option find(String key) { for (Option o : ALL) if (o.key.equals(key)) return o; throw new IllegalArgumentException(key); }
    static String get(Context c, String key) {
        Option o = find(key); String v = prefs(c).getString(key, o.defaultValue);
        for (String allowed : o.values) if (allowed.equals(v)) return v;
        return o.defaultValue;
    }
    static void set(Context c, String key, String value) { prefs(c).edit().putString(key, value).commit(); }

    private static String[] arguments(Context c) {
        GpuProfile p = GpuProfile.of(c);
        String scale = get(c, SCALE), fps = get(c, FPS), q = get(c, EFFECTS);
        if (scale.equals("auto")) scale = p.scale;
        if (fps.equals("auto")) fps = p.fps;
        if (q.equals("auto")) q = p.quality;
        String language = GameFiles.edition(c).startsWith("usa") ? "en" : get(c, LANGUAGE); // the USA disc has English only
        boolean high = q.equals("high"), low = q.equals("low");
        return new String[] {
            "RECOMP_GL_SCALE", scale, "MC3_FRAME_RATE", fps,
            "RECOMP_GL_FXAA", high ? "1" : "0", "RECOMP_GL_SHARPEN", high ? "0.5" : "0",
            "RECOMP_GL_ANISO", high ? "8" : low ? "1" : "2", "RECOMP_GL_UI_SCALE", high ? "2" : "1",
            "RECOMP_GL_MOVIE_HD", high ? "1" : "0",
            "RECOMP_LANGUAGE", language, "RECOMP_PAL", language.equals("en") ? "0" : "1", "RECOMP_WIDESCREEN", get(c, WIDE),
            "MC3_SKIP_MOVIES", get(c, MOVIES).equals("0") ? "1" : "0",
            "RECOMP_AUDIO_VOLUME", get(c, VOLUME),
            "RECOMP_GL_TEX_MB", p.textureMb, "MDCR_GPU", p.family, "RECOMP_QUIET", "1", "RECOMP_TOUCH_PAD", "0",
        };
    }
    static void apply(Context c) throws android.system.ErrnoException {
        String[] a = arguments(c);
        for (int i = 0; i < a.length; i += 2) Os.setenv(a[i], a[i + 1], true);
    }
}
