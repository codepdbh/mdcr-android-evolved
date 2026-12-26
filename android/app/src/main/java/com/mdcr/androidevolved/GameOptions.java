package com.mdcr.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;

/** Launcher options, turned into the runtime's environment when the game process starts. */
final class GameOptions {
    static final class Option {
        final String key, title, defaultValue; final String[] values, labels; final boolean touch;
        Option(String key, String title, String defaultValue, String[] values, String[] labels) { this(key, title, defaultValue, values, labels, false); }
        /** touch: kept with the touch controls, which the game can change too. */
        Option(String key, String title, String defaultValue, String[] values, String[] labels, boolean touch) {
            this.touch = touch; this.key = key; this.title = title; this.defaultValue = defaultValue; this.values = values; this.labels = labels;
        }
        String label(String value) {
            for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return labels[i];
            return value;
        }
    }
    static final String SCALE = "scale", FPS = "fps", EFFECTS = "effects", LANGUAGE = "language", WIDE = "wide",
            SHOW_FPS = "show_fps", MOVIES = "movies", VOLUME = "volume", MAP = "map",
            STEER = "steer", SIDE = "side", SIZE = "size", ALPHA = "alpha", HAPTIC = "haptic";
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
        new Option(MAP, "Minimapa", "top",
            new String[] {"top", "original"}, new String[] {"Arriba a la izquierda", "Abajo · como en Xbox"}),
    };
    /** The controls: the launcher and the game's own menu show the same list. */
    static final Option[] CONTROLS = {
        new Option(STEER, "Dirección", "arrows",
            new String[] {"arrows", "wheel", "tilt"},
            new String[] {"Dos botones · izquierda y derecha", "Joystick · giro analógico", "Inclinar el teléfono"}, true),
        new Option(SIDE, "Lado de la dirección", "left",
            new String[] {"left", "right"}, new String[] {"Izquierda · pedales a la derecha", "Derecha · pedales a la izquierda"}, true),
        new Option(SIZE, "Tamaño de los botones", "1",
            new String[] {"0.8", "0.9", "1", "1.15", "1.3"}, new String[] {"80%", "90%", "100%", "115%", "130%"}, true),
        new Option(ALPHA, "Visibilidad de los botones", "1",
            new String[] {"0.3", "0.5", "0.75", "1"}, new String[] {"30%", "50%", "75%", "100%"}, true),
        new Option(HAPTIC, "Vibración al tocar", "1",
            new String[] {"1", "0"}, new String[] {"Activada", "Desactivada"}, true),
    };
    /** The race map's corner (title pixels of 720x480), below the title's safe margin. */
    static final int MAP_X = 60, MAP_Y = 26, MAP_SIZE = 125;
    private GameOptions() {}
    // The launcher and the game are two processes: MULTI_PROCESS reads again what the other one wrote.
    @SuppressWarnings("deprecation")
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("mdcr_game", Context.MODE_MULTI_PROCESS); }
    @SuppressWarnings("deprecation")
    static SharedPreferences touch(Context c) { return c.getSharedPreferences(RacingControlsView.PREFS, Context.MODE_MULTI_PROCESS); }
    static Option find(String key) { for (Option o : ALL) if (o.key.equals(key)) return o; for (Option o : CONTROLS) if (o.key.equals(key)) return o; throw new IllegalArgumentException(key); }
    static String get(Context c, String key) {
        Option o = find(key); String v = (o.touch ? touch(c) : prefs(c)).getString(key, o.defaultValue);
        for (String allowed : o.values) if (allowed.equals(v)) return v;
        return o.defaultValue;
    }
    static void set(Context c, String key, String value) { (find(key).touch ? touch(c) : prefs(c)).edit().putString(key, value).commit(); }
    static boolean mapOnTop(Context c) { return get(c, MAP).equals("top"); }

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
            "MC3_HUD_POS", mapOnTop(c) ? "1:" + MAP_X + "," + MAP_Y : "",
            "RECOMP_GL_TEX_MB", p.textureMb, "MDCR_GPU", p.family, "RECOMP_QUIET", "1", "RECOMP_TOUCH_PAD", "0",
        };
    }
    static void apply(Context c) throws android.system.ErrnoException {
        String[] a = arguments(c);
        for (int i = 0; i < a.length; i += 2) Os.setenv(a[i], a[i + 1], true);
    }
}
