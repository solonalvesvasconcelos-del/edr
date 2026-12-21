package br.valeacorrida;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tira de um texto de tela (todos os textos da janela juntos, separados por " | ")
 * o valor da oferta e os pares tempo/distancia: o primeiro e a busca do
 * passageiro, o segundo e a viagem.
 *
 * Formatos cobertos, por exemplo:
 *   "R$ 14,90 | 5 min (2,1 km) de distancia | Viagem de 17 min (6,4 km)"
 *   "R$ 14,90 | 2,1 km · 5 min | 6,4 km · 17 min"
 *   "$12.34 | 5 mins (1.3 mi) away | 1 h 5 min (40 mi) trip"
 *
 * Java puro, sem Android, para poder ser testado fora do celular.
 */
public final class OfferParser {

    public static final class Offer {
        public double valor, pk, pm, tk, tm;
        public boolean temBusca;

        public String sig() {
            return String.format(Locale.US, "%.2f|%.1f|%.0f|%.1f|%.0f", valor, pk, pm, tk, tm);
        }
    }

    static final class Pair {
        final int start, end;
        final double km, min;
        Pair(int start, int end, double km, double min) {
            this.start = start; this.end = end; this.km = km; this.min = min;
        }
    }

    private static final String NUM = "(\\d{1,3}(?:[.,]\\d{1,2})?)";
    private static final String TIME = "(?:(\\d{1,2})\\s*h(?:ora)?s?\\s*)?(\\d{1,3})\\s*min(?:utos?|s)?\\.?";

    // "5 min (2,1 km)"  /  "1 h 5 min · 40 km"
    private static final Pattern MIN_KM = Pattern.compile(
            TIME + "[^\\d|]{0,6}?" + NUM + "\\s*(km|mi)\\b", Pattern.CASE_INSENSITIVE);
    // "2,1 km · 5 min"
    private static final Pattern KM_MIN = Pattern.compile(
            NUM + "\\s*(km|mi)\\b[^\\d|]{0,6}?" + TIME, Pattern.CASE_INSENSITIVE);

    private static final Pattern BRL = Pattern.compile(
            "R\\$\\s*(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d{1,4}(?:[.,]\\d{1,2})?)");
    private static final Pattern USD = Pattern.compile("(?<![A-Za-z])\\$\\s*(\\d{1,4}(?:\\.\\d{1,2})?)");

    private OfferParser() {}

    public static Offer parse(String text) {
        if (text == null || text.length() < 6) return null;

        List<Pair> pairs = pairs(text, MIN_KM, true);
        if (pairs.size() < 2) {
            List<Pair> alt = pairs(text, KM_MIN, false);
            if (alt.size() > pairs.size()) pairs = alt;
        }
        if (pairs.isEmpty()) return null;

        int anchor = pairs.get(0).start;
        Double valor = pickMoney(text, BRL, anchor, true);
        if (valor == null) valor = pickMoney(text, USD, anchor, false);
        if (valor == null || valor < 2 || valor > 5000) return null;

        Offer o = new Offer();
        o.valor = valor;
        if (pairs.size() >= 2) {
            o.pk = pairs.get(0).km; o.pm = pairs.get(0).min;
            o.tk = pairs.get(1).km; o.tm = pairs.get(1).min;
            o.temBusca = true;
        } else {
            o.tk = pairs.get(0).km; o.tm = pairs.get(0).min;
            o.temBusca = false;
        }
        if (o.tk <= 0 || o.tk > 500 || o.pk > 100) return null;
        return o;
    }

    private static List<Pair> pairs(String text, Pattern p, boolean minFirst) {
        List<Pair> out = new ArrayList<>();
        Matcher m = p.matcher(text);
        while (m.find()) {
            double h, min, km;
            String unit;
            if (minFirst) {
                h = m.group(1) == null ? 0 : Double.parseDouble(m.group(1));
                min = Double.parseDouble(m.group(2));
                km = dec(m.group(3));
                unit = m.group(4);
            } else {
                km = dec(m.group(1));
                unit = m.group(2);
                h = m.group(3) == null ? 0 : Double.parseDouble(m.group(3));
                min = Double.parseDouble(m.group(4));
            }
            if (unit.equalsIgnoreCase("mi")) km *= 1.609;
            out.add(new Pair(m.start(), m.end(), km, h * 60 + min));
        }
        return out;
    }

    /** Valor mais proximo antes do primeiro par; se nao houver, o primeiro depois. */
    private static Double pickMoney(String text, Pattern p, int anchor, boolean brl) {
        Double before = null, after = null;
        Matcher m = p.matcher(text);
        while (m.find()) {
            String pre = text.substring(Math.max(0, m.start() - 14), m.start()).toLowerCase(Locale.ROOT);
            if (pre.contains("+") || pre.contains("inclui") || pre.contains("includes")) continue;
            double v = brl ? brl(m.group(1)) : Double.parseDouble(m.group(1));
            if (m.start() < anchor) before = v;
            else if (after == null) after = v;
        }
        return before != null ? before : after;
    }

    static double dec(String s) {
        return Double.parseDouble(s.replace(',', '.'));
    }

    static double brl(String s) {
        if (s.contains(",")) return Double.parseDouble(s.replace(".", "").replace(',', '.'));
        return Double.parseDouble(s);
    }
}
