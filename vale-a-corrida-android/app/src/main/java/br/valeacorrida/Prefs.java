package br.valeacorrida;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class Prefs {

    static final String DEFAULT_APPS = "com.ubercab.driver, com.app99.driver, sinet.startup.inDriver";

    // chave -> valor padrao (texto, como aparece no campo)
    static final String[][] FIELDS = {
            {"preco", "6,29", "Combustível (R$/litro)"},
            {"consumo", "11", "Consumo (km/litro)"},
            {"extra", "0,25", "Outros custos (R$/km): manutenção, pneus, aluguel"},
            {"volta", "0", "Volta vazio (km)"},
            {"metaKm", "1,80", "Meta mínima (R$/km)"},
            {"metaH", "35", "Meta mínima (R$/hora)"},
            {"segundos", "15", "Tempo do aviso na tela (segundos)"},
            {"topo", "90", "Distância do aviso ao topo (dp)"},
    };

    private Prefs() {}

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static String get(Context c, String key) {
        for (String[] f : FIELDS) if (f[0].equals(key)) return sp(c).getString(key, f[1]);
        return sp(c).getString(key, "");
    }

    static double num(Context c, String key) {
        try {
            String s = get(c, key).trim();
            if (s.contains(",")) s = s.replace(".", "").replace(',', '.');
            return Double.parseDouble(s);
        } catch (Exception e) {
            return 0;
        }
    }

    static Calc.Cfg cfg(Context c) {
        Calc.Cfg k = new Calc.Cfg();
        k.preco = num(c, "preco");
        k.consumo = num(c, "consumo");
        k.extra = num(c, "extra");
        k.volta = num(c, "volta");
        k.metaKm = num(c, "metaKm");
        k.metaH = num(c, "metaH");
        return k;
    }

    static String appsText(Context c) {
        return sp(c).getString("apps", DEFAULT_APPS);
    }

    static Set<String> apps(Context c) {
        Set<String> s = new HashSet<>();
        for (String p : appsText(c).split("[,;\\s]+")) if (!p.isEmpty()) s.add(p.trim());
        return s;
    }

    static boolean vibrar(Context c) {
        return sp(c).getBoolean("vibrar", true);
    }
}
