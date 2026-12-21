package br.valeacorrida;

/** Mesma conta da versao web. Java puro. */
public final class Calc {

    public static final int VALE = 0, TALVEZ = 1, RECUSA = 2;

    public static final class Cfg {
        public double preco = 6.29, consumo = 11, extra = 0.25, volta = 0, metaKm = 1.80, metaH = 35;
    }

    public static final class Result {
        public int verdict;
        public String motivo;
        public double rKm, rH, custo, lucro, lucroH, km, min;
    }

    private Calc() {}

    public static Result run(OfferParser.Offer o, Cfg c) {
        Result r = new Result();
        double kmPago = o.pk + o.tk;
        r.km = kmPago + c.volta;
        r.min = o.pm + o.tm;
        double custoKm = (c.consumo > 0 ? c.preco / c.consumo : 0) + c.extra;
        r.custo = r.km * custoKm;
        r.lucro = o.valor - r.custo;
        double h = r.min / 60.0;
        r.rKm = kmPago > 0 ? o.valor / kmPago : 0;
        r.rH = h > 0 ? o.valor / h : 0;
        r.lucroH = h > 0 ? r.lucro / h : 0;

        double a = c.metaKm > 0 ? r.rKm / c.metaKm : 1;
        double b = c.metaH > 0 && h > 0 ? r.rH / c.metaH : 1;
        double s = Math.min(a, b);
        if (r.lucro <= 0) {
            r.verdict = RECUSA;
            r.motivo = "O custo do carro passa do valor";
        } else if (s >= 1) {
            r.verdict = VALE;
            r.motivo = "Bate as metas de km e de hora";
        } else if (s >= 0.85) {
            r.verdict = TALVEZ;
            r.motivo = (a < b ? "R$/km" : "R$/hora") + " um pouco abaixo da meta";
        } else {
            r.verdict = RECUSA;
            r.motivo = (a < b ? "Paga pouco por km" : "Paga pouco pela hora");
        }
        return r;
    }
}
