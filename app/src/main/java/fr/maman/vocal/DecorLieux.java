package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

/** Où se place chaque chose, selon le décor et la forme de l'écran : en largeurs d'écran, du haut vers le bas. */
final class DecorLieux {
    double e = 0, bas, ks, yk, hy, mer, haut, brume;   // forme (hauteur / largeur) ; bas du halo ; échelle et hauteur de La Mecque ; début de la mer (part de la hauteur) ; hauteur de la mer ; place libre au-dessus du halo
    final double[] balcon = new double[4], homme = new double[4];
    private DecorModele m;

    void placer(double e, DecorModele m) {
        if (e == this.e && m == this.m) return;
        this.e = e;
        this.m = m;
        bas = 0.45 * e + 0.461;
        ks = entre(0.80, 1, doux(1.75, 2.12, e));
        yk = bas + 0.030 - m.toit * ks;
        hy = (yk + m.mer * ks) / e;
        mer = (1 - hy) * e;
        haut = 0.45 * e - 0.475;
        poser(m.balcon, balcon);
        poser(m.homme, homme);
        brume = Math.min((m.mer - 0.045 - m.balcon[1]) / m.balcon[3], 0.77);
    }
    /** Le balcon et l'homme sont accrochés au bord de l'écran. */
    private void poser(double[] q, double[] r) {
        r[0] = m.cote == 1 ? 1 - (1 - q[0]) * ks : q[0] * ks;
        r[1] = yk + q[1] * ks;
        r[2] = q[2] * ks;
        r[3] = q[3] * ks;
    }
}
