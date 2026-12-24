package fr.maman.vocal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * La voix proche : Nour retient la force de la voix de celui qui lui parle, près du téléphone, et n'envoie plus à Google ce qui est nettement plus faible
 * (la télé, des gens plus loin). Avant, une phrase de la télé la coupait au milieu d'un mot.
 * Elle ne reconnaît PAS une personne : une télé aussi forte que la voix passe quand même.
 * Dans le doute, elle laisse passer : ne pas entendre Hajja serait pire. Aucune dépendance à Android : testée automatiquement.
 */
final class Proche {
    /** Part de la force habituelle qu'il faut pour être écouté ; pendant que Nour parle, pour la couper ; et quand elle attend une réponse (là, on est moins sévère). */
    static final double PART = 0.35, PART_COUPER = 0.5, PART_ATTEND = 0.25;
    private static final int APPRENDRE = 5;                     // 500 ms de voix avant de savoir qui est « proche »
    private static final int TRAINE = 7;                        // on écoute encore 700 ms après : la fin des mots est plus faible
    private static final int AVANT = 4;                         // le début du mot, gardé : 400 ms
    static final int DOUTE = 30;                                // on attend une réponse et on n'entend que du faible depuis 3 s : c'est peut-être elle, plus loin

    private double habituelle = 0;                              // 0 : pas encore connue, tout passe
    private final double[] appris = new double[APPRENDRE];
    private int nAppris = 0;
    private final double[] calmes = new double[30];             // 3 secondes : le plus calme, c'est la pièce
    private int nCalmes = 0;
    private int ouvert = 0, forts = 0, faibles = 0;
    private int ignores = 0;                                    // morceaux de voix lointaine non envoyés
    private boolean vientDOuvrir = false;
    private final ArrayDeque<byte[]> avant = new ArrayDeque<>();

    double habituelle() { return habituelle; }
    int ignoresMs() { return ignores * 100; }
    boolean ouverte() { return habituelle == 0 || ouvert > 0; }

    static double force(byte[] b, int n) {
        double s = 0, moy = 0;
        int m = Math.max(1, n / 2);
        for (int i = 0; i + 1 < n; i += 2) moy += (short) ((b[i] & 0xff) | (b[i + 1] << 8));
        moy /= m;
        for (int i = 0; i + 1 < n; i += 2) { double v = (short) ((b[i] & 0xff) | (b[i + 1] << 8)) - moy; s += v * v; }
        return Math.sqrt(s / m);
    }

    /** Un morceau de 100 ms : passe-t-il ? nourParle : elle est en train de parler. attend : elle attend une réponse (après un toucher ou une question). */
    boolean ecouter(double f, boolean nourParle, boolean attend) {
        calmes[nCalmes++ % calmes.length] = f;
        double piece = Double.MAX_VALUE;
        for (int i = 0; i < Math.min(nCalmes, calmes.length); i++) piece = Math.min(piece, calmes[i]);
        boolean voix = f > Math.max(180, Math.min(1500, piece) * 2);
        vientDOuvrir = false;
        if (habituelle == 0) {
            if (voix && !nourParle) {                           // pendant qu'elle parle, un reste de sa propre voix pourrait tromper
                appris[nAppris++] = f;
                if (nAppris == APPRENDRE) { double[] t = appris.clone(); Arrays.sort(t); habituelle = t[APPRENDRE - 2]; ouvert = TRAINE; }
            }
            return true;
        }
        boolean fort = f >= habituelle * (nourParle ? PART_COUPER : attend ? PART_ATTEND : PART);
        forts = fort ? Math.min(3, forts + 1) : Math.max(0, forts - 1);
        if (fort && (ouvert > 0 || !nourParle || forts >= 2)) {
            vientDOuvrir = ouvert == 0;
            ouvert = TRAINE;
            faibles = 0;
            habituelle += (f > habituelle ? 0.15 : f > habituelle / 2 ? 0.03 : 0) * (f - habituelle);
            return true;
        }
        if (ouvert > 0) { ouvert--; return true; }
        if (f > 180) ignores++;
        if (!attend) faibles = 0;
        else if (f > 180 && !nourParle && ++faibles >= DOUTE) {
            habituelle = f;
            faibles = 0;
            ouvert = TRAINE;
            vientDOuvrir = true;
            return true;
        }
        return false;
    }

    /** Ce qu'il faut envoyer à Google à la place de ce morceau : lui-même (avec le début du mot, s'il avait été retenu) ou du silence. */
    List<byte[]> filtrer(byte[] b, int n, boolean nourParle, boolean attend) {
        byte[] c = Arrays.copyOf(b, n);
        List<byte[]> r = new ArrayList<>();
        if (ecouter(force(b, n), nourParle, attend)) {
            if (vientDOuvrir) r.addAll(avant);
            avant.clear();
            r.add(c);
            return r;
        }
        avant.addLast(c);
        if (avant.size() > AVANT) avant.removeFirst();
        r.add(new byte[n]);
        return r;
    }
}
