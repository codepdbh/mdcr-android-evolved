package com.mdcr.androidevolved;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/** Which button of a physical gamepad does what while driving. Menus keep the pad's own buttons. */
final class PadMap {
    // What the player reads, the Xbox control behind it (RacingControlsView's codes) and the button it has by default.
    private static final String[] NAMES = {"Acelerar", "Frenar", "Freno de mano", "Nitro", "Peso a dos ruedas", "Habilidad especial",
            "Cámara", "Luces", "Mirar atrás", "Mapa de la ciudad", "Pausa"};
    private static final int[] CODES = {RacingControlsView.RT, RacingControlsView.LT, RacingControlsView.A, RacingControlsView.X, RacingControlsView.B,
            RacingControlsView.LS, RacingControlsView.BLACK, RacingControlsView.WHITE, RacingControlsView.Y, RacingControlsView.BACK, RacingControlsView.START};
    private static final int[] DEFAULTS = {0, 0, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START};
    private final int[] keys = new int[CODES.length];

    PadMap(Context c) { load(c); }
    void load(Context c) {
        SharedPreferences p = GameOptions.touch(c);
        for (int i = 0; i < CODES.length; i++) keys[i] = p.getInt("pad." + CODES[i], DEFAULTS[i]);
    }
    /** The control for a button: PASS when SDL already does the right thing, NONE for a button left without a job. */
    static final int PASS = -1, NONE = -2;
    int code(int key) {
        boolean known = false;
        for (int i = 0; i < CODES.length; i++) {
            if (keys[i] == key) return DEFAULTS[i] == key ? PASS : CODES[i];
            known |= DEFAULTS[i] == key;
        }
        return known ? NONE : PASS;
    }
    private static boolean assignable(int key) {
        return KeyEvent.isGamepadButton(key) && key != KeyEvent.KEYCODE_BUTTON_L2 && key != KeyEvent.KEYCODE_BUTTON_R2 && key != KeyEvent.KEYCODE_BUTTON_MODE;
    }
    /** The button's old job goes to the button this one leaves. */
    private void assign(Context c, int action, int key) {
        for (int i = 0; i < keys.length; i++) if (i != action && keys[i] == key) keys[i] = keys[action];
        keys[action] = key;
        SharedPreferences.Editor e = GameOptions.touch(c).edit();
        for (int i = 0; i < keys.length; i++) e.putInt("pad." + CODES[i], keys[i]);
        e.commit();
    }
    private String label(int i) {
        if (keys[i] == 0) return DEFAULTS[i] == 0 ? "gatillo " + (i == 0 ? "derecho" : "izquierdo") : "sin botón";
        String name = KeyEvent.keyCodeToString(keys[i]).replace("KEYCODE_BUTTON_", "")
                .replace("THUMBL", "L3").replace("THUMBR", "R3").replace("SELECT", "Select").replace("START", "Start");
        return DEFAULTS[i] == 0 ? name + " (y el gatillo)" : name;
    }
    void show(Activity a) {
        String[] rows = new String[NAMES.length];
        for (int i = 0; i < rows.length; i++) rows[i] = NAMES[i] + ": " + label(i);
        new AlertDialog.Builder(a).setTitle("Mando físico · al conducir").setItems(rows, (d, which) -> listen(a, which))
                .setNeutralButton("Restablecer", (d, w) -> {
                    SharedPreferences.Editor e = GameOptions.touch(a).edit(); for (int code : CODES) e.remove("pad." + code); e.commit(); load(a); show(a); })
                .setNegativeButton("Cerrar", null).show();
    }
    private void listen(Activity a, int action) {
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(NAMES[action]).setMessage("Pulsa el botón del mando que quieras usar.")
                .setNegativeButton("Cancelar", (d, w) -> show(a)).create();
        dialog.setOnKeyListener((d, key, e) -> {
            if (!assignable(key)) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) { assign(a, action, key); d.dismiss(); show(a); }
            return true;
        });
        dialog.show();
    }
}
