package br.valeacorrida;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Le os textos da tela dos apps de motorista escolhidos, acha a oferta e mostra
 * um aviso colorido por cima. So le: nao clica, nao aceita, nao envia nada.
 */
public class RideReaderService extends AccessibilityService {

    static RideReaderService instance;

    /** Ultimo texto lido dos apps monitorados, para o diagnostico na tela do app. */
    static volatile String lastText = "";
    static volatile String lastPkg = "";
    static final List<String> history = new ArrayList<>();

    private static final NumberFormat BRL = NumberFormat.getCurrencyInstance(new Locale("pt", "BR"));
    static final int[] COLORS = {0xFF0F8A4A, 0xFFC98200, 0xFFD12A12};
    static final String[] LABELS = {"VALE", "TALVEZ", "RECUSA"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private View overlay;
    private boolean pending;
    private String lastSig = "";
    private long lastOfferAt;
    private Set<String> apps;
    private long appsAt;

    private final Runnable scan = () -> { pending = false; doScan(); };
    private final Runnable hide = this::hideOverlay;

    @Override
    protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        CharSequence p = e.getPackageName();
        if (p == null || !apps().contains(p.toString())) return;
        if (!pending) {
            pending = true;
            h.postDelayed(scan, 250);
        }
    }

    private Set<String> apps() {
        long now = System.currentTimeMillis();
        if (apps == null || now - appsAt > 3000) { apps = Prefs.apps(this); appsAt = now; }
        return apps;
    }

    private void doScan() {
        Set<String> ok = apps();
        List<String> texts = new ArrayList<>();
        String pkg = "";
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r == null || r.getPackageName() == null) continue;
                String p = r.getPackageName().toString();
                if (!ok.contains(p)) continue;
                pkg = p;
                collect(r, texts, 0);
            }
        } catch (Exception ignored) { }
        if (texts.isEmpty()) {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null && r.getPackageName() != null && ok.contains(r.getPackageName().toString())) {
                pkg = r.getPackageName().toString();
                collect(r, texts, 0);
            }
        }
        if (texts.isEmpty()) return;

        String joined = String.join(" | ", texts);
        lastText = joined.length() > 4000 ? joined.substring(0, 4000) : joined;
        lastPkg = pkg;

        OfferParser.Offer o = OfferParser.parse(joined);
        long now = System.currentTimeMillis();
        if (o == null) {
            if (overlay != null && now - lastOfferAt > 2500) { hideOverlay(); lastSig = ""; }
            return;
        }
        lastOfferAt = now;
        String sig = o.sig();
        if (sig.equals(lastSig) && overlay != null) return;
        lastSig = sig;
        Calc.Result r = Calc.run(o, Prefs.cfg(this));
        showOverlay(o, r);
        log(o, r);
    }

    private void collect(AccessibilityNodeInfo n, List<String> out, int depth) {
        if (n == null || depth > 45 || out.size() > 600) return;
        CharSequence t = n.getText(), d = n.getContentDescription();
        if (t != null && t.toString().trim().length() > 0) out.add(t.toString().trim());
        if (d != null && d.toString().trim().length() > 0 && (t == null || !d.toString().equals(t.toString())))
            out.add(d.toString().trim());
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c != null) collect(c, out, depth + 1);
        }
    }

    private static void log(OfferParser.Offer o, Calc.Result r) {
        String hora = new java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(new java.util.Date());
        String line = hora + "  " + LABELS[r.verdict] + "  " + BRL.format(o.valor)
                + "  " + fmt1(r.km) + " km  " + Math.round(r.min) + " min  "
                + BRL.format(r.rKm) + "/km  lucro " + BRL.format(r.lucro);
        synchronized (history) {
            history.add(0, line);
            while (history.size() > 30) history.remove(history.size() - 1);
        }
    }

    static String fmt1(double v) {
        return String.format(new Locale("pt", "BR"), "%.1f", v);
    }

    private int dp(double v) {
        return (int) Math.round(v * getResources().getDisplayMetrics().density);
    }

    void showTest() {
        h.post(() -> {
            OfferParser.Offer o = OfferParser.parse(
                    "R$ 14,90 | 5 min (2,1 km) de distância | Viagem de 17 min (6,4 km)");
            if (o != null) showOverlay(o, Calc.run(o, Prefs.cfg(this)));
        });
    }

    private void showOverlay(OfferParser.Offer o, Calc.Result r) {
        hideOverlay();
        Context c = this;
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLORS[r.verdict]);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        box.setElevation(dp(8));

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView v = tv(LABELS[r.verdict], 30, true);
        TextView km = tv(BRL.format(r.rKm) + "/km", 24, true);
        km.setGravity(Gravity.END);
        top.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(km, new LinearLayout.LayoutParams(-2, -2));
        box.addView(top);

        box.addView(tv(BRL.format(r.rH) + "/hora  ·  lucro " + BRL.format(r.lucro)
                + "  (" + BRL.format(r.lucroH) + "/h)", 16, false));
        String l3 = fmt1(r.km) + " km  ·  " + Math.round(r.min) + " min  ·  " + r.motivo;
        if (!o.temBusca) l3 += "  ·  sem km até o passageiro";
        TextView t3 = tv(l3, 13, false);
        t3.setAlpha(0.9f);
        box.addView(t3);

        box.setOnClickListener(x -> hideOverlay());

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                getResources().getDisplayMetrics().widthPixels - dp(20),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(Prefs.num(this, "topo"));
        try {
            wm.addView(box, lp);
            overlay = box;
        } catch (Exception ignored) { }

        if (Prefs.vibrar(this)) vibrate(r.verdict);
        double s = Prefs.num(this, "segundos");
        h.removeCallbacks(hide);
        h.postDelayed(hide, (long) ((s > 0 ? s : 15) * 1000));
    }

    private void vibrate(int verdict) {
        try {
            Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib == null) return;
            long[] pat = verdict == Calc.VALE ? new long[]{0, 120}
                    : verdict == Calc.TALVEZ ? new long[]{0, 80, 90, 80}
                    : new long[]{0, 400};
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createWaveform(pat, -1));
            else vib.vibrate(pat, -1);
        } catch (Exception ignored) { }
    }

    private TextView tv(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private void hideOverlay() {
        h.removeCallbacks(hide);
        if (overlay != null) {
            try { wm.removeView(overlay); } catch (Exception ignored) { }
            overlay = null;
        }
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        hideOverlay();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}
