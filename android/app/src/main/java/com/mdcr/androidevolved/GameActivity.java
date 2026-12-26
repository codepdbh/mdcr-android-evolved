package com.mdcr.androidevolved;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.*;
import android.hardware.input.InputManager;
import android.os.*;
import android.system.Os;
import android.view.*;
import android.widget.*;
import org.libsdl.app.SDLActivity;

/** The game: SDL's activity with the touch controls on top. */
public final class GameActivity extends SDLActivity {
    /** Player 1's touch pad: digital buttons, the eight analog ones and the steering, -1..1; ramp: eased towards it. */
    static native void nativePad(int digital, int analog, float steer, float stickY, boolean ramp);
    static native boolean nativeDriving();
    static native int nativeFrames();

    private RacingControlsView controls; private TextView fps; private boolean foreground;
    private int buttons, lastFrames; private long lastFrameTime; private float touchSteer, tiltSteer; private boolean touchRamp;
    private PadMap padMap; private int padButtons; private final java.util.HashMap<Integer, Integer> padHeld = new java.util.HashMap<>();
    private boolean tiltInvert, tiltCalibrate = true; private float tiltSensitivity = 1, tiltNeutral, tiltFiltered;
    private SensorManager sensors; private Sensor gravity; private InputManager inputs;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override protected String[] getLibraries() { return new String[] {"SDL2", "main"}; }
    @Override protected void onCreate(Bundle state) {
        try { GameOptions.apply(this); Os.setenv("MC3_LAUNCHER_GAME_DIR", GameFiles.game(this).getAbsolutePath(), true); }
        catch (Exception e) { android.util.Log.e("MDCR", "settings", e); }
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (mLayout == null) return;                  // SDL could not load the game: it shows its own message
        controls = new RacingControlsView(this, new RacingControlsView.Pad() {
            @Override public void button(int code, boolean down) { buttons = down ? buttons | 1 << code : buttons & ~(1 << code); send(); }
            @Override public void steer(float x, boolean ramp) { touchSteer = x; touchRamp = ramp; send(); }
        }, this::tiltOptions, this::quit, () -> showFps(fps.getVisibility() != View.VISIBLE), () -> padMap.show(this));
        padMap = new PadMap(this);
        mLayout.addView(controls, new ViewGroup.LayoutParams(-1, -1));
        fps = new TextView(this); fps.setTextColor(0xFF7CFF8A); fps.setTextSize(13); fps.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        fps.setShadowLayer(3, 0, 0, Color.BLACK); RelativeLayout.LayoutParams p = new RelativeLayout.LayoutParams(-2, -2);
        p.addRule(RelativeLayout.CENTER_HORIZONTAL); p.topMargin = 6; mLayout.addView(fps, p);
        showFps(GameOptions.get(this, GameOptions.SHOW_FPS).equals("1"));
        SharedPreferences s = GameOptions.touch(this);
        tiltInvert = s.getBoolean("tilt.invert", false); tiltSensitivity = s.getFloat("tilt.sensitivity", 1);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY); if (gravity == null) gravity = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        inputs = (InputManager) getSystemService(INPUT_SERVICE); inputs.registerInputDeviceListener(devices, main); gamepads();
    }
    private void showFps(boolean on) { fps.setVisibility(on ? View.VISIBLE : View.GONE); GameOptions.set(this, GameOptions.SHOW_FPS, on ? "1" : "0"); }
    private void send() {
        // codes 0-7 analog (A B X Y BLACK WHITE LT RT), 8.. digital in the Xbox pad's order
        boolean useTilt = controls != null && controls.tilting() && controls.isDriving(); int all = buttons | padButtons;
        nativePad(all >> 8 & 0xFF, all & 0xFF, useTilt ? tiltSteer : touchSteer, 0, !useTilt && touchRamp);
    }
    private final Runnable poll = new Runnable() { @Override public void run() {
        if (!foreground) return;
        controls.setGameMode(nativeDriving());
        long now = SystemClock.uptimeMillis();
        if (now - lastFrameTime >= 1000) { int f = nativeFrames();
            if (lastFrameTime != 0) fps.setText(Math.round((f - lastFrames) * 1000f / (now - lastFrameTime)) + " FPS");
            lastFrames = f; lastFrameTime = now; }
        main.postDelayed(this, 250); } };

    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) immersive(); }
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override protected void onResume() { super.onResume(); foreground = true; if (controls != null) { main.post(poll); sensor(); } }
    @Override protected void onPause() { foreground = false; main.removeCallbacks(poll); if (controls != null) { controls.releaseAll(); padHeld.clear(); padButtons = 0; sensors.unregisterListener(tiltListener); } super.onPause(); }
    @Override protected void onDestroy() { if (inputs != null) inputs.unregisterInputDeviceListener(devices); super.onDestroy(); }
    private void quit() {
        new AlertDialog.Builder(this).setTitle("Salir del juego").setMessage("El progreso que no se haya guardado se perderá.")
            .setPositiveButton("Salir", (d, w) -> { finishAndRemoveTask(); startActivity(new android.content.Intent(this, LauncherActivity.class)); main.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300); })
            .setNegativeButton("Seguir jugando", null).show();
    }
    @Override public void onBackPressed() { if (controls != null) quit(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice d = e.getDevice();
        boolean pad = d != null && ((d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (d.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK);
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && !pad) { if (e.getAction() == KeyEvent.ACTION_UP) quit(); return true; }
        if (pad && controls != null) controls.gamepadUsed();
        if (pad && padMap != null && mapped(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    /** The player's own buttons (PadMap): only while driving, and a button is released where it was pressed. */
    private boolean mapped(KeyEvent e) {
        int key = e.getKeyCode(); Integer held = padHeld.get(key);
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (held == null) return false;
            padHeld.remove(key); if (held >= 0) { padButtons &= ~(1 << held); send(); } return true;
        }
        if (held != null) return true;
        int code = nativeDriving() ? padMap.code(key) : PadMap.PASS;
        if (code == PadMap.PASS) return false;
        padHeld.put(key, code); if (code >= 0) { padButtons |= 1 << code; send(); } return true;
    }
    /** Always landscape: SDL asks for every orientation when its window is resizable. */
    @Override public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    // ---- Gamepads: only external ones; some phones' sensors call themselves joysticks ----
    private final InputManager.InputDeviceListener devices = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { gamepads(); } @Override public void onInputDeviceRemoved(int id) { gamepads(); } @Override public void onInputDeviceChanged(int id) { gamepads(); } };
    private void gamepads() {
        boolean found = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id); if (d == null || d.isVirtual() || !d.isExternal()) continue;
            found |= (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (d.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && d.getMotionRange(MotionEvent.AXIS_X) != null && d.getMotionRange(MotionEvent.AXIS_Y) != null;
        }
        controls.setGamepadConnected(found);
    }

    // ---- Tilt steering ----
    private void sensor() { sensors.unregisterListener(tiltListener); tiltSteer = 0; tiltCalibrate = true; if (foreground && controls.tilting() && gravity != null) sensors.registerListener(tiltListener, gravity, SensorManager.SENSOR_DELAY_GAME); send(); }
    private final SensorEventListener tiltListener = new SensorEventListener() {
        @Override public void onAccuracyChanged(Sensor s, int a) {}
        @Override public void onSensorChanged(SensorEvent e) {
            int r = getWindowManager().getDefaultDisplay().getRotation();
            float h = r == Surface.ROTATION_90 ? e.values[1] : r == Surface.ROTATION_270 ? -e.values[1] : -e.values[0];
            if (tiltCalibrate) { tiltNeutral = tiltFiltered = h; tiltCalibrate = false; }
            tiltFiltered += .35f * (h - tiltFiltered);
            float t = (tiltFiltered - tiltNeutral) * tiltSensitivity * (tiltInvert ? -1 : 1) / 4.5f, dead = .06f;
            t = Math.abs(t) < dead ? 0 : (t - Math.signum(t) * dead) / (1 - dead);
            tiltSteer = Math.max(-1, Math.min(1, t)); send();
        } };
    private void tiltOptions() {
        if (gravity == null) { if (controls.tilting()) { GameOptions.set(this, GameOptions.STEER, "arrows"); controls.relayout(); } Toast.makeText(this, "Este teléfono no tiene acelerómetro", Toast.LENGTH_LONG).show(); return; }
        LinearLayout f = new LinearLayout(this); f.setOrientation(LinearLayout.VERTICAL); int p = Math.round(24 * getResources().getDisplayMetrics().density); f.setPadding(p, p / 3, p, 0);
        CheckBox inv = new CheckBox(this); inv.setText("Invertir dirección"); inv.setChecked(tiltInvert); f.addView(inv);
        TextView l = new TextView(this); l.setText("Sensibilidad"); f.addView(l);
        SeekBar s = new SeekBar(this); s.setMax(25); s.setProgress(Math.round(tiltSensitivity * 10) - 5); f.addView(s);
        TextView help = new TextView(this); help.setText("Sostén el teléfono en tu posición de juego al aplicar."); f.addView(help);
        new AlertDialog.Builder(this).setTitle("Conducción por inclinación").setView(f).setPositiveButton("Aplicar y calibrar", (d, w) -> {
            GameOptions.set(this, GameOptions.STEER, "tilt"); controls.relayout(); tiltInvert = inv.isChecked(); tiltSensitivity = (s.getProgress() + 5) / 10f;
            GameOptions.touch(this).edit().putBoolean("tilt.invert", tiltInvert).putFloat("tilt.sensitivity", tiltSensitivity).apply();
            sensor(); }).setNegativeButton("Cancelar", null).setOnDismissListener(d -> sensor()).show();
    }
}
