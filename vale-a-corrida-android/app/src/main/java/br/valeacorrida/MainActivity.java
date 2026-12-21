package br.valeacorrida;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int INK = 0xFF0D0D0D, SOFT = 0xFF5B5552, ACC = 0xFFFF4A1C, FIELD = 0xFFF5F2F0;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Map<String, EditText> inputs = new LinkedHashMap<>();
    private TextView status, diag, hist;
    private Button ativar;
    private EditText apps;
    private CheckBox vibrar;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); h.postDelayed(this, 1500); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFFFFFFFF);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFFFFFFF);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(20), dp(18), dp(40));
        sv.addView(col);

        col.addView(text("Vale a corrida?", 34, INK, true));
        col.addView(text("Lê as ofertas do Uber, 99 e inDrive e mostra por cima se a corrida compensa.", 16, SOFT, false));

        status = text("", 18, INK, true);
        status.setPadding(0, dp(18), 0, dp(6));
        col.addView(status);

        ativar = button("Ativar leitura de tela", true);
        ativar.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        col.addView(ativar);

        col.addView(text("Na lista, toque em “Vale a corrida?” (às vezes em “Apps instalados”) e ligue.\n\n"
                + "Se aparecer “Configuração restrita” ou o botão ficar cinza (Android 13+): abra "
                + "“Informações do app” abaixo, toque nos ⋮ no canto de cima e em “Permitir configurações "
                + "restritas”. Depois volte e ative.", 14, SOFT, false));
        Button info = button("Informações do app", false);
        info.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        col.addView(info);

        Button teste = button("Testar o aviso", false);
        teste.setOnClickListener(v -> {
            if (RideReaderService.instance == null)
                Toast.makeText(this, "Ative a leitura de tela primeiro", Toast.LENGTH_LONG).show();
            else RideReaderService.instance.showTest();
        });
        col.addView(teste);

        col.addView(heading("Meu carro e minhas metas"));
        for (String[] f : Prefs.FIELDS) {
            col.addView(text(f[2], 14, SOFT, false));
            EditText e = field(Prefs.get(this, f[0]));
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,"));
            inputs.put(f[0], e);
            col.addView(e);
        }
        vibrar = new CheckBox(this);
        vibrar.setText("Vibrar quando chegar oferta");
        vibrar.setTextSize(16);
        vibrar.setChecked(Prefs.vibrar(this));
        col.addView(vibrar);

        col.addView(text("Apps monitorados (nome do pacote, separados por vírgula)", 14, SOFT, false));
        apps = field(Prefs.appsText(this));
        apps.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        apps.setTextSize(15);
        col.addView(apps);

        Button salvar = button("Salvar", true);
        salvar.setOnClickListener(v -> save());
        col.addView(salvar);

        col.addView(heading("Últimas ofertas lidas"));
        hist = text("", 14, INK, false);
        hist.setTypeface(Typeface.MONOSPACE);
        col.addView(hist);

        col.addView(heading("Diagnóstico"));
        col.addView(text("Último texto lido do app de corrida. Se uma oferta não for reconhecida, "
                + "copie isto com a oferta na tela e mande para ajustar a leitura.", 14, SOFT, false));
        diag = text("", 13, SOFT, false);
        diag.setTextIsSelectable(true);
        diag.setBackgroundColor(FIELD);
        diag.setPadding(dp(10), dp(10), dp(10), dp(10));
        col.addView(diag);
        Button copiar = button("Copiar texto lido", false);
        copiar.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("tela", RideReaderService.lastPkg + "\n" + RideReaderService.lastText));
            Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show();
        });
        col.addView(copiar);

        col.addView(text("\nO app só lê a tela: não toca em nada, não aceita corridas e não envia "
                + "dados para fora do celular.", 13, SOFT, false));

        setContentView(sv);
    }

    private void save() {
        android.content.SharedPreferences.Editor ed = Prefs.sp(this).edit();
        for (Map.Entry<String, EditText> e : inputs.entrySet())
            ed.putString(e.getKey(), e.getValue().getText().toString().trim());
        String a = apps.getText().toString().trim();
        ed.putString("apps", a.isEmpty() ? Prefs.DEFAULT_APPS : a);
        ed.putBoolean("vibrar", vibrar.isChecked());
        ed.apply();
        Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show();
    }

    private void refresh() {
        boolean on = RideReaderService.instance != null;
        status.setText(on ? "● Leitura de tela ligada" : "● Leitura de tela desligada");
        status.setTextColor(on ? 0xFF0F8A4A : 0xFFD12A12);
        ativar.setText(on ? "Configurações de acessibilidade" : "Ativar leitura de tela");
        StringBuilder sb = new StringBuilder();
        synchronized (RideReaderService.history) {
            for (String s : RideReaderService.history) sb.append(s).append('\n');
        }
        hist.setText(sb.length() == 0 ? "Nenhuma oferta lida ainda." : sb.toString());
        String t = RideReaderService.lastText;
        diag.setText(t.isEmpty() ? "Nada lido ainda. Abra o app de corrida com a leitura ligada."
                : RideReaderService.lastPkg + "\n" + t);
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private int dp(double v) { return (int) Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 22, INK, true);
        t.setPadding(0, dp(28), 0, dp(8));
        return t;
    }

    private EditText field(String v) {
        EditText e = new EditText(this);
        e.setText(v);
        e.setTextSize(20);
        e.setTextColor(INK);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(FIELD);
        bg.setCornerRadius(dp(10));
        e.setBackground(bg);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        e.setLayoutParams(lp);
        return e;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(primary ? 0xFFFFFFFF : INK);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? ACC : 0xFFFFFFFF);
        bg.setStroke(dp(2), primary ? ACC : INK);
        bg.setCornerRadius(dp(10));
        b.setBackground(bg);
        b.setMinHeight(dp(50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }
}
