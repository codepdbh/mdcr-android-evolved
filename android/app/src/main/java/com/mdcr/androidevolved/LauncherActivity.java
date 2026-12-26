package com.mdcr.androidevolved;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Launcher in the style of the NFSU2 port: game files and JUGAR on the left, options on the right. */
public final class LauncherActivity extends Activity {
    private static final int PICK_FOLDER = 1, ACCENT = 0xFFFF3B30;
    static final String CHANNEL = "https://www.youtube.com/@daniel54bhp";
    // The copy goes on when the activity is recreated: one per process.
    private static volatile boolean installing; private static volatile String progressText = "", installError; private static volatile int progress;
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView status; private Button play, pick; private ProgressBar bar; private LinearLayout options;
    private final Runnable tick = new Runnable() { @Override public void run() { refresh(); if (installing) main.postDelayed(this, 250); } };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(build());
        immersive();
    }
    @Override protected void onResume() {
        super.onResume(); refresh(); if (installing) main.post(tick);
        String crash = Diagnostics.unreportedCrash(this); if (crash == null) return;
        Diagnostics.acknowledge(this);
        new AlertDialog.Builder(this).setTitle("El juego se cerró").setMessage(crash + ".\n\n¿Quieres enviar las líneas de error a GitHub para que se pueda corregir?")
            .setPositiveButton("Reportar", (d, w) -> report(crash)).setNegativeButton("Ahora no", null).show();
    }
    /** Opens GitHub's new issue with the error lines written; the whole log waits on the clipboard. */
    private void report(String what) {
        Toast.makeText(this, "Preparando el registro…", Toast.LENGTH_SHORT).show();
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Diagnostics.Issue issue; try { issue = Diagnostics.issue(app, what); }
            catch (RuntimeException e) { android.util.Log.e("MDCR", "report", e); main.post(() -> Toast.makeText(app, "No se pudo preparar el registro: " + e, Toast.LENGTH_LONG).show()); return; }
            main.post(() -> { if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this).setTitle("Reportar un problema en GitHub").setMessage("Se abrirá GitHub con los datos del teléfono y las líneas de error ya escritas. "
                        + "Cuenta qué pasó y pulsa el botón para enviar; no hay que adjuntar nada. Necesitas una cuenta de GitHub.\n\nEl registro completo queda copiado: "
                        + "pégalo al final del texto para enviar todas las líneas.\n\nEl reporte es público. No incluye archivos del juego ni partidas.")
                    .setPositiveButton("Abrir GitHub", (d, w) -> { copy(issue.full); open(issue.uri.toString()); })
                    .setNeutralButton("Solo copiar", (d, w) -> { copy(issue.full); Toast.makeText(this, "Registro copiado", Toast.LENGTH_SHORT).show(); })
                    .setNegativeButton("Cancelar", null).show(); });
        }, "report").start();
    }
    private void copy(String text) {
        try { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("MDCR", text)); }
        catch (RuntimeException e) { Toast.makeText(this, "No se pudo copiar el registro", Toast.LENGTH_LONG).show(); }
    }
    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, "No hay un navegador para abrir " + url, Toast.LENGTH_LONG).show(); }
    }
    @Override protected void onPause() { main.removeCallbacks(tick); super.onPause(); }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) immersive(); }
    private void immersive() {
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private View build() {
        FrameLayout screen = new FrameLayout(this);
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.background); back.setScaleType(ImageView.ScaleType.CENTER_CROP);
        back.setColorFilter(0x66000000, PorterDuff.Mode.SRC_ATOP);
        screen.addView(back, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout columns = new LinearLayout(this); columns.setPadding(dp(32), dp(12), dp(32), dp(12));
        screen.addView(columns, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout left = column(); ScrollView leftScroll = new ScrollView(this); leftScroll.setFillViewport(true); leftScroll.addView(left);
        columns.addView(leftScroll, new LinearLayout.LayoutParams(0, -1, 1.1f));
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.logo); header.addView(logo, new LinearLayout.LayoutParams(dp(78), dp(78)));
        LinearLayout titles = column(); titles.setPadding(dp(14), 0, 0, 0);
        TextView name = label("MDCR ANDROID EVOLVED", 21, Color.WHITE, true); name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
        titles.addView(name); titles.addView(label("Midnight Club 3 DUB Edition Remix · nativo para Android", 12, 0xB3FFFFFF, false));
        header.addView(titles); left.addView(header);

        LinearLayout card = card(); left.addView(card, params(-2, 8));
        card.addView(label("ARCHIVOS DEL JUEGO", 12, ACCENT, true));
        status = label("", 13, 0xE6FFFFFF, false); status.setPadding(0, dp(4), 0, dp(4)); card.addView(status);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT)); card.addView(bar, params(-2, 2));
        pick = button("Elegir carpeta de la ISO", false); pick.setOnClickListener(v -> pickFolder()); card.addView(pick, params(dp(44), 6));

        play = button("JUGAR", true); play.setOnClickListener(v -> launch()); left.addView(play, params(dp(56), 10));
        Button channel = button("Canal del desarrollador", false);
        channel.setOnClickListener(v -> open(CHANNEL));
        Button report = button("Reportar un problema", false); report.setOnClickListener(v -> report(installError == null ? null : "No se pudo instalar: " + installError));
        LinearLayout links = new LinearLayout(this); left.addView(links, params(dp(42), 8));
        links.addView(report, new LinearLayout.LayoutParams(0, -1, 1f)); LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1.2f); cp.leftMargin = dp(8); links.addView(channel, cp);

        LinearLayout right = card(); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -1, 1f); rp.leftMargin = dp(20); columns.addView(right, rp);
        right.addView(label("OPCIONES", 12, ACCENT, true));
        right.addView(label(GpuProfile.of(this).describe(), 12, 0x99FFFFFF, false));
        ScrollView scroll = new ScrollView(this); options = column(); scroll.addView(options); right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return screen;
    }

    private void refresh() {
        boolean ready = GameFiles.ready(this) && !installing;
        bar.setVisibility(installing ? View.VISIBLE : View.GONE); bar.setProgress(progress);
        pick.setVisibility(installing ? View.GONE : View.VISIBLE); pick.setText(ready ? "Volver a instalar desde otra ISO" : "Elegir carpeta de la ISO");
        status.setText(installing ? progressText : ready ? "✓  Juego instalado · edición " + GameFiles.edition(this)
                : installError != null ? "✗  " + installError
                : "Elige la carpeta donde está tu ISO de Xbox original. Se descomprime una sola vez y ocupa unos 4,8 GB.");
        play.setEnabled(ready); play.setAlpha(ready ? 1f : .4f);
        options.removeAllViews();
        GpuProfile p = GpuProfile.of(this);
        for (GameOptions.Option o : GameOptions.ALL) {
            String v = GameOptions.get(this, o.key), text = o.label(v);
            if (v.equals("auto")) text += " · " + (o.key.equals(GameOptions.SCALE) ? Math.round(Float.parseFloat(p.scale) * 100) + "%"
                    : o.key.equals(GameOptions.FPS) ? p.fps + " FPS" : p.quality.equals("high") ? "alta" : p.quality.equals("low") ? "baja" : "media");
            options.addView(row(o.title, text, () -> choose(o)));
        }
        TextView controls = label("CONTROLES", 12, ACCENT, true); controls.setPadding(0, dp(12), 0, dp(2)); options.addView(controls);
        for (GameOptions.Option o : GameOptions.CONTROLS) options.addView(row(o.title, o.label(GameOptions.get(this, o.key)), () -> choose(o)));
        options.addView(row("Mando físico", "Asignar botones", () -> new PadMap(this).show(this)));
        options.addView(row("Posición de los botones", "Restablecer", () -> new AlertDialog.Builder(this).setTitle("Posición de los botones")
                .setMessage("Los botones táctiles vuelven a su sitio y a su tamaño, y se muestran todos. En el juego puedes moverlos con el botón de ajustes.")
                .setPositiveButton("Restablecer", (d, w) -> RacingControlsView.resetPositions(this)).setNegativeButton("Cancelar", null).show()));
    }
    private void choose(GameOptions.Option o) {
        int checked = 0; String current = GameOptions.get(this, o.key);
        for (int i = 0; i < o.values.length; i++) if (o.values[i].equals(current)) checked = i;
        new AlertDialog.Builder(this).setTitle(o.title).setSingleChoiceItems(o.labels, checked, (d, which) -> {
            GameOptions.set(this, o.key, o.values[which]); d.dismiss(); refresh(); }).setNegativeButton("Cancelar", null).show();
    }

    private void pickFolder() {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), PICK_FOLDER); }
        catch (android.content.ActivityNotFoundException e) { installError = "Este teléfono no tiene selector de carpetas."; refresh(); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FOLDER || result != RESULT_OK || data == null || data.getData() == null || installing) return;
        Uri tree = data.getData(); android.content.Context app = getApplicationContext();
        installing = true; installError = null; progress = 0; progressText = "Buscando la ISO…";
        PowerManager.WakeLock wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mdcr:install");
        wake.acquire(60 * 60 * 1000L); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            try { GameFiles.install(app, tree, (done, total, file) -> {
                progress = total > 0 ? (int) (done * 1000 / total) : 0;
                progressText = String.format(Locale.ROOT, "Descomprimiendo %d%% · %.2f de %.2f GB\nNo cierres la app.", progress / 10, done / 1e9, total / 1e9); }); }
            catch (Exception e) { android.util.Log.e("MDCR", "install", e); installError = e.getMessage() != null ? e.getMessage() : e.toString(); }
            finally { installing = false; if (wake.isHeld()) wake.release(); }
            main.post(() -> { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); refresh(); });
        }, "install").start();
        main.post(tick);
    }

    private void launch() {
        // A finished game's process keeps its memory: start from a clean one.
        java.util.List<ActivityManager.RunningAppProcessInfo> all = ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getRunningAppProcesses();
        if (all != null) for (ActivityManager.RunningAppProcessInfo p : all)
            if (p.uid == android.os.Process.myUid() && p.processName.equals(getPackageName() + ":game")) android.os.Process.killProcess(p.pid);
        startActivity(new Intent(this, GameActivity.class));
    }

    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout.LayoutParams params(int height, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, height); p.topMargin = dp(top); return p; }
    private View row(String title, String value, Runnable click) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0x1AFFFFFF); bg.setCornerRadius(dp(10)); r.setBackground(bg);
        r.setFocusable(true); r.setOnClickListener(v -> click.run());
        r.addView(label(title, 14, Color.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView t = label(value + "  ›", 13, 0xFFFF8A80, true); t.setGravity(Gravity.END); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1.15f));
        r.setLayoutParams(params(-2, 5)); return r;
    }
    private LinearLayout card() {
        LinearLayout c = column(); c.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0xCC0B0B10); bg.setCornerRadius(dp(16)); bg.setStroke(dp(1), 0x40FFFFFF); c.setBackground(bg); return c;
    }
    private Button button(String text, boolean primary) {
        Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(primary ? 22 : 14); b.setTypeface(Typeface.DEFAULT_BOLD);
        if (primary) b.setLetterSpacing(.12f);
        GradientDrawable bg = primary ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFFF4B3E, 0xFFB00012}) : new GradientDrawable();
        if (!primary) { bg.setColor(0x26FFFFFF); bg.setStroke(dp(1), 0x59FFFFFF); }
        bg.setCornerRadius(dp(14)); b.setBackground(bg); b.setStateListAnimator(null); return b;
    }
    private TextView label(String text, int sp, int color, boolean bold) { TextView t = new TextView(this); t.setText(text); t.setTextSize(sp); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t; }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
