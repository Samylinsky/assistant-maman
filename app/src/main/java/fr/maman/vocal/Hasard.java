package fr.maman.vocal;

/** Le hasard du décor : on peut le rejouer à partir du même nombre. Un seul fil s'en sert. */
final class Hasard {
    private long graine;
    Hasard(long graine) { this.graine = graine & 0xFFFFFFFFL; }
    /** De 0 à 1, 1 jamais atteint. */
    double x() { graine = (graine * 1664525L + 1013904223L) & 0xFFFFFFFFL; return graine / 4294967296.0; }

    // ------------------------------------------------------------------ les petits calculs de tout le décor
    static final double TAU = Math.PI * 2;
    static double borne(double x, double a, double b) { return Math.max(a, Math.min(b, x)); }
    static double borne(double x) { return Math.max(0, Math.min(1, x)); }
    /** De 0 à 1 entre a et b, sans à-coup au début ni à la fin. */
    static double doux(double a, double b, double x) { double k = borne((x - a) / (b - a)); return k * k * (3 - 2 * k); }
    static double entre(double a, double b, double k) { return a + (b - a) * k; }
    /** Un angle ramené entre -un demi-tour et un demi-tour. */
    static double ecart(double a) { return a - TAU * Math.rint(a / TAU); }
}
